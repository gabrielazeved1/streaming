import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { AuthResponse, UserResponse } from './auth.models';
import { AuthService, SESSION_KEY } from './auth.service';

const ana: UserResponse = { id: 1, name: 'Ana', email: 'ana@exemplo.com', role: 'USER' };

function authResponse(expiresAt: Date, user: UserResponse = ana): AuthResponse {
  return { accessToken: 'token-da-ana', tokenType: 'Bearer', expiresAt: expiresAt.toISOString(), user };
}

function storeSession(expiresAt: Date, user: UserResponse = ana): void {
  localStorage.setItem(SESSION_KEY, JSON.stringify(authResponse(expiresAt, user)));
}

const inOneHour = () => new Date(Date.now() + 3_600_000);
const oneHourAgo = () => new Date(Date.now() - 3_600_000);

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('registers and keeps the session', async () => {
    const result = firstValueFrom(service.register({ name: 'Ana', email: 'ana@exemplo.com', password: 'segredo123' }));
    const request = http.expectOne('/api/v1/auth/register');
    expect(request.request.method).toBe('POST');
    request.flush(authResponse(inOneHour()));
    await result;
    expect(service.token()).toBe('token-da-ana');
    expect(service.user()).toEqual(ana);
  });

  it('logs in and keeps the session', async () => {
    const result = firstValueFrom(service.login({ email: 'ana@exemplo.com', password: 'segredo123' }));
    const request = http.expectOne('/api/v1/auth/login');
    expect(request.request.method).toBe('POST');
    request.flush(authResponse(inOneHour()));
    await result;
    expect(service.state()).toBe('active');
  });

  it('reads the storage on every call, so logging out in another tab counts here', () => {
    storeSession(inOneHour());
    expect(service.token()).toBe('token-da-ana');
    localStorage.removeItem(SESSION_KEY);
    expect(service.token()).toBeNull();
    expect(service.state()).toBe('none');
  });

  it('reports an expired session without erasing it just by reading', () => {
    storeSession(oneHourAgo());
    expect(service.state()).toBe('expired');
    expect(service.token()).toBeNull();
    expect(service.user()).toBeNull();
    expect(localStorage.getItem(SESSION_KEY)).not.toBeNull();
  });

  it('treats unreadable storage as no session', () => {
    localStorage.setItem(SESSION_KEY, '{quebrado');
    expect(service.state()).toBe('none');
  });

  it('logs out by erasing the session', () => {
    storeSession(inOneHour());
    service.logout();
    expect(localStorage.getItem(SESSION_KEY)).toBeNull();
    expect(service.state()).toBe('none');
  });

  it('says admin only for ADMIN', () => {
    storeSession(inOneHour());
    expect(service.isAdmin()).toBe(false);
    storeSession(inOneHour(), { ...ana, role: 'ADMIN' });
    expect(service.isAdmin()).toBe(true);
  });

  it('loads the current user and refreshes the stored copy', async () => {
    storeSession(inOneHour());
    const result = firstValueFrom(service.loadMe());
    http.expectOne('/api/v1/auth/me').flush({ ...ana, name: 'Ana Souza' });
    expect((await result).name).toBe('Ana Souza');
    expect(service.user()?.name).toBe('Ana Souza');
  });
});
