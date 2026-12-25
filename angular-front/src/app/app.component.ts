import { Component, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { LoadingService } from './services/loading.service';
import { ThemeService } from './core/theme.service';
import { ToastsComponent } from './shared/toasts.component';

import { AuthService } from './core/auth.service';
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastsComponent],
  templateUrl: './app.component.html'
})
export class AppComponent {
  auth = inject(AuthService);
  private router = inject(Router);
  loading = inject(LoadingService);
  themeService = inject(ThemeService);

  sidebarOpen = signal(false);
  pageTitle = signal('Tableau de bord');
  pageSubtitle = signal('');

  get navItems() { return [
    ...(this.auth.advisor ? [
    { path: '/credits', label: 'Demandes de crédit', icon: 'bi-file-earmark-text' },
    { path: '/dashboard', label: 'Tableau de bord', icon: 'bi-grid-1x2-fill' },
    { path: '/customers', label: 'Clients', icon: 'bi-people-fill' },
    { path: '/accounts', label: 'Comptes bancaires', icon: 'bi-credit-card-2-front-fill' },
    { path: '/bot', label: 'Assistant IA', icon: 'bi-robot' }
  ] : [
    { path: '/credits', label: 'Vue d’ensemble', icon: 'bi-grid-1x2' },
    { path: '/client/new-credit', label: 'Nouvelle demande', icon: 'bi-plus-square' },
    { path: '/client/requests', label: 'Mes crédits', icon: 'bi-file-earmark-text' },
    { path: '/client/notifications', label: 'Notifications', icon: 'bi-bell' },
    { path: '/client/telegram', label: 'Telegram', icon: 'bi-telegram' },
    { path: '/client/profile', label: 'Mon profil', icon: 'bi-person-circle' }
  ])]; }

  get userInitial() { return this.auth.username?.slice(0, 2).toUpperCase() || 'EB'; }

  constructor() {
    this.router.events.pipe(filter(e => e instanceof NavigationEnd)).subscribe(() => {
      let route = this.router.routerState.snapshot.root;
      while (route.firstChild) route = route.firstChild;
      const isClientOverview = route.routeConfig?.path === 'credits' && !this.auth.advisor;
      this.pageTitle.set(isClientOverview ? 'Vue d’ensemble' : (route.data['title'] ?? ''));
      this.pageSubtitle.set(isClientOverview ? 'Votre espace personnel' : (route.data['subtitle'] ?? ''));
      this.sidebarOpen.set(false);
    });
  }
}
