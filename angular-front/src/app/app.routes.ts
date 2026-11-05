import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  {
    path: 'dashboard',
    title: 'Tableau de bord · E-Bank',
    data: { title: 'Tableau de bord', subtitle: "Vue d'ensemble de votre activité bancaire" },
    loadComponent: () => import('./pages/dashboard/dashboard.component').then(m => m.DashboardComponent)
  },
  {
    path: 'customers',
    title: 'Clients · E-Bank',
    data: { title: 'Clients', subtitle: 'Gérez les clients de la banque' },
    loadComponent: () => import('./pages/customers/customers.component').then(m => m.CustomersComponent)
  },
  {
    path: 'accounts',
    title: 'Comptes · E-Bank',
    data: { title: 'Comptes bancaires', subtitle: 'Consultez et créez des comptes' },
    loadComponent: () => import('./pages/accounts/accounts.component').then(m => m.AccountsComponent)
  },
  {
    path: 'bot',
    title: 'Assistant IA · E-Bank',
    data: { title: 'Assistant IA', subtitle: 'Posez vos questions en langage naturel' },
    loadComponent: () => import('./pages/bot/bot.component').then(m => m.BotComponent)
  },
  { path: '**', redirectTo: 'dashboard' }
];
