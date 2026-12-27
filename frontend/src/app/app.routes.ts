
import { Routes } from '@angular/router';

import { Home } from './pages/home/home';
import { authGuard } from './core/auth/auth-guard';
import {
  clubRequiredGuard,
  clubCreationGuard
} from './core/club/club-guards';

export const routes: Routes = [
  {
    path: '',
    component: Home,
  },
  {
    path: 'login',
    loadComponent: () => import('./pages/login/login').then(page => page.Login),
  },
  {
    path: 'register',
    loadComponent: () => import('./pages/register/register').then(page => page.Register),
  },
  {
    path: 'confidentialite',
    loadComponent: () => import('./pages/privacy/privacy').then(page => page.Privacy),
  },
  {
    path: 'create-club',
    loadComponent: () => import('./pages/club-creation/club-creation').then(page => page.ClubCreation),
    canActivate: [authGuard, clubCreationGuard],
  },
  {
    path: 'club/squad',
    loadComponent: () => import('./pages/club-squad/club-squad').then(page => page.ClubSquad),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/packs',
    loadComponent: () => import('./pages/club-packs/club-packs').then(page => page.ClubPacks),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/calendar',
    loadComponent: () => import('./pages/club-calendar/club-calendar').then(page => page.ClubCalendar),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/season-report',
    loadComponent: () => import('./pages/club-season-report/club-season-report').then(page => page.ClubSeasonReport),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/match/:matchId',
    loadComponent: () => import('./pages/club-match/club-match-route').then(page => page.ClubMatchRoute),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/life',
    loadComponent: () => import('./pages/club-life/club-life').then(page => page.ClubLife),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/shop',
    loadComponent: () => import('./pages/club-shop/club-shop').then(page => page.ClubShop),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club',
    loadComponent: () => import('./pages/club-dashboard/club-dashboard').then(page => page.ClubDashboard),
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'service-unavailable',
    loadComponent: () => import('./pages/service-unavailable/service-unavailable').then(page => page.ServiceUnavailable),
  },
];
