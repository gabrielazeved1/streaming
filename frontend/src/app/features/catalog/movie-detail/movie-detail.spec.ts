import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Observable, of, throwError } from 'rxjs';
import { MovieDetail as MovieDetailModel } from '../catalog.models';
import { CatalogService } from '../catalog.service';
import { MovieDetail } from './movie-detail';

@Component({ template: '' })
class Blank {}

const metropolis: MovieDetailModel = {
  id: 8,
  title: 'Metropolis',
  synopsis: 'Numa cidade do futuro, operários movem as máquinas.',
  releaseYear: 1927,
  ageRating: '12',
  durationSeconds: 5400,
  genres: [{ id: 6, name: 'Drama' }, { id: 8, name: 'Ficção científica' }],
  coverUrl: null,
  hasVideo: true,
};

describe('MovieDetail', () => {
  let getMovie: ReturnType<typeof vi.fn<(id: number) => Observable<MovieDetailModel>>>;

  async function render(url = '/filmes/8') {
    const harness = await RouterTestingHarness.create(url);
    await harness.fixture.whenStable();
    return harness;
  }

  const text = (harness: RouterTestingHarness) => harness.routeNativeElement!.textContent ?? '';

  beforeEach(async () => {
    getMovie = vi.fn(() => of(metropolis));
    await TestBed.configureTestingModule({
      providers: [
        provideRouter(
          [
            { path: '', component: Blank },
            { path: 'filmes/:id', component: MovieDetail },
          ],
          withComponentInputBinding(),
        ),
        { provide: CatalogService, useValue: { getMovie } },
      ],
    }).compileComponents();
  });

  it('shows the movie data', async () => {
    const harness = await render();
    expect(getMovie).toHaveBeenCalledWith(8);
    const content = text(harness);
    expect(harness.routeNativeElement!.querySelector('h1')?.textContent).toContain('Metropolis');
    expect(content).toContain('1927');
    expect(content).toContain('12');
    expect(content).toContain('Drama');
    expect(content).toContain('Ficção científica');
    expect(content).toContain('1 h 30 min');
    expect(content).toContain('Numa cidade do futuro, operários movem as máquinas.');
    expect(harness.routeNativeElement!.querySelector('app-movie-cover')).not.toBeNull();
  });

  it('leaves out the duration while it is unknown', async () => {
    getMovie.mockReturnValue(of({ ...metropolis, durationSeconds: null }));
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('[data-duration]')).toBeNull();
  });

  it('offers the watch button when the movie has video', async () => {
    const harness = await render();
    const watch = harness.routeNativeElement!.querySelector<HTMLAnchorElement>('a[data-action=watch]');
    expect(watch?.textContent?.trim()).toBe('Assistir');
    expect(watch?.getAttribute('href')).toBe('/filmes/8/assistir');
    expect(harness.routeNativeElement!.querySelector('[data-video-unavailable]')).toBeNull();
  });

  it('says the video is not available yet instead of the button when the movie has no video', async () => {
    getMovie.mockReturnValue(of({ ...metropolis, hasVideo: false }));
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('[data-video-unavailable]')?.textContent?.trim()).toBe(
      'Vídeo ainda não disponível.',
    );
    expect(harness.routeNativeElement!.querySelector('a[data-action=watch]')).toBeNull();
  });

  it('goes back to the catalog address it came from', async () => {
    await TestBed.inject(Router).navigateByUrl('/filmes/8', { state: { catalogUrl: '/?busca=metro&pagina=2' } });
    const harness = await RouterTestingHarness.create();
    await harness.fixture.whenStable();
    harness.routeNativeElement!.querySelector<HTMLAnchorElement>('a[data-action=back]')!.click();
    await harness.fixture.whenStable();
    expect(TestBed.inject(Router).url).toBe('/?busca=metro&pagina=2');
  });

  it('goes back to the start when it was opened directly', async () => {
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('a[data-action=back]')?.getAttribute('href')).toBe('/');
  });

  it.each([404, 400])('says the movie was not found when the server answers %s', async (status) => {
    getMovie.mockReturnValue(throwError(() => new HttpErrorResponse({ status })));
    const harness = await render();
    expect(text(harness)).toContain('Filme não encontrado.');
    expect(text(harness)).toContain('Voltar ao catálogo');
  });

  it('says the movie was not found without asking the server when the id is not a number', async () => {
    const harness = await render('/filmes/abc');
    expect(getMovie).not.toHaveBeenCalled();
    expect(text(harness)).toContain('Filme não encontrado.');
  });

  it.each([0, 500])('shows a friendly error and retries when the server answers %s', async (status) => {
    getMovie.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status })));
    const harness = await render();
    expect(text(harness)).toContain('Não conseguimos carregar este filme agora. Tente de novo em instantes.');

    const retry = Array.from(harness.routeNativeElement!.querySelectorAll('button')).find(
      (b) => b.textContent?.trim() === 'Tentar de novo',
    )!;
    retry.click();
    await harness.fixture.whenStable();

    expect(getMovie).toHaveBeenCalledTimes(2);
    expect(text(harness)).toContain('Metropolis');
  });
});
