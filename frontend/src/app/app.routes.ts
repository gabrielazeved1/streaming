import { provideHttpClient, withInterceptors, withXhr } from '@angular/common/http';
import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './core/auth/auth.guards';
import { authInterceptor } from './core/auth/auth.interceptor';
import { AdminService } from './features/admin/admin.service';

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
    // o fetch não informa o andamento do envio, e o resto da aplicação precisa dele pelo keepalive da 005
    // o AdminService é provido de novo aqui para usar este HttpClient, e não o da raiz
    providers: [provideHttpClient(withXhr(), withInterceptors([authInterceptor])), AdminService],
    children: [
      {
        path: '',
        loadComponent: () => import('./features/admin/movie-list/admin-movie-list').then((m) => m.AdminMovieList),
      },
      {
        path: 'filmes/novo',
        loadComponent: () =>
          import('./features/admin/movie-editor/admin-movie-editor').then((m) => m.AdminMovieEditor),
      },
      {
        path: 'filmes/:id',
        loadComponent: () =>
          import('./features/admin/movie-editor/admin-movie-editor').then((m) => m.AdminMovieEditor),
      },
    ],
  },
  {
    path: 'acesso-negado',
    canActivate: [authGuard],
    loadComponent: () => import('./features/access-denied/access-denied').then((m) => m.AccessDenied),
  },
  { path: '**', redirectTo: '' },
];
