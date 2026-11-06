
import { Routes } from '@angular/router';

import { ClubDashboard } from './pages/club-dashboard/club-dashboard';
import { ClubCreation } from './pages/club-creation/club-creation';
import { Home } from './pages/home/home';
import { Login } from './pages/login/login';
import { Register } from './pages/register/register';

import { authGuard } from './core/auth/auth-guard';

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
    path: 'create-club',
    component: ClubCreation,
    canActivate: [authGuard],
  },
  {
    path: 'club',
    component: ClubDashboard,
    canActivate: [authGuard],
  },
];
