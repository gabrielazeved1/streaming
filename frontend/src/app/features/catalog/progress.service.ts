import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ContinueWatchingItem } from './catalog.models';

@Injectable({ providedIn: 'root' })
export class ProgressService {
  private readonly http = inject(HttpClient);

  save(movieId: number, positionSeconds: number): Observable<void> {
    return this.put(movieId, positionSeconds, false);
  }

  // o sendBeacon não serve: ele não leva o cabeçalho Authorization, e o token nunca vai no endereço
  saveOnExit(movieId: number, positionSeconds: number): Observable<void> {
    return this.put(movieId, positionSeconds, true);
  }

  continueWatching(): Observable<ContinueWatchingItem[]> {
    return this.http.get<ContinueWatchingItem[]>(`${environment.apiBaseUrl}/progress/continue-watching`);
  }

  private put(movieId: number, positionSeconds: number, keepalive: boolean): Observable<void> {
    return this.http.put<void>(`${environment.apiBaseUrl}/progress/${movieId}`, { positionSeconds }, { keepalive });
  }
}
