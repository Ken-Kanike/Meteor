import { Routes } from '@angular/router';
import { signedIn } from './core/auth.guard';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./pages/home/home.page').then((m) => m.HomePage), title: 'Meteor' },
  {
    path: 'dashboard',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/dashboard/dashboard.page').then((m) => m.DashboardPage),
    title: 'Dashboard · Meteor',
  },
  {
    path: 'hosts',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/hosts/hosts.page').then((m) => m.HostsPage),
    title: 'Hosts · Meteor',
  },
  { path: '**', redirectTo: '' },
];
