import { Injectable, computed, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class LoadingService {
  private pending = signal(0);
  /** true tant qu'au moins une requête HTTP est en cours. */
  public isloading = computed(() => this.pending() > 0);

  public setLoading(value: boolean) {
    this.pending.update(n => Math.max(0, n + (value ? 1 : -1)));
  }
}
