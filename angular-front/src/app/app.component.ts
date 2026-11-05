import { Component, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { LoadingService } from './services/loading.service';
import { ThemeService } from './core/theme.service';
import { ToastsComponent } from './shared/toasts.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastsComponent],
  templateUrl: './app.component.html'
})
export class AppComponent {
  private router = inject(Router);
  loading = inject(LoadingService);
  themeService = inject(ThemeService);

  sidebarOpen = signal(false);
  pageTitle = signal('Tableau de bord');
  pageSubtitle = signal('');

  navItems = [
    { path: '/dashboard', label: 'Tableau de bord', icon: 'bi-grid-1x2-fill' },
    { path: '/customers', label: 'Clients', icon: 'bi-people-fill' },
    { path: '/accounts', label: 'Comptes bancaires', icon: 'bi-credit-card-2-front-fill' },
    { path: '/bot', label: 'Assistant IA', icon: 'bi-robot' }
  ];

  constructor() {
    this.router.events.pipe(filter(e => e instanceof NavigationEnd)).subscribe(() => {
      let route = this.router.routerState.snapshot.root;
      while (route.firstChild) route = route.firstChild;
      this.pageTitle.set(route.data['title'] ?? '');
      this.pageSubtitle.set(route.data['subtitle'] ?? '');
      this.sidebarOpen.set(false);
    });
  }
}
