import { Routes } from '@angular/router';
import { signedIn, signedOut } from './core/auth.guard';

export const routes: Routes = [
  {
    // Open to everyone at once: waiting for the sign-in service here would leave the page blank.
    path: '',
    loadComponent: () => import('./pages/home/home.page').then((m) => m.HomePage),
    title: 'Meteor · AI load tests for Apache JMeter',
  },
  {
    path: 'sign-in',
    canActivate: [signedOut],
    loadComponent: () => import('./pages/sign-in/sign-in.page').then((m) => m.SignInPage),
    data: { mode: 'sign-in' },
    title: 'Sign in · Meteor',
  },
  {
    path: 'sign-up',
    canActivate: [signedOut],
    loadComponent: () => import('./pages/sign-in/sign-in.page').then((m) => m.SignInPage),
    data: { mode: 'sign-up' },
    title: 'Create your account · Meteor',
  },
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
  {
    path: 'plans',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/plans/plans.page').then((m) => m.PlansPage),
    title: 'Plans · Meteor',
  },
  {
    path: 'plans/:id',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/plans/plan-detail.page').then((m) => m.PlanDetailPage),
    title: 'Plan · Meteor',
  },
  {
    path: 'runs',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/runs/runs.page').then((m) => m.RunsPage),
    title: 'Runs · Meteor',
  },
  {
    path: 'runs/:id',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/runs/run-detail.page').then((m) => m.RunDetailPage),
    title: 'Run · Meteor',
  },
  {
    path: 'runs/:id/report',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/runs/run-report.page').then((m) => m.RunReportPage),
    title: 'Report · Meteor',
  },
  {
    path: 'settings',
    canActivate: [signedIn],
    loadComponent: () => import('./pages/settings/settings.page').then((m) => m.SettingsPage),
    title: 'Settings · Meteor',
  },
  { path: '**', redirectTo: '' },
];
