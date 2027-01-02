import { Location } from '@angular/common';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Observable, Subject, of, throwError } from 'rxjs';
import { Role, UserResponse } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { CatalogQuery } from '../catalog/catalog-query';
import { ContinueWatchingItem, Genre, MovieSummary, Page } from '../catalog/catalog.models';
import { CatalogService } from '../catalog/catalog.service';
import { ProgressService } from '../catalog/progress.service';
import { Home } from './home';

@Component({ template: '' })
class Blank {}

const movie = (id: number, title: string): MovieSummary => ({
  id, title, releaseYear: 1922, ageRating: '14', genres: [], coverUrl: null,
});

const pageOf = (content: MovieSummary[], page = 0, totalPages = 1, totalElements = content.length): Page<MovieSummary> => ({
  content, page, size: 20, totalElements, totalPages,
});

describe('Home', () => {
  let me: Subject<UserResponse>;
  let logout: ReturnType<typeof vi.fn>;
  let role: Role;
  let listMovies: ReturnType<typeof vi.fn<(query: CatalogQuery) => Observable<Page<MovieSummary>>>>;
  let listGenres: ReturnType<typeof vi.fn<() => Observable<Genre[]>>>;
  let continueWatching: ReturnType<typeof vi.fn<() => Observable<ContinueWatchingItem[]>>>;

  const ana = (role: Role = 'USER'): UserResponse => ({ id: 1, name: 'Ana', email: 'ana@exemplo.com', role });

  async function render(url = '/') {
    const harness = await RouterTestingHarness.create(url);
    await harness.fixture.whenStable();
    return harness;
  }

  const text = (harness: RouterTestingHarness) => harness.routeNativeElement!.textContent ?? '';
  const button = (harness: RouterTestingHarness, label: string) =>
    Array.from(harness.routeNativeElement!.querySelectorAll('button')).find((b) => b.textContent?.trim() === label) as
      | HTMLButtonElement
      | undefined;

  beforeEach(async () => {
    me = new Subject<UserResponse>();
    logout = vi.fn();
    role = 'USER';
    listMovies = vi.fn(() => of(pageOf([movie(7, 'Nosferatu')])));
    listGenres = vi.fn(() => of([]));
    continueWatching = vi.fn(() => of([]));
    await TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: '', component: Home },
          { path: 'filmes/:id', component: Blank },
        ]),
        { provide: CatalogService, useValue: { listMovies, listGenres } },
        { provide: ProgressService, useValue: { continueWatching } },
        { provide: AuthService, useValue: {
          user: () => ana(role),
          isAdmin: () => role === 'ADMIN',
          loadMe: () => me.asObservable(),
          logout,
        } },
      ],
    }).compileComponents();
  });

  it('shows the movies to continue above the catalog', async () => {
    continueWatching.mockReturnValue(
      of([{ movieId: 8, title: 'Big Buck Bunny', coverUrl: null, durationSeconds: 635, positionSeconds: 212 }]),
    );
    const harness = await render();
    const row = harness.routeNativeElement!.querySelector('a[data-continue-item]')!;
    const grid = harness.routeNativeElement!.querySelector('a[data-movie]')!;

    expect(continueWatching).toHaveBeenCalledTimes(1);
    expect(row.compareDocumentPosition(grid) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('keeps the catalog when the movies to continue cannot be loaded', async () => {
    continueWatching.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    const harness = await render();

    expect(harness.routeNativeElement!.querySelector('a[data-continue-item]')).toBeNull();
    expect(harness.routeNativeElement!.querySelector('a[data-movie]')?.textContent).toContain('Nosferatu');
  });

  it('shows the product name', async () => {
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('h1')?.textContent).toContain('Streaming');
  });

  it('greets the person with the stored name until the server answers', async () => {
    const harness = await render();
    expect(text(harness)).toContain('Olá, Ana');
  });

  it('greets the person with the name the server returns', async () => {
    const harness = await render();
    me.next({ ...ana(), name: 'Ana Souza' });
    await harness.fixture.whenStable();
    expect(text(harness)).toContain('Olá, Ana Souza');
  });

  it('hides the admin shortcut from a regular user', async () => {
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('a[href="/admin"]')).toBeNull();
  });

  it('shows the admin shortcut to an admin', async () => {
    role = 'ADMIN';
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('a[href="/admin"]')?.textContent).toContain('Área administrativa');
  });

  it('logs out and goes to login replacing the history entry', async () => {
    const harness = await render();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    harness.routeNativeElement!.querySelector<HTMLButtonElement>('button[data-action=logout]')!.click();
    expect(logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/entrar', { replaceUrl: true });
  });

  it('no longer shows the service health indicator', async () => {
    const harness = await render();
    expect(text(harness)).not.toContain('Serviço disponível');
    expect(text(harness)).not.toContain('Verificando o serviço');
  });

  it('asks for the first page without filters', async () => {
    await render();
    expect(listMovies).toHaveBeenCalledWith({ search: '', genreId: null, page: 0 });
  });

  it('shows one item per movie with its cover and a link to the details', async () => {
    listMovies.mockReturnValue(of(pageOf([movie(7, 'Nosferatu'), movie(8, 'Metropolis')])));
    const harness = await render();
    const links = harness.routeNativeElement!.querySelectorAll<HTMLAnchorElement>('a[data-movie]');
    expect(links.length).toBe(2);
    expect(links[0].getAttribute('href')).toBe('/filmes/7');
    expect(links[0].querySelector('app-movie-cover')).not.toBeNull();
    expect(links[0].textContent).toContain('Nosferatu');
  });

  it('carries the catalog address to the details page', async () => {
    listMovies.mockReturnValue(of(pageOf([movie(7, 'Nosferatu')], 1, 3, 41)));
    const harness = await render('/?pagina=2');
    harness.routeNativeElement!.querySelector<HTMLAnchorElement>('a[data-movie]')!.click();
    await harness.fixture.whenStable();
    expect(TestBed.inject(Router).url).toBe('/filmes/7');
    expect(TestBed.inject(Location).getState()).toEqual(expect.objectContaining({ catalogUrl: '/?pagina=2' }));
  });

  it('marks the grid as busy while the page has not arrived', async () => {
    listMovies.mockReturnValue(new Subject<Page<MovieSummary>>());
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('[aria-busy="true"]')).not.toBeNull();
  });

  it('hides the pagination when everything fits in one page', async () => {
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('nav[aria-label="Paginação"]')).toBeNull();
  });

  it('pages forward through the address', async () => {
    listMovies.mockReturnValue(of(pageOf([movie(7, 'Nosferatu')], 0, 3, 41)));
    const harness = await render();
    expect(text(harness)).toContain('Página 1 de 3');
    expect(button(harness, 'Anterior')!.disabled).toBe(true);

    button(harness, 'Próxima')!.click();
    await harness.fixture.whenStable();

    expect(TestBed.inject(Router).url).toBe('/?pagina=2');
    expect(listMovies).toHaveBeenLastCalledWith({ search: '', genreId: null, page: 1 });
  });

  it('disables the next button on the last page', async () => {
    listMovies.mockReturnValue(of(pageOf([movie(7, 'Nosferatu')], 2, 3, 41)));
    const harness = await render('/?pagina=3');
    expect(text(harness)).toContain('Página 3 de 3');
    expect(button(harness, 'Próxima')!.disabled).toBe(true);
  });

  it('says there are no movies yet when the catalog is empty', async () => {
    listMovies.mockReturnValue(of(pageOf([])));
    const harness = await render();
    expect(text(harness)).toContain('Nenhum filme disponível no momento.');
  });

  it('offers the way back when the page is beyond the last one', async () => {
    listMovies.mockReturnValue(of(pageOf([], 8, 3, 41)));
    const harness = await render('/?pagina=9');
    expect(text(harness)).toContain('Nenhum filme encontrado nesta página.');
    expect(harness.routeNativeElement!.querySelector('nav[aria-label="Paginação"]')).toBeNull();
    const back = harness.routeNativeElement!.querySelector<HTMLAnchorElement>('a[data-action=first-page]')!;
    expect(back.textContent).toContain('Voltar à primeira página');
    expect(back.getAttribute('href')).toBe('/');
  });

  describe('filters', () => {
    const genres: Genre[] = [{ id: 1, name: 'Ação' }, { id: 2, name: 'Comédia' }];
    const searchInput = (harness: RouterTestingHarness) =>
      harness.routeNativeElement!.querySelector<HTMLInputElement>('input[type="search"]')!;
    const genreSelect = (harness: RouterTestingHarness) =>
      harness.routeNativeElement!.querySelector<HTMLSelectElement>('select')!;

    afterEach(() => vi.useRealTimers());

    it('updates the address only after the person stops typing, replacing the history entry', async () => {
      const harness = await render('/?pagina=3');
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');
      // só a digitação usa relógio falso: o debounceTime do rxjs agenda com setInterval e mede com Date.now
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'Date'] });

      const input = searchInput(harness);
      input.value = 'nos';
      input.dispatchEvent(new Event('input'));
      vi.advanceTimersByTime(299);
      expect(navigate).not.toHaveBeenCalled();

      vi.advanceTimersByTime(1);
      vi.useRealTimers();
      await harness.fixture.whenStable();

      expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { busca: 'nos' }, replaceUrl: true }));
      expect(TestBed.inject(Router).url).toBe('/?busca=nos');
    });

    it('limits the search field to 100 characters', async () => {
      const harness = await render();
      expect(searchInput(harness).maxLength).toBe(100);
    });

    it('lists all genres and filters by the chosen one starting from the first page', async () => {
      listGenres.mockReturnValue(of(genres));
      const harness = await render('/?pagina=3');
      const select = genreSelect(harness);
      expect(Array.from(select.options).map((o) => o.textContent?.trim())).toEqual(['Todos os gêneros', 'Ação', 'Comédia']);
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');

      select.value = '2';
      select.dispatchEvent(new Event('change'));
      await harness.fixture.whenStable();

      expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { genero: 2 }, replaceUrl: false }));
      expect(TestBed.inject(Router).url).toBe('/?genero=2');
      expect(listMovies).toHaveBeenLastCalledWith({ search: '', genreId: 2, page: 0 });
    });

    it('restores the filters from the address', async () => {
      listGenres.mockReturnValue(of(genres));
      const harness = await render('/?busca=x&genero=2&pagina=3');
      expect(listMovies).toHaveBeenCalledWith({ search: 'x', genreId: 2, page: 2 });
      expect(searchInput(harness).value).toBe('x');
      expect(genreSelect(harness).value).toBe('2');
    });

    it('offers to clear the filters when the search finds nothing', async () => {
      listMovies.mockReturnValue(of(pageOf([])));
      const harness = await render('/?busca=xyz&genero=2');
      expect(text(harness)).toContain('Nenhum filme encontrado para essa busca.');
      expect(text(harness)).not.toContain('Nenhum filme disponível no momento.');

      button(harness, 'Limpar filtros')!.click();
      await harness.fixture.whenStable();

      expect(TestBed.inject(Router).url).toBe('/');
    });

    it('ignores an old answer that arrives after the new one', async () => {
      const answers = new Map<string, Subject<Page<MovieSummary>>>();
      listMovies.mockImplementation((query) => {
        const answer = new Subject<Page<MovieSummary>>();
        answers.set(query.search, answer);
        return answer;
      });
      const harness = await render('/?busca=a');
      await harness.navigateByUrl('/?busca=ab');

      answers.get('ab')!.next(pageOf([movie(2, 'Resposta nova')]));
      answers.get('a')!.next(pageOf([movie(1, 'Resposta antiga')]));
      await harness.fixture.whenStable();

      expect(text(harness)).toContain('Resposta nova');
      expect(text(harness)).not.toContain('Resposta antiga');
    });

    it('keeps the grid working when the genres fail to load', async () => {
      listGenres.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
      const harness = await render();
      expect(Array.from(genreSelect(harness).options).map((o) => o.textContent?.trim())).toEqual(['Todos os gêneros']);
      expect(text(harness)).toContain('Nosferatu');
    });
  });

  it.each([0, 500])('shows a friendly error and retries when the server answers %s', async (status) => {
    listMovies.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status })));
    const harness = await render();
    expect(text(harness)).toContain('Não conseguimos carregar o catálogo agora. Tente de novo em instantes.');

    button(harness, 'Tentar de novo')!.click();
    await harness.fixture.whenStable();

    expect(listMovies).toHaveBeenCalledTimes(2);
    expect(text(harness)).toContain('Nosferatu');
  });
});
