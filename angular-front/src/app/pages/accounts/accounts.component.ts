import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { AccountService } from '../../core/account.service';
import { CustomerService } from '../../core/customer.service';
import { BankAccount, Customer } from '../../core/models';
import { ACCOUNT_TYPES, accountTypeLabel, avatarColor, initials } from '../../core/constants';
import { ToastService } from '../../core/toast.service';

type SortKey = 'createdAt' | 'balance' | 'type' | 'customer';

@Component({
  selector: 'app-accounts',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule],
  templateUrl: './accounts.component.html'
})
export class AccountsComponent implements OnInit {
  private accountApi = inject(AccountService);
  private customerApi = inject(CustomerService);
  private toast = inject(ToastService);
  private fb = inject(FormBuilder);

  accounts = signal<BankAccount[]>([]);
  customers = signal<Customer[]>([]);
  loading = signal(true);
  error = signal<string | null>(null);

  search = signal('');
  typeFilter = signal('ALL');
  sortKey = signal<SortKey>('createdAt');
  sortDir = signal<'asc' | 'desc'>('desc');
  page = signal(1);
  readonly pageSize = 8;

  showForm = signal(false);
  saving = signal(false);
  selected = signal<BankAccount | null>(null);
  loadingDetail = signal(false);

  readonly types = ACCOUNT_TYPES;
  readonly label = accountTypeLabel;
  readonly initials = initials;
  readonly color = avatarColor;

  form = this.fb.nonNullable.group({
    customerId: [0, [Validators.required, Validators.min(1)]],
    type: ['CURRENT-ACCOUNT', Validators.required],
    balance: [0, [Validators.required, Validators.min(0)]]
  });

  customerName = (id: number) => this.customers().find(c => c.id === id)?.name ?? `Client #${id}`;

  filtered = computed(() => {
    const q = this.search().trim().toLowerCase();
    const type = this.typeFilter();
    const dir = this.sortDir() === 'asc' ? 1 : -1;
    const key = this.sortKey();
    return this.accounts()
      .filter(a => (type === 'ALL' || a.type === type)
        && (!q || (a.id ?? '').toLowerCase().includes(q) || this.customerName(a.customerId).toLowerCase().includes(q)))
      .sort((a, b) => {
        switch (key) {
          case 'balance': return (a.balance - b.balance) * dir;
          case 'type': return a.type.localeCompare(b.type) * dir;
          case 'customer': return this.customerName(a.customerId).localeCompare(this.customerName(b.customerId)) * dir;
          default: return (a.createdAt ?? '').localeCompare(b.createdAt ?? '') * dir;
        }
      });
  });

  totalPages = computed(() => Math.max(1, Math.ceil(this.filtered().length / this.pageSize)));
  paged = computed(() => {
    const start = (Math.min(this.page(), this.totalPages()) - 1) * this.pageSize;
    return this.filtered().slice(start, start + this.pageSize);
  });
  pages = computed(() => Array.from({ length: this.totalPages() }, (_, i) => i + 1));
  filteredTotal = computed(() => this.filtered().reduce((s, a) => s + a.balance, 0));

  ngOnInit() { this.load(); }

  load() {
    this.loading.set(true);
    this.error.set(null);
    forkJoin({ accounts: this.accountApi.getAll(), customers: this.customerApi.getAll() }).subscribe({
      next: ({ accounts, customers }) => {
        this.accounts.set(accounts);
        this.customers.set(customers);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de charger les comptes. Vérifiez que la Gateway et les services sont démarrés.');
        this.loading.set(false);
      }
    });
  }

  sortBy(key: SortKey) {
    if (this.sortKey() === key) this.sortDir.update(d => (d === 'asc' ? 'desc' : 'asc'));
    else { this.sortKey.set(key); this.sortDir.set('asc'); }
    this.page.set(1);
  }

  sortIcon(key: SortKey): string {
    if (this.sortKey() !== key) return 'bi-arrow-down-up';
    return this.sortDir() === 'asc' ? 'bi-sort-up' : 'bi-sort-down';
  }

  onSearch(value: string) { this.search.set(value); this.page.set(1); }
  onType(value: string) { this.typeFilter.set(value); this.page.set(1); }

  openForm() {
    this.form.reset({ customerId: this.customers()[0]?.id ?? 0, type: 'CURRENT-ACCOUNT', balance: 0 });
    this.showForm.set(true);
  }

  @HostListener('document:keydown.escape')
  closeAll() { this.showForm.set(false); this.selected.set(null); }

  submit() {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.saving.set(true);
    const v = this.form.getRawValue();
    this.accountApi.create({ type: v.type, balance: Number(v.balance), customerId: Number(v.customerId) }).subscribe({
      next: () => {
        this.saving.set(false);
        this.showForm.set(false);
        this.toast.success('Compte créé avec succès.');
        this.load();
      },
      error: () => {
        this.saving.set(false);
        this.toast.error('Échec de la création du compte (le client existe-t-il ?).');
      }
    });
  }

  openDetail(a: BankAccount) {
    this.selected.set(a);
    if (!a.id) return;
    this.loadingDetail.set(true);
    this.accountApi.getById(a.id).subscribe({
      next: full => { this.selected.set(full); this.loadingDetail.set(false); },
      error: () => this.loadingDetail.set(false)
    });
  }

  copyId(id: string | undefined) {
    if (!id) return;
    navigator.clipboard?.writeText(id).then(() => this.toast.info('Identifiant copié.'));
  }

  invalid(name: 'customerId' | 'balance'): boolean {
    const ctrl = this.form.controls[name];
    return ctrl.invalid && (ctrl.touched || ctrl.dirty);
  }
}
