import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Observable, of, throwError } from 'rxjs';
import { Genre } from '../../catalog/catalog.models';
import { CatalogService } from '../../catalog/catalog.service';
import { AdminMovie, MovieRequest } from '../admin.models';
import { AdminService } from '../admin.service';
import { AdminMovieEditor } from './admin-movie-editor';

@Component({ template: '' })
class Blank {}

const genres: Genre[] = [{ id: 1, name: 'Ação' }, { id: 6, name: 'Drama' }];
const general: AdminMovie = {
  id: 42, title: 'A General', synopsis: 'Guerra Civil.', releaseYear: 1926, ageRating: 'L', genres: [genres[0]],
  coverUrl: null, status: 'DRAFT', durationSeconds: null, failureMessage: null, hasVideo: false,
  createdAt: '2027-01-02T10:00:00Z', updatedAt: '2027-01-02T10:00:00Z',
};

describe('AdminMovieEditor', () => {
  let get: ReturnType<typeof vi.fn<(id: number) => Observable<AdminMovie>>>;
  let create: ReturnType<typeof vi.fn<(request: MovieRequest) => Observable<AdminMovie>>>;
  let update: ReturnType<typeof vi.fn<(id: number, request: MovieRequest) => Observable<AdminMovie>>>;

  async function render(url: string) {
    const harness = await RouterTestingHarness.create(url);
    await harness.fixture.whenStable();
    return harness;
  }

  const element = (harness: RouterTestingHarness) => harness.routeNativeElement as HTMLElement;

  function type(harness: RouterTestingHarness, selector: string, value: string): void {
    const input = element(harness).querySelector<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event(input instanceof HTMLSelectElement ? 'change' : 'input'));
  }

  function fillValidForm(harness: RouterTestingHarness): void {
    type(harness, '#title', 'A General');
    type(harness, '#synopsis', 'Guerra Civil.');
    type(harness, '#releaseYear', '1926');
    type(harness, '#ageRating', 'L');
    element(harness).querySelector<HTMLInputElement>('input[data-genre="1"]')!.click();
  }

  async function submit(harness: RouterTestingHarness): Promise<void> {
    element(harness).querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    await harness.fixture.whenStable();
  }

  const errorOf = (harness: RouterTestingHarness, field: string) =>
    element(harness).querySelector(`#${field}-error`)?.textContent?.trim();

  beforeEach(async () => {
    get = vi.fn(() => of(general));
    create = vi.fn(() => of(general));
    update = vi.fn((_id, request) => of({ ...general, title: request.title }));
    await TestBed.configureTestingModule({
      providers: [
        provideRouter(
          [
            { path: 'admin', component: Blank },
            { path: 'admin/filmes/novo', component: AdminMovieEditor },
            { path: 'admin/filmes/:id', component: AdminMovieEditor },
          ],
          withComponentInputBinding(),
        ),
        { provide: AdminService, useValue: { get, create, update } },
        { provide: CatalogService, useValue: { listGenres: () => of(genres) } },
      ],
    }).compileComponents();
  });

  it('asks to save before sending cover and video', async () => {
    const harness = await render('/admin/filmes/novo');
    expect(element(harness).textContent).toContain('Salve o filme para enviar capa e vídeo.');
    expect(get).not.toHaveBeenCalled();
  });

  it('creates the movie and goes to its page replacing the address', async () => {
    const harness = await render('/admin/filmes/novo');
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate');
    fillValidForm(harness);
    await submit(harness);
    expect(create).toHaveBeenCalledWith({
      title: 'A General', synopsis: 'Guerra Civil.', releaseYear: 1926, ageRating: 'L', genreIds: [1],
    });
    expect(navigate).toHaveBeenCalledWith(['/admin/filmes', 42], { replaceUrl: true });
  });

  it('requires title, year, rating and at least one genre', async () => {
    const harness = await render('/admin/filmes/novo');
    await submit(harness);
    expect(create).not.toHaveBeenCalled();
    expect(errorOf(harness, 'title')).toBe('Informe o título.');
    expect(errorOf(harness, 'releaseYear')).toBe('Informe o ano.');
    expect(errorOf(harness, 'ageRating')).toBe('Escolha uma classificação indicativa válida.');
    expect(errorOf(harness, 'genreIds')).toBe('Escolha ao menos um gênero.');
  });

  it('rejects a title made only of spaces and years outside the range', async () => {
    const harness = await render('/admin/filmes/novo');
    fillValidForm(harness);
    type(harness, '#title', '   ');
    type(harness, '#releaseYear', '1887');
    await submit(harness);
    const lastYear = new Date().getFullYear() + 1;
    expect(errorOf(harness, 'title')).toBe('Informe o título.');
    expect(errorOf(harness, 'releaseYear')).toBe(`O ano precisa estar entre 1888 e ${lastYear}.`);
    expect(create).not.toHaveBeenCalled();
  });

  it('counts the synopsis characters', async () => {
    const harness = await render('/admin/filmes/novo');
    type(harness, '#synopsis', 'abc');
    harness.fixture.detectChanges();
    expect(element(harness).querySelector('[data-synopsis-count]')?.textContent?.trim()).toBe('3/2000');
  });

  it('puts the server field errors on the right field', async () => {
    create.mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { errors: [{ field: 'genreIds', message: 'Gênero inexistente.' }] },
    })));
    const harness = await render('/admin/filmes/novo');
    fillValidForm(harness);
    await submit(harness);
    expect(errorOf(harness, 'genreIds')).toBe('Gênero inexistente.');
  });

  it('loads an existing movie with its status and saves the changes', async () => {
    get.mockReturnValue(of({ ...general, status: 'FAILED', failureMessage: 'A conversão falhou: x' }));
    const harness = await render('/admin/filmes/42');
    expect(get).toHaveBeenCalledWith(42);
    expect(element(harness).querySelector<HTMLInputElement>('#title')!.value).toBe('A General');
    expect(element(harness).querySelector<HTMLInputElement>('input[data-genre="1"]')!.checked).toBe(true);
    expect(element(harness).querySelector('[data-status]')?.textContent?.trim()).toBe('Falhou');
    expect(element(harness).querySelector('[data-failure]')?.textContent).toContain('A conversão falhou: x');

    type(harness, '#title', 'A General (1926)');
    await submit(harness);
    expect(update).toHaveBeenCalledWith(42, expect.objectContaining({ title: 'A General (1926)', genreIds: [1] }));
    expect(element(harness).querySelector('[role=status]')?.textContent).toContain('Alterações salvas.');
  });

  it('goes back to the list address it came from', async () => {
    const harness = await RouterTestingHarness.create();
    await TestBed.inject(Router).navigateByUrl('/admin/filmes/42', { state: { listUrl: '/admin?status=FAILED&page=2' } });
    await harness.fixture.whenStable();
    expect(element(harness).querySelector('a[data-action=back]')?.getAttribute('href')).toBe('/admin?status=FAILED&page=2');
  });

  it('goes back to the list when opened directly or from elsewhere', async () => {
    const harness = await RouterTestingHarness.create();
    await TestBed.inject(Router).navigateByUrl('/admin/filmes/42', { state: { listUrl: '/filmes/1' } });
    await harness.fixture.whenStable();
    expect(element(harness).querySelector('a[data-action=back]')?.getAttribute('href')).toBe('/admin');
  });

  it('says the movie was not found and links to the list', async () => {
    get.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    const harness = await render('/admin/filmes/999');
    expect(element(harness).textContent).toContain('Filme não encontrado.');
    expect(element(harness).querySelector('a[href="/admin"]')).not.toBeNull();
  });

  describe('while converting', () => {
    afterEach(() => vi.useRealTimers());

    it('asks for the status every 5 seconds until the movie leaves PROCESSING', async () => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'] });
      get.mockReturnValueOnce(of({ ...general, status: 'PROCESSING' }))
        .mockReturnValueOnce(of({ ...general, status: 'PROCESSING' }))
        .mockReturnValue(of({ ...general, status: 'READY', hasVideo: true }));
      const harness = await render('/admin/filmes/42');
      expect(get).toHaveBeenCalledTimes(1);

      vi.advanceTimersByTime(5000);
      expect(get).toHaveBeenCalledTimes(2);
      vi.advanceTimersByTime(5000);
      expect(get).toHaveBeenCalledTimes(3);
      vi.advanceTimersByTime(15000);
      expect(get).toHaveBeenCalledTimes(3);

      vi.useRealTimers();
      await harness.fixture.whenStable();
      expect(element(harness).querySelector('[data-status]')?.textContent?.trim()).toBe('Disponível');
      expect(element(harness).querySelector('a[data-action=see-in-catalog]')?.getAttribute('href')).toBe('/filmes/42');
    });

    it('does not ask again when the movie is not converting', async () => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'] });
      await render('/admin/filmes/42');
      vi.advanceTimersByTime(15000);
      expect(get).toHaveBeenCalledTimes(1);
    });

    it('keeps what the admin is typing while the status refreshes', async () => {
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval', 'setTimeout', 'clearTimeout'] });
      get.mockReturnValue(of({ ...general, status: 'PROCESSING' }));
      const harness = await render('/admin/filmes/42');
      type(harness, '#title', 'Título em edição');
      vi.advanceTimersByTime(5000);
      expect(get).toHaveBeenCalledTimes(2);
      expect(element(harness).querySelector<HTMLInputElement>('#title')!.value).toBe('Título em edição');
    });
  });

  it('shows the video upload and reloads the movie after sending it', async () => {
    const harness = await render('/admin/filmes/42');
    const upload = element(harness).querySelector('app-video-upload');
    expect(upload).not.toBeNull();
    get.mockReturnValue(of({ ...general, status: 'PROCESSING' }));
    harness.fixture.debugElement.query((node) => node.name === 'app-video-upload')
      .triggerEventHandler('changed');
    await harness.fixture.whenStable();
    expect(get).toHaveBeenCalledTimes(2);
    expect(element(harness).querySelector('[data-status]')?.textContent?.trim()).toBe('Em conversão');
  });

  it('shows the cover upload and reloads the movie after sending it', async () => {
    const harness = await render('/admin/filmes/42');
    expect(element(harness).querySelector('app-cover-upload')).not.toBeNull();
    get.mockReturnValue(of({ ...general, coverUrl: '/covers/42.jpg' }));
    harness.fixture.debugElement.query((node) => node.name === 'app-cover-upload')
      .triggerEventHandler('changed');
    await harness.fixture.whenStable();
    expect(get).toHaveBeenCalledTimes(2);
    expect(element(harness).querySelector('app-cover-upload img')?.getAttribute('src')).toBe('/covers/42.jpg');
  });
});
