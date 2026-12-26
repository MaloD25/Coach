
import { Routes } from '@angular/router';

import { ClubDashboard } from './pages/club-dashboard/club-dashboard';
import { ClubCreation } from './pages/club-creation/club-creation';
import { ServiceUnavailable } from './pages/service-unavailable/service-unavailable';

import { Home } from './pages/home/home';
import { Login } from './pages/login/login';
import { Register } from './pages/register/register';
import { ClubSquad } from './pages/club-squad/club-squad';
import { authGuard } from './core/auth/auth-guard';
import { ClubMatchRoute } from './pages/club-match/club-match-route';
import { ClubLife } from './pages/club-life/club-life';
import {
  clubRequiredGuard,
  clubCreationGuard
} from './core/club/club-guards';

import { ClubPacks } from './pages/club-packs/club-packs';
import { ClubCalendar } from './pages/club-calendar/club-calendar';
import { ClubSeasonReport } from './pages/club-season-report/club-season-report';
import { ClubShop } from './pages/club-shop/club-shop';

export const routes: Routes = [
  {
    path: '',
    component: Home,
  },
  {
    path: 'login',
    component: Login,
  },
  {
    path: 'register',
    component: Register,
  },
  {
    path: 'confidentialite',
    loadComponent: () => import('./pages/privacy/privacy').then(page => page.Privacy),
  },
  {
    path: 'create-club',
    component: ClubCreation,
    canActivate: [authGuard, clubCreationGuard],
  },
  {
    path: 'club/squad',
    component: ClubSquad,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/packs',
    component: ClubPacks,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/calendar',
    component: ClubCalendar,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/season-report',
    component: ClubSeasonReport,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/match/:matchId',
    component: ClubMatchRoute,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/life',
    component: ClubLife,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club/shop',
    component: ClubShop,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'club',
    component: ClubDashboard,
    canActivate: [authGuard, clubRequiredGuard],
  },
  {
    path: 'service-unavailable',
    component: ServiceUnavailable,
  },
];
