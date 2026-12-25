import { Routes, Router } from '@angular/router';
import { inject } from '@angular/core';
import { AuthService } from './core/auth.service';
const advisorGuard = () => inject(AuthService).advisor || inject(Router).createUrlTree(['/credits']);
const clientGuard = () => {
  const auth = inject(AuthService);
  return (auth.customer && !auth.advisor) || inject(Router).createUrlTree(['/credits']);
};
const creditPage = () => import('./pages/credits/credits.component').then(m => m.CreditsComponent);

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'credits' },
  { path: 'credits', data: {title:'Demandes de crédit',subtitle:'Dépôt, décision et suivi',view:'overview'}, loadComponent: creditPage },
  { path: 'client/new-credit', canActivate: [clientGuard], data: {title:'Nouvelle demande',subtitle:'Déposer une demande de crédit',view:'new'}, loadComponent: creditPage },
  { path: 'client/requests', canActivate: [clientGuard], data: {title:'Mes crédits',subtitle:'Consulter et suivre vos demandes',view:'requests'}, loadComponent: creditPage },
  { path: 'client/notifications', canActivate: [clientGuard], data: {title:'Notifications',subtitle:'Vos décisions et mises à jour',view:'notifications'}, loadComponent: creditPage },
  { path: 'client/telegram', canActivate: [clientGuard], data: {title:'Telegram',subtitle:'Gérer votre compte associé',view:'telegram'}, loadComponent: creditPage },
  { path: 'client/profile', canActivate: [clientGuard], data: {title:'Mon profil',subtitle:'Votre identité et votre sécurité',view:'profile'}, loadComponent: creditPage },
  {
    canActivate: [advisorGuard],
    path: 'dashboard',
    title: 'Tableau de bord · E-Bank',
    data: { title: 'Tableau de bord', subtitle: "Vue d'ensemble de votre activité bancaire" },
    loadComponent: () => import('./pages/dashboard/dashboard.component').then(m => m.DashboardComponent)
  },
  {
    canActivate: [advisorGuard],
    path: 'customers',
    title: 'Clients · E-Bank',
    data: { title: 'Clients', subtitle: 'Gérez les clients de la banque' },
    loadComponent: () => import('./pages/customers/customers.component').then(m => m.CustomersComponent)
  },
  {
    canActivate: [advisorGuard],
    path: 'accounts',
    title: 'Comptes · E-Bank',
    data: { title: 'Comptes bancaires', subtitle: 'Consultez et créez des comptes' },
    loadComponent: () => import('./pages/accounts/accounts.component').then(m => m.AccountsComponent)
  },
  {
    canActivate: [advisorGuard],
    path: 'bot',
    title: 'Assistant IA · E-Bank',
    data: { title: 'Assistant IA', subtitle: 'Posez vos questions en langage naturel' },
    loadComponent: () => import('./pages/bot/bot.component').then(m => m.BotComponent)
  },
  { path: '**', redirectTo: 'credits' }
];
