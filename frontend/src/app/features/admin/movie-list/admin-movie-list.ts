import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { Subject, catchError, defer, combineLatest, map, of, repeat, startWith, switchMap, takeWhile } from 'rxjs';
import { SERVER_UNAVAILABLE } from '../../../core/form-errors';
import { Page } from '../../catalog/catalog.models';
import { MovieCover } from '../../catalog/movie-cover/movie-cover';
import { AdminMovie, MovieStatus } from '../admin.models';
import { AdminService } from '../admin.service';
import { POLL_INTERVAL_MS, STATUS_BADGE, STATUS_LABEL } from '../movie-status';

type ListState =
  | { status: 'loading' }
  | { status: 'loaded'; page: Page<AdminMovie> }
  | { status: 'error' };

interface ListQuery {
  status: MovieStatus | null;
  page: number;
}

const STATUSES: MovieStatus[] = ['DRAFT', 'PROCESSING', 'READY', 'FAILED'];

function queryFrom(params: ParamMap): ListQuery {
  const status = params.get('status') as MovieStatus | null;
  const page = Number(params.get('page'));
  return {
    status: status && STATUSES.includes(status) ? status : null,
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

@Component({
  selector: 'app-admin-movie-list',
  imports: [RouterLink, MovieCover],
  templateUrl: './admin-movie-list.html',
})
export class AdminMovieList {
  private readonly admin = inject(AdminService);
  private readonly route = inject(ActivatedRoute);
  protected readonly router = inject(Router);
  private readonly reload = new Subject<void>();

  protected readonly statuses = STATUSES;
  // o filtro e a página ficam no endereço, para voltar de um filme sem perder o lugar
  protected readonly query = toSignal(this.route.queryParamMap.pipe(map(queryFrom)), {
    initialValue: queryFrom(this.route.snapshot.queryParamMap),
  });

  protected readonly label = STATUS_LABEL;
  protected readonly badge = STATUS_BADGE;
  protected readonly serverUnavailable = SERVER_UNAVAILABLE;
  protected readonly removeError = signal<string | null>(null);

  protected readonly state = toSignal(
    combineLatest([this.route.queryParamMap.pipe(map(queryFrom)), this.reload.pipe(startWith(undefined))]).pipe(
      switchMap(([query]) =>
        // o defer faz cada repetição pedir a página de novo
        defer(() => this.admin.list(query.status, query.page)).pipe(
          // com algum filme em conversão, a mesma página é consultada de novo a cada 5 s (fr-029)
          repeat({ delay: POLL_INTERVAL_MS }),
          takeWhile((result) => result.content.some((movie) => movie.status === 'PROCESSING'), true),
          map((result): ListState => ({ status: 'loaded', page: result })),
          catchError(() => of<ListState>({ status: 'error' })),
          startWith<ListState>({ status: 'loading' }),
        ),
      ),
    ),
    { initialValue: { status: 'loading' } as ListState },
  );

  protected tryAgain(): void {
    this.reload.next();
  }

  protected goToPage(page: number): void {
    this.navigate({ ...this.query(), page });
  }

  protected filterBy(status: MovieStatus | null): void {
    this.navigate({ status, page: 0 });
  }

  private navigate(query: ListQuery): void {
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { status: query.status, page: query.page || null },
    });
  }

  protected remove(movie: AdminMovie): void {
    const confirmed = window.confirm(
      `Remover «${movie.title}»? A capa, o vídeo e o progresso de todos serão apagados.`,
    );
    if (!confirmed) {
      return;
    }
    this.removeError.set(null);
    this.admin.remove(movie.id).subscribe({
      next: () => this.reload.next(),
      error: (error: HttpErrorResponse) => {
        if (error.status === 409) {
          this.removeError.set('Este filme entrou em conversão e não pode ser removido agora.');
        } else if (error.status === 404) {
          this.reload.next();
        } else {
          this.removeError.set('Não foi possível remover o filme. Tente de novo.');
        }
      },
    });
  }
}
