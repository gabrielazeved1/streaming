import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthResponse, LoginRequest, RegisterRequest, UserResponse } from './auth.models';

export const SESSION_KEY = 'streaming.session';

export type SessionState = 'none' | 'active' | 'expired';

// lê o localStorage a cada uso para que sair numa aba valha nas outras
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  register(request: RegisterRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${environment.apiBaseUrl}/auth/register`, request)
      .pipe(tap((response) => this.store(response)));
  }

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${environment.apiBaseUrl}/auth/login`, request)
      .pipe(tap((response) => this.store(response)));
  }

  loadMe(): Observable<UserResponse> {
    return this.http.get<UserResponse>(`${environment.apiBaseUrl}/auth/me`).pipe(
      tap((user) => {
        const session = this.read();
        if (session) {
          this.store({ ...session, user });
        }
      }),
    );
  }

  logout(): void {
    localStorage.removeItem(SESSION_KEY);
  }

  state(): SessionState {
    const session = this.read();
    if (!session) {
      return 'none';
    }
    return Date.parse(session.expiresAt) > Date.now() ? 'active' : 'expired';
  }

  token(): string | null {
    return this.activeSession()?.accessToken ?? null;
  }

  user(): UserResponse | null {
    return this.activeSession()?.user ?? null;
  }

  isAdmin(): boolean {
    return this.user()?.role === 'ADMIN';
  }

  private activeSession(): AuthResponse | null {
    return this.state() === 'active' ? this.read() : null;
  }

  private read(): AuthResponse | null {
    const raw = localStorage.getItem(SESSION_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as AuthResponse;
    } catch {
      // conteúdo corrompido não é sessão: quem chamar vê "sem sessão" e o login sobrescreve
      return null;
    }
  }

  private store(session: AuthResponse): void {
    localStorage.setItem(SESSION_KEY, JSON.stringify(session));
  }
}
