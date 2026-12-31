import { TestBed } from '@angular/core/testing';
import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { SESSION_KEY } from './auth.service';

function storeSession(expiresAt: Date): void {
  localStorage.setItem(
    SESSION_KEY,
    JSON.stringify({
      accessToken: 'token-da-ana',
      tokenType: 'Bearer',
      expiresAt: expiresAt.toISOString(),
      user: { id: 1, name: 'Ana', email: 'ana@exemplo.com', role: 'USER' },
    }),
  );
}

describe('authInterceptor', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });

  afterEach(() => http.verify());

  it('sends the token only to our api', () => {
    storeSession(new Date(Date.now() + 3_600_000));
    client.get('/api/v1/x').subscribe();
    client.get('/actuator/health').subscribe();
    client.get('https://outro.exemplo/api/v1/x').subscribe();
    expect(http.expectOne('/api/v1/x').request.headers.get('Authorization')).toBe('Bearer token-da-ana');
    expect(http.expectOne('/actuator/health').request.headers.has('Authorization')).toBe(false);
    expect(http.expectOne('https://outro.exemplo/api/v1/x').request.headers.has('Authorization')).toBe(false);
  });

  it('ends the session and goes to login on 401 of a request that carried a token', async () => {
    storeSession(new Date(Date.now() + 3_600_000));
    const result = firstValueFrom(client.get('/api/v1/x')).catch((error: HttpErrorResponse) => error.status);
    http.expectOne('/api/v1/x').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(await result).toBe(401);
    expect(localStorage.getItem(SESSION_KEY)).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/entrar'], { queryParams: { expirou: 1, voltar: '/' } });
  });

  it('leaves a 401 of a request without token to the component', async () => {
    const result = firstValueFrom(client.post('/api/v1/auth/login', {})).catch(
      (error: HttpErrorResponse) => error.status,
    );
    http.expectOne('/api/v1/auth/login').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(await result).toBe(401);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('goes to the access denied page on 403 and keeps the session', async () => {
    storeSession(new Date(Date.now() + 3_600_000));
    const result = firstValueFrom(client.get('/api/v1/admin/x')).catch((error: HttpErrorResponse) => error.status);
    http.expectOne('/api/v1/admin/x').flush(null, { status: 403, statusText: 'Forbidden' });
    expect(await result).toBe(403);
    expect(localStorage.getItem(SESSION_KEY)).not.toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/acesso-negado']);
  });

  // regressão do achado B1 do speckit-analyze: o pedido saía sem token e a pessoa ficava presa na página
  it('does not send anything when the session has expired and goes to login with the notice', () => {
    storeSession(new Date(Date.now() - 3_600_000));
    client.get('/api/v1/x').subscribe();
    http.expectNone('/api/v1/x');
    expect(localStorage.getItem(SESSION_KEY)).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/entrar'], { queryParams: { expirou: 1, voltar: '/' } });
  });
});
