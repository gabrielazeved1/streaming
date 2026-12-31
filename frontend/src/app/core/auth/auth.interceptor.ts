import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { EMPTY, catchError, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith(environment.apiBaseUrl)) {
    return next(request);
  }
  const auth = inject(AuthService);
  const router = inject(Router);

  // sem isso o pedido sairia sem token, voltaria 401 como "pedido sem token" e ninguém levaria a pessoa ao login
  if (auth.state() === 'expired') {
    auth.logout();
    goToLoginWithNotice(router);
    return EMPTY;
  }

  const token = auth.token();
  const authorized = token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request;
  return next(authorized).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && token) {
        auth.logout();
        goToLoginWithNotice(router);
      } else if (error.status === 403) {
        router.navigate(['/acesso-negado']);
      }
      return throwError(() => error);
    }),
  );
};

function goToLoginWithNotice(router: Router): void {
  router.navigate(['/entrar'], { queryParams: { expirou: 1, voltar: router.url } });
}
