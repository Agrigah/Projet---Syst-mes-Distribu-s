import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { CustomerService } from '../../core/customer.service';
import { AccountService } from '../../core/account.service';
import { BankAccount, Customer } from '../../core/models';
import { ACCOUNT_TYPES, accountTypeLabel, avatarColor, initials } from '../../core/constants';

@Component({
  selector: 'app-dashboard',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  templateUrl: './dashboard.component.html'
})
export class DashboardComponent implements OnInit {
  private customerApi = inject(CustomerService);
  private accountApi = inject(AccountService);

  customers = signal<Customer[]>([]);
  accounts = signal<BankAccount[]>([]);
  loading = signal(true);
  error = signal<string | null>(null);

  readonly label = accountTypeLabel;
  readonly initials = initials;
  readonly color = avatarColor;

  totalBalance = computed(() => this.accounts().reduce((s, a) => s + (a.balance ?? 0), 0));
  averageBalance = computed(() => (this.accounts().length ? this.totalBalance() / this.accounts().length : 0));

  byType = computed(() => {
    const total = this.totalBalance();
    let cumulative = 0;
    return ACCOUNT_TYPES.map(t => {
      const list = this.accounts().filter(a => a.type === t.value);
      const sum = list.reduce((s, a) => s + a.balance, 0);
      const percent = total ? (sum / total) * 100 : 0;
      const segment = { ...t, count: list.length, total: sum, percent, offset: 25 - cumulative };
      cumulative += percent;
      return segment;
    });
  });

  topCustomers = computed(() => {
    const map = new Map<number, number>();
    this.accounts().forEach(a => map.set(a.customerId, (map.get(a.customerId) ?? 0) + a.balance));
    const rows = [...map.entries()]
      .map(([id, total]) => ({
        id,
        name: this.customers().find(c => c.id === id)?.name ?? `Client #${id}`,
        total
      }))
      .sort((a, b) => b.total - a.total)
      .slice(0, 5);
    const max = Math.max(...rows.map(r => r.total), 1);
    return rows.map(r => ({ ...r, width: (r.total / max) * 100 }));
  });

  recent = computed(() =>
    [...this.accounts()]
      .sort((a, b) => (b.createdAt ?? '').localeCompare(a.createdAt ?? ''))
      .slice(0, 6)
  );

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
        this.error.set('Impossible de joindre les services. Vérifiez que la Gateway, Eureka et les microservices sont démarrés.');
        this.loading.set(false);
      }
    });
  }

  customerName(id: number): string {
    return this.customers().find(c => c.id === id)?.name ?? `Client #${id}`;
  }
}
