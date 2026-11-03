import { Injectable, signal } from '@angular/core';

export interface Toast { id: number; type: 'success' | 'danger' | 'info'; message: string; }

@Injectable({ providedIn: 'root' })
export class ToastService {
  private seq = 0;
  readonly toasts = signal<Toast[]>([]);

  success(message: string) { this.push('success', message); }
  error(message: string) { this.push('danger', message); }
  info(message: string) { this.push('info', message); }

  dismiss(id: number) { this.toasts.update(list => list.filter(t => t.id !== id)); }

  private push(type: Toast['type'], message: string) {
    const id = ++this.seq;
    this.toasts.update(list => [...list, { id, type, message }]);
    setTimeout(() => this.dismiss(id), 4000);
  }
}
