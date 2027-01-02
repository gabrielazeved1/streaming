import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Location } from '@angular/common';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Observable, of, throwError } from 'rxjs';
import { Page } from '../../catalog/catalog.models';
import { AdminMovie, MovieStatus } from '../admin.models';
import { AdminService } from '../admin.service';
import { AdminMovieList } from './admin-movie-list';

@Component({ template: '' })
class Blank {}

function movie(id: number, status: MovieStatus, extra: Partial<AdminMovie> = {}): AdminMovie {
  return {
    id, title: `Filme ${id}`, synopsis: '', releaseYear: 1920 + id, ageRating: 'L', genres: [], coverUrl: null,
    status, durationSeconds: null, failureMessage: null, hasVideo: status === 'READY',
    createdAt: '2027-01-02T10:00:00Z', updatedAt: '2027-01-02T10:00:00Z', ...extra,
  };
}

function page(content: AdminMovie[], extra: Partial<Page<AdminMovie>> = {}): Page<AdminMovie> {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: content.length ? 1 : 0, ...extra };
}

describe('AdminMovieList', () => {
  let list: ReturnType<typeof vi.fn<(status: MovieStatus | null, page: number) => Observable<Page<AdminMovie>>>>;
  let remove: ReturnType<typeof vi.fn<(id: number) => Observable<void>>>;

  async function render(url = '/admin') {
    const harness = await RouterTestingHarness.create(url);
    await harness.fixture.whenStable();
    return harness;
  }

  const element = (harness: RouterTestingHarness) => harness.routeNativeElement as HTMLElement;

  beforeEach(async () => {
    list = vi.fn(() =>
      of(page([movie(1, 'DRAFT'), movie(2, 'PROCESSING'), movie(3, 'READY'),
        movie(4, 'FAILED', { failureMessage: 'A conversão falhou: moov atom not found' })])),
    );
    remove = vi.fn(() => of(undefined));
    await TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'admin', component: AdminMovieList },
          { path: 'admin/filmes/:id', component: Blank },
          { path: 'admin/filmes', component: Blank },
        ]),
        { provide: AdminService, useValue: { list, remove } },
      ],
    }).compileComponents();
  });

  afterEach(() => vi.restoreAllMocks());

  it('shows every movie with year, status label and failure message', async () => {
    const harness = await render();
    const items = element(harness).querySelectorAll('[data-movie]');
    expect(items.length).toBe(4);
    expect([...element(harness).querySelectorAll('[data-status]')].map((badge) => badge.textContent?.trim())).toEqual([
      'Rascunho', 'Em conversão', 'Disponível', 'Falhou',
    ]);
    expect(items[0].textContent).toContain('1921');
    expect(element(harness).querySelector('[data-failure]')?.textContent).toContain('moov atom not found');
    expect(items[0].querySelector('a')?.getAttribute('href')).toBe('/admin/filmes/1');
    expect(items[0].querySelector('app-movie-cover')).not.toBeNull();
  });

  it('links to the new movie page', async () => {
    const harness = await render();
    expect(element(harness).querySelector('a[data-action=new]')?.getAttribute('href')).toBe('/admin/filmes/novo');
  });

  it('reads the page from the address', async () => {
    await render('/admin?page=2');
    expect(list).toHaveBeenCalledWith(null, 2);
  });

  describe('status filter', () => {
    const filterButtons = (harness: RouterTestingHarness) =>
      [...element(harness).querySelectorAll<HTMLButtonElement>('[data-filter] button')];

    it('offers every status and all of them together', async () => {
      const harness = await render();
      expect(filterButtons(harness).map((button) => button.textContent?.trim())).toEqual([
        'Todos', 'Rascunho', 'Em conversão', 'Disponível', 'Falhou',
      ]);
      expect(filterButtons(harness)[0].getAttribute('aria-pressed')).toBe('true');
    });

    it('reads the status and the page from the address', async () => {
      const harness = await render('/admin?status=FAILED&page=2');
      expect(list).toHaveBeenCalledWith('FAILED', 2);
      expect(filterButtons(harness)[4].getAttribute('aria-pressed')).toBe('true');
    });

    it('ignores an unknown status in the address', async () => {
      await render('/admin?status=QUALQUER');
      expect(list).toHaveBeenCalledWith(null, 0);
    });

    it('puts the chosen status in the address, back on the first page', async () => {
      const harness = await render('/admin?page=3');
      filterButtons(harness)[4].click();
      await harness.fixture.whenStable();
      expect(TestBed.inject(Router).url).toBe('/admin?status=FAILED');
      expect(list).toHaveBeenLastCalledWith('FAILED', 0);
    });

    it('keeps the status when changing pages', async () => {
      list.mockReturnValue(of(page([movie(4, 'FAILED')], { totalElements: 30, totalPages: 2 })));
      const harness = await render('/admin?status=FAILED');
      element(harness).querySelectorAll<HTMLButtonElement>('nav[aria-label=Paginação] button')[1].click();
      await harness.fixture.whenStable();
      expect(TestBed.inject(Router).url).toBe('/admin?status=FAILED&page=1');
    });

    it('says when no movie has the chosen status', async () => {
      list.mockReturnValue(of(page([])));
      const harness = await render('/admin?status=READY');
      expect(element(harness).textContent).toContain('Nenhum filme com esse status.');
      expect(element(harness).querySelector('[data-empty]')).toBeNull();
    });

    it('sends its own address to the movie page', async () => {
      const harness = await render('/admin?status=FAILED');
      element(harness).querySelector<HTMLAnchorElement>('[data-movie] a')!.click();
      await harness.fixture.whenStable();
      expect(TestBed.inject(Location).getState()).toEqual(
        expect.objectContaining({ listUrl: '/admin?status=FAILED' }),
      );
    });
  });

  it('goes to the next page through the address', async () => {
    list.mockReturnValue(of(page([movie(1, 'DRAFT')], { totalElements: 30, totalPages: 2 })));
    const harness = await render();
    element(harness).querySelectorAll<HTMLButtonElement>('nav button')[1].click();
    await harness.fixture.whenStable();
    expect(list).toHaveBeenLastCalledWith(null, 1);
  });

  it('disables removal while converting and names the movie for screen readers', async () => {
    const harness = await render();
    const buttons = element(harness).querySelectorAll<HTMLButtonElement>('button[data-action=remove]');
    expect(buttons[1].disabled).toBe(true);
    expect(buttons[1].title).toBe('Não é possível remover um filme em conversão.');
    expect(buttons[0].disabled).toBe(false);
    expect(buttons[0].getAttribute('aria-label')).toBe('Remover Filme 1');
  });

  it('removes after confirmation and reloads the page', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    const harness = await render();
    element(harness).querySelector<HTMLButtonElement>('button[data-action=remove]')!.click();
    await harness.fixture.whenStable();
    expect(confirm).toHaveBeenCalledWith('Remover «Filme 1»? A capa, o vídeo e o progresso de todos serão apagados.');
    expect(remove).toHaveBeenCalledWith(1);
    expect(list).toHaveBeenCalledTimes(2);
  });

  it('does nothing when the removal is not confirmed', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    const harness = await render();
    element(harness).querySelector<HTMLButtonElement>('button[data-action=remove]')!.click();
    expect(remove).not.toHaveBeenCalled();
  });

  it('explains a conflict when the movie started converting', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    remove.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const harness = await render();
    element(harness).querySelector<HTMLButtonElement>('button[data-action=remove]')!.click();
    await harness.fixture.whenStable();
    expect(element(harness).querySelector('[role=alert]')?.textContent).toContain(
      'Este filme entrou em conversão e não pode ser removido agora.',
    );
  });

  it('invites to create the first movie when there are none', async () => {
    list.mockReturnValue(of(page([])));
    const harness = await render();
    expect(element(harness).querySelector('[data-empty]')?.textContent).toContain('Nenhum filme ainda. Crie o primeiro.');
  });

  it('offers to try again when the server is down', async () => {
    list.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })));
    const harness = await render();
    expect(element(harness).textContent).toContain('Não conseguimos falar com o servidor agora.');
    [...element(harness).querySelectorAll('button')].find((b) => b.textContent?.includes('Tentar de novo'))!.click();
    await harness.fixture.whenStable();
    expect(element(harness).querySelectorAll('[data-movie]').length).toBe(4);
  });

  describe('while something is converting', () => {
    afterEach(() => vi.useRealTimers());

    it('refreshes the same page every 5 seconds until nothing is converting', async () => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'] });
      list.mockReturnValueOnce(of(page([movie(1, 'PROCESSING')])))
        .mockReturnValueOnce(of(page([movie(1, 'PROCESSING')])))
        .mockReturnValue(of(page([movie(1, 'READY')])));
      await render('/admin?page=1');
      expect(list).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(5000);
      expect(list).toHaveBeenCalledTimes(2);
      expect(list).toHaveBeenLastCalledWith(null, 1);
      vi.advanceTimersByTime(5000);
      expect(list).toHaveBeenCalledTimes(3);
      vi.advanceTimersByTime(15000);
      expect(list).toHaveBeenCalledTimes(3);
    });

    it('keeps refreshing with the status filter on', async () => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'] });
      list.mockReturnValue(of(page([movie(1, 'PROCESSING')])));
      await render('/admin?status=PROCESSING');
      vi.advanceTimersByTime(5000);
      expect(list).toHaveBeenCalledTimes(2);
      expect(list).toHaveBeenLastCalledWith('PROCESSING', 0);
    });

    it('does not refresh when nothing is converting', async () => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'] });
      list.mockReturnValue(of(page([movie(1, 'READY'), movie(2, 'FAILED')])));
      await render();
      vi.advanceTimersByTime(15000);
      expect(list).toHaveBeenCalledTimes(1);
    });
  });
});
