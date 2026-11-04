import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { CustomerService } from '../../core/customer.service';
import { AccountService } from '../../core/account.service';
import { BankAccount, Customer } from '../../core/models';
import { avatarColor, initials } from '../../core/constants';
import { ToastService } from '../../core/toast.service';

@Component({
  selector: 'app-customers',
  imports: [ReactiveFormsModule],
  templateUrl: './customers.component.html'
})
export class CustomersComponent implements OnInit {
  private customerApi = inject(CustomerService);
  private accountApi = inject(AccountService);
  private toast = inject(ToastService);
  private fb = inject(FormBuilder);

  customers = signal<Customer[]>([]);
  accounts = signal<BankAccount[]>([]);
  loading = signal(true);
  error = signal<string | null>(null);
  search = signal('');

  showForm = signal(false);
  saving = signal(false);
  toDelete = signal<Customer | null>(null);

  readonly initials = initials;
  readonly color = avatarColor;

  form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2)]],
    email: ['', [Validators.required, Validators.email]]
  });

  filtered = computed(() => {
    const q = this.search().trim().toLowerCase();
    return this.customers().filter(c => !q || c.name.toLowerCase().includes(q) || c.email.toLowerCase().includes(q));
  });

  accountCount = computed(() => {
    const map = new Map<number, number>();
    this.accounts().forEach(a => map.set(a.customerId, (map.get(a.customerId) ?? 0) + 1));
    return map;
  });

  ngOnInit() { this.load(); }

  load() {
    this.loading.set(true);
    this.error.set(null);
    forkJoin({ customers: this.customerApi.getAll(), accounts: this.accountApi.getAll() }).subscribe({
      next: ({ customers, accounts }) => {
        this.customers.set(customers);
        this.accounts.set(accounts);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de charger les clients. Vérifiez que la Gateway et les services sont démarrés.');
        this.loading.set(false);
      }
    });
  }

  openForm() { this.form.reset({ name: '', email: '' }); this.showForm.set(true); }

  @HostListener('document:keydown.escape')
  closeAll() { this.showForm.set(false); this.toDelete.set(null); }

  submit() {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.saving.set(true);
    this.customerApi.create(this.form.getRawValue()).subscribe({
      next: c => {
        this.saving.set(false);
        this.showForm.set(false);
        this.toast.success(`Client « ${c.name} » ajouté avec succès.`);
        this.load();
      },
      error: () => {
        this.saving.set(false);
        this.toast.error("Échec de l'ajout du client.");
      }
    });
  }

  confirmDelete() {
    const c = this.toDelete();
    if (!c?.id) return;
    this.customerApi.delete(c.id).subscribe({
      next: () => {
        this.toDelete.set(null);
        this.toast.success(`Client « ${c.name} » supprimé.`);
        this.load();
      },
      error: () => {
        this.toDelete.set(null);
        this.toast.error('Suppression impossible.');
      }
    });
  }

  invalid(name: 'name' | 'email'): boolean {
    const ctrl = this.form.controls[name];
    return ctrl.invalid && (ctrl.touched || ctrl.dirty);
  }
}
