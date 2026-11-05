import { Component, inject } from '@angular/core';
import { ToastService } from '../core/toast.service';

@Component({
  selector: 'app-toasts',
  template: `
    <div class="toast-stack">
      @for (t of toastService.toasts(); track t.id) {
        <div class="toast-item" [class]="'toast-item toast-' + t.type" (click)="toastService.dismiss(t.id)">
          <i class="bi" [class.bi-check-circle-fill]="t.type === 'success'"
             [class.bi-exclamation-triangle-fill]="t.type === 'danger'"
             [class.bi-info-circle-fill]="t.type === 'info'"></i>
          <span>{{ t.message }}</span>
        </div>
      }
    </div>
  `
})
export class ToastsComponent {
  toastService = inject(ToastService);
}
