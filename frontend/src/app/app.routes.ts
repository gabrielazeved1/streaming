import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './core/auth/auth.guards';

export const routes: Routes = [
  {
    path: 'entrar',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login/login').then((m) => m.Login),
  },
  {
    path: 'cadastro',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register/register').then((m) => m.Register),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./features/home/home').then((m) => m.Home),
  },
  {
    path: 'filmes/:id/assistir',
    canActivate: [authGuard],
    loadComponent: () => import('./features/catalog/movie-player/movie-player').then((m) => m.MoviePlayer),
  },
  {
    path: 'filmes/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./features/catalog/movie-detail/movie-detail').then((m) => m.MovieDetail),
  },
  {
    path: 'admin',
    canActivate: [authGuard, adminGuard],
    loadComponent: () => import('./features/admin/admin').then((m) => m.Admin),
  },
  {
    path: 'acesso-negado',
    canActivate: [authGuard],
    loadComponent: () => import('./features/access-denied/access-denied').then((m) => m.AccessDenied),
  },
  { path: '**', redirectTo: '' },
];
