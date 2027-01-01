import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { NEVER, Observable, of, throwError } from 'rxjs';
import { ContinueWatchingItem } from '../../catalog/catalog.models';
import { ProgressService } from '../../catalog/progress.service';
import { ContinueWatching } from './continue-watching';

const item = (movieId: number, title: string, positionSeconds: number, durationSeconds = 635): ContinueWatchingItem => ({
  movieId, title, coverUrl: null, durationSeconds, positionSeconds,
});

describe('ContinueWatching', () => {
  let continueWatching: ReturnType<typeof vi.fn<() => Observable<ContinueWatchingItem[]>>>;

  async function render() {
    const fixture = TestBed.createComponent(ContinueWatching);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  const links = (element: HTMLElement) => Array.from(element.querySelectorAll<HTMLAnchorElement>('a[data-continue-item]'));

  beforeEach(async () => {
    continueWatching = vi.fn(() => of([item(8, 'Big Buck Bunny', 212), item(3, 'Hero', 60, 240)]));
    await TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: ProgressService, useValue: { continueWatching } }],
    }).compileComponents();
  });

  it('shows the movies to continue in the order the server sends them', async () => {
    const element = await render();

    expect(element.querySelector('section h2')?.textContent).toContain('Continuar assistindo');
    expect(links(element).map((link) => link.querySelector('[data-title]')?.textContent?.trim())).toEqual([
      'Big Buck Bunny',
      'Hero',
    ]);
  });

  it('takes each movie straight to the player with a name that includes the title and how much was watched', async () => {
    const element = await render();
    const [bunny] = links(element);

    expect(bunny.getAttribute('href')).toBe('/filmes/8/assistir');
    expect(bunny.getAttribute('aria-label')).toBe('Continuar Big Buck Bunny, 33% assistido');
    expect(bunny.querySelector('app-movie-cover')).not.toBeNull();
  });

  it('draws a decorative bar with the watched fraction', async () => {
    const element = await render();
    const bar = links(element)[1].querySelector<HTMLElement>('[data-progress-bar]')!;

    expect(bar.style.width).toBe('25%');
    expect(bar.closest('[aria-hidden=true]')).not.toBeNull();
  });

  it.each([
    ['empty', () => of([])],
    ['failing', () => throwError(() => new HttpErrorResponse({ status: 503 }))],
    ['loading', () => NEVER],
  ])('shows nothing while the list is %s', async (_name, answer) => {
    continueWatching.mockImplementation(answer as () => Observable<ContinueWatchingItem[]>);
    const element = await render();

    expect(element.querySelector('section')).toBeNull();
  });
});
