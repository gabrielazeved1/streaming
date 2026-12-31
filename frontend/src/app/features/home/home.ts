import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { EMPTY, catchError, map } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { HealthService, HealthStatus } from '../../core/health.service';

type PageStatus = HealthStatus | 'checking';

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  templateUrl: './home.html',
})
export class Home {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly isAdmin = this.auth.isAdmin();

  protected readonly status = toSignal<PageStatus, PageStatus>(inject(HealthService).check(), {
    initialValue: 'checking',
  });

  // o /me confirma que a conta ainda existe; num 401 o interceptor leva ao login
  protected readonly name = toSignal(
    this.auth.loadMe().pipe(
      map((user) => user.name),
      catchError(() => EMPTY),
    ),
    { initialValue: this.auth.user()?.name ?? '' },
  );

  protected logout(): void {
    this.auth.logout();
    this.router.navigateByUrl('/entrar', { replaceUrl: true });
  }
}
