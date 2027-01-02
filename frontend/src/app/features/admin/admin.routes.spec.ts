import { TestBed } from '@angular/core/testing';
import { Route, Router, provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { routes } from '../../app.routes';
import { Role } from '../../core/auth/auth.models';
import { SESSION_KEY } from '../../core/auth/auth.service';
import { CatalogService } from '../catalog/catalog.service';
import { AdminService } from './admin.service';
import { AdminMovieEditor } from './movie-editor/admin-movie-editor';
import { AdminMovieList } from './movie-list/admin-movie-list';

function storeSession(role: Role): void {
  localStorage.setItem(
    SESSION_KEY,
    JSON.stringify({
      accessToken: 't',
      tokenType: 'Bearer',
      expiresAt: new Date(Date.now() + 3_600_000).toISOString(),
      user: { id: 1, name: 'Ana', email: 'ana@exemplo.com', role },
    }),
  );
}

const adminRoute = routes.find((route) => route.path === 'admin')!;
const movie = {
  id: 5, title: 'Filme', synopsis: '', releaseYear: 1926, ageRating: 'L', genres: [], coverUrl: null,
  status: 'DRAFT', durationSeconds: null, failureMessage: null, hasVideo: false,
  createdAt: '2027-01-02T10:00:00Z', updatedAt: '2027-01-02T10:00:00Z',
};

describe('admin routes', () => {
  beforeEach(async () => {
    localStorage.clear();
    // sem os providers da rota: o HttpClient com xhr dela iria à rede de verdade no teste
    const testRoutes: Route[] = routes.map((route) => (route === adminRoute ? { ...route, providers: [] } : route));
    await TestBed.configureTestingModule({
      providers: [
        provideRouter(testRoutes, withComponentInputBinding()),
        {
          provide: AdminService,
          useValue: {
            list: () => of({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
            get: () => of(movie),
          },
        },
        { provide: CatalogService, useValue: { listGenres: () => of([]) } },
      ],
    }).compileComponents();
  });

  afterEach(() => localStorage.clear());

  it('gives the admin area its own http client and admin service', () => {
    expect(adminRoute.providers?.length).toBe(2);
    expect(adminRoute.providers).toContain(AdminService);
  });

  it('loads the list, the new movie page and the movie page for an admin', async () => {
    storeSession('ADMIN');
    const harness = await RouterTestingHarness.create();
    expect(await harness.navigateByUrl('/admin')).toBeInstanceOf(AdminMovieList);
    expect(await harness.navigateByUrl('/admin/filmes/novo')).toBeInstanceOf(AdminMovieEditor);
    expect(await harness.navigateByUrl('/admin/filmes/5')).toBeInstanceOf(AdminMovieEditor);
  });

  it('sends a regular user to the access denied page', async () => {
    storeSession('USER');
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/admin/filmes/novo');
    expect(TestBed.inject(Router).url).toBe('/acesso-negado');
    expect(harness.routeNativeElement?.textContent).toContain('Acesso negado');
  });
});
