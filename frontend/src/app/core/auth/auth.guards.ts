import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  switch (auth.state()) {
    case 'active':
      return true;
    case 'expired':
      auth.logout();
      return router.createUrlTree(['/entrar'], { queryParams: { expirou: 1, voltar: state.url } });
    default:
      return router.createUrlTree(['/entrar'], { queryParams: { voltar: state.url } });
  }
};

export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.state() === 'active' ? router.createUrlTree(['/']) : true;
};

// só navegação: quem autoriza de verdade é o servidor
export const adminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAdmin() ? true : router.createUrlTree(['/acesso-negado']);
};
