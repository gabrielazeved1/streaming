import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { Subject, catchError, combineLatest, map, of, startWith, switchMap } from 'rxjs';
import { safeRedirect } from '../../../core/auth/safe-redirect';
import { MovieDetail as MovieDetailModel } from '../catalog.models';
import { CatalogService } from '../catalog.service';
import { formatDuration } from '../format-duration';
import { MovieCover } from '../movie-cover/movie-cover';

type DetailState =
  | { status: 'loading' }
  | { status: 'loaded'; movie: MovieDetailModel }
  | { status: 'not-found' }
  | { status: 'error' };

@Component({
  selector: 'app-movie-detail',
  imports: [RouterLink, MovieCover],
  templateUrl: './movie-detail.html',
})
export class MovieDetail {
  private readonly catalog = inject(CatalogService);
  private readonly retry = new Subject<void>();

  readonly id = input.required<string>();

  // o catálogo manda o próprio endereço no estado da navegação, e aberto direto volta ao início
  protected readonly backUrl = inject(Router).parseUrl(
    safeRedirect((inject(Location).getState() as { catalogUrl?: string } | null)?.catalogUrl),
  );

  protected readonly state = toSignal(
    combineLatest([toObservable(this.id), this.retry.pipe(startWith(undefined))]).pipe(
      switchMap(([id]) => {
        if (!/^\d+$/.test(id)) {
          return of<DetailState>({ status: 'not-found' });
        }
        return this.catalog.getMovie(Number(id)).pipe(
          map((movie): DetailState => ({ status: 'loaded', movie })),
          catchError((error: HttpErrorResponse) =>
            of<DetailState>(error.status === 404 || error.status === 400 ? { status: 'not-found' } : { status: 'error' }),
          ),
          startWith<DetailState>({ status: 'loading' }),
        );
      }),
    ),
    { initialValue: { status: 'loading' } as DetailState },
  );

  protected readonly duration = computed(() => {
    const current = this.state();
    return current.status === 'loaded' ? formatDuration(current.movie.durationSeconds) : null;
  });

  protected tryAgain(): void {
    this.retry.next();
  }
}
