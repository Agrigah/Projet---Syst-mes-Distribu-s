import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin, timeout, TimeoutError } from 'rxjs';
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
  accessFor = signal<Customer | null>(null);
  formError = signal('');

  readonly initials = initials;
  readonly color = avatarColor;

  form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2)]],
    email: ['', [Validators.required, Validators.email]],
    username: ['', [Validators.required, Validators.pattern(/^[a-zA-Z0-9._-]{3,50}$/)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(128)]]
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
    forkJoin({ customers: this.customerApi.getAll(), accounts: this.accountApi.getAll() }).pipe(timeout({ first: 25000 })).subscribe({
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

  openForm() { this.accessFor.set(null); this.formError.set(''); this.form.reset({ name: '', email: '', username:'', password:'' }); this.showForm.set(true); }

  openAccess(c:Customer) {
    this.accessFor.set(c); this.formError.set('');
    const username=c.name.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/[^a-z0-9._-]+/g,'.').slice(0,50);
    this.form.reset({name:c.name,email:c.email,username,password:''});this.showForm.set(true);
  }
  closeForm(){if(this.saving())return;this.form.reset();this.showForm.set(false);this.formError.set('');this.accessFor.set(null);}

  @HostListener('document:keydown.escape')
  closeAll() { this.closeForm(); this.toDelete.set(null); }

  submit() {
    if (this.saving()) return;
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.saving.set(true);
    this.formError.set('');
    const values=this.form.getRawValue();
    const existing=this.accessFor();
    const request=existing?.id
      ?this.customerApi.createAccess(existing.id,values.username,values.password)
      :this.customerApi.createWithAccess(values);
    // Provisioning calls Keycloak and Customer Service in sequence. Bound the
    // UI wait, but never retry a POST automatically: it may already have succeeded.
    request.pipe(timeout({ first: 90000 })).subscribe({
      next: result => {
        this.saving.set(false);
        this.closeForm();
        this.toast.success(`Accès client créé : ${result.username}. Rôle CLIENT attribué.`);
        this.load();
      },
      error: e => {
        this.saving.set(false);
        this.formError.set(this.creationError(e));
        this.load();
      }
    });
  }

  private creationError(e: any): string {
    if (e instanceof TimeoutError || e?.status === 0 || e?.status === 504) {
      return 'Le serveur ne répond pas dans le délai prévu. Vérifiez la liste des clients et Keycloak avant de réessayer : la demande a peut-être déjà été traitée.';
    }
    if (typeof e?.error?.message === 'string' && e.error.message.trim()) return e.error.message;
    if (e?.status === 401) return 'Session expirée. Reconnectez-vous puis vérifiez la liste des clients.';
    if (e?.status === 403) return 'Accès interdit (HTTP 403). Vérifiez le rôle CONSEILLER et la version de la Gateway.';
    if (e?.status === 409) return 'Identifiant ou e-mail déjà utilisé. Vérifiez les comptes existants.';
    if (e?.status === 404) return 'API de création introuvable (HTTP 404). Vérifiez la version de la Gateway.';
    if (e?.status >= 500) return `Service indisponible (HTTP ${e.status}). Vérifiez Gateway, Keycloak et Customer Service avant de réessayer.`;
    return 'Création impossible. Vérifiez la liste des clients avant de réessayer.';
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

  invalid(name: 'name' | 'email' | 'username' | 'password'): boolean {
    const ctrl = this.form.controls[name];
    return ctrl.invalid && (ctrl.touched || ctrl.dirty);
  }
}
