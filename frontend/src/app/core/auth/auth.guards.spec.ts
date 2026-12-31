import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Role } from './auth.models';
import { adminGuard, authGuard, guestGuard } from './auth.guards';
import { SESSION_KEY } from './auth.service';

function storeSession(expiresAt: Date, role: Role = 'USER'): void {
  localStorage.setItem(
    SESSION_KEY,
    JSON.stringify({
      accessToken: 't',
      tokenType: 'Bearer',
      expiresAt: expiresAt.toISOString(),
      user: { id: 1, name: 'Ana', email: 'ana@exemplo.com', role },
    }),
  );
}

const inOneHour = () => new Date(Date.now() + 3_600_000);
const oneHourAgo = () => new Date(Date.now() - 3_600_000);
const route = {} as ActivatedRouteSnapshot;
const state = { url: '/admin' } as RouterStateSnapshot;

function run(guard: typeof authGuard): boolean | UrlTree {
  return TestBed.runInInjectionContext(() => guard(route, state)) as boolean | UrlTree;
}

function asUrl(result: boolean | UrlTree): string {
  return TestBed.inject(Router).serializeUrl(result as UrlTree);
}

describe('auth guards', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
  });

  describe('authGuard', () => {
    it('sends a visitor to login, remembering where they were going', () => {
      expect(asUrl(run(authGuard))).toBe('/entrar?voltar=%2Fadmin');
    });

    it('sends an expired session to login with the notice and erases it', () => {
      storeSession(oneHourAgo());
      expect(asUrl(run(authGuard))).toBe('/entrar?expirou=1&voltar=%2Fadmin');
      expect(localStorage.getItem(SESSION_KEY)).toBeNull();
    });

    it('lets an active session through', () => {
      storeSession(inOneHour());
      expect(run(authGuard)).toBe(true);
    });
  });

  describe('guestGuard', () => {
    it('sends a logged in person to the home page', () => {
      storeSession(inOneHour());
      expect(asUrl(run(guestGuard))).toBe('/');
    });

    it('lets visitors and expired sessions through', () => {
      expect(run(guestGuard)).toBe(true);
      storeSession(oneHourAgo());
      expect(run(guestGuard)).toBe(true);
    });
  });

  describe('adminGuard', () => {
    it('sends a regular user to the access denied page', () => {
      storeSession(inOneHour(), 'USER');
      expect(asUrl(run(adminGuard))).toBe('/acesso-negado');
    });

    it('lets an admin through', () => {
      storeSession(inOneHour(), 'ADMIN');
      expect(run(adminGuard)).toBe(true);
    });
  });
});
