import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of } from 'rxjs';
import { environment } from '../../environments/environment';

export type HealthStatus = 'available' | 'unavailable';

@Injectable({ providedIn: 'root' })
export class HealthService {
  private readonly http = inject(HttpClient);

  check(): Observable<HealthStatus> {
    return this.http.get<{ status: string }>(environment.healthUrl).pipe(
      map((response): HealthStatus => (response.status === 'UP' ? 'available' : 'unavailable')),
      // banco fora (503), backend fora (502) ou sem rede: para quem usa a página, o serviço está indisponível
      catchError(() => of<HealthStatus>('unavailable')),
    );
  }
}
