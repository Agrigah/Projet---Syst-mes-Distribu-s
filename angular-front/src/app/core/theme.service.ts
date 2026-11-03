import { Injectable, effect, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class ThemeService {
  readonly theme = signal<'light' | 'dark'>(this.initial());

  constructor() {
    effect(() => {
      document.documentElement.setAttribute('data-bs-theme', this.theme());
      try { localStorage.setItem('ebank-theme', this.theme()); } catch { /* ignore */ }
    });
  }

  toggle() { this.theme.update(t => (t === 'light' ? 'dark' : 'light')); }

  private initial(): 'light' | 'dark' {
    try {
      const saved = localStorage.getItem('ebank-theme');
      if (saved === 'light' || saved === 'dark') return saved;
    } catch { /* ignore */ }
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }
}
