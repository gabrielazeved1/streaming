import { Component, inject } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { EMPTY, Subject, catchError, combineLatest, debounceTime, map, of, startWith, switchMap } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { CatalogQuery, fromQueryParams, toQueryParams } from '../catalog/catalog-query';
import { Genre, MovieSummary, Page } from '../catalog/catalog.models';
import { CatalogService } from '../catalog/catalog.service';
import { MovieCover } from '../catalog/movie-cover/movie-cover';
import { ContinueWatching } from './continue-watching/continue-watching';

type CatalogState =
  | { status: 'loading' }
  | { status: 'loaded'; page: Page<MovieSummary> }
  | { status: 'error' };

const LOADING_PLACEHOLDERS = Array.from({ length: 12 }, (_, i) => i);
const SEARCH_DEBOUNCE_MS = 300;

@Component({
  selector: 'app-home',
  imports: [RouterLink, MovieCover, ContinueWatching],
  templateUrl: './home.html',
})
export class Home {
  private readonly auth = inject(AuthService);
  private readonly catalog = inject(CatalogService);
  private readonly route = inject(ActivatedRoute);
  protected readonly router = inject(Router);

  private readonly retry = new Subject<void>();
  private readonly typed = new Subject<string>();

  protected readonly isAdmin = this.auth.isAdmin();
  protected readonly placeholders = LOADING_PLACEHOLDERS;

  // o /me confirma que a conta ainda existe; num 401 o interceptor leva ao login
  protected readonly name = toSignal(
    this.auth.loadMe().pipe(
      map((user) => user.name),
      catchError(() => EMPTY),
    ),
    { initialValue: this.auth.user()?.name ?? '' },
  );

  // o endereço é a fonte da verdade: recarregar, voltar do detalhe e compartilhar o link repetem a mesma busca
  protected readonly query = toSignal(this.route.queryParamMap.pipe(map(fromQueryParams)), {
    initialValue: fromQueryParams(this.route.snapshot.queryParamMap),
  });

  protected readonly state = toSignal(
    combineLatest([this.route.queryParamMap.pipe(map(fromQueryParams)), this.retry.pipe(startWith(undefined))]).pipe(
      // o switchMap descarta a resposta de uma busca antiga que chegue depois da nova
      switchMap(([query]) =>
        this.catalog.listMovies(query).pipe(
          map((page): CatalogState => ({ status: 'loaded', page })),
          catchError(() => of<CatalogState>({ status: 'error' })),
          startWith<CatalogState>({ status: 'loading' }),
        ),
      ),
    ),
    { initialValue: { status: 'loading' } as CatalogState },
  );

  // sem a lista de gêneros a grade continua funcionando, só com "Todos os gêneros"
  protected readonly genres = toSignal(this.catalog.listGenres().pipe(catchError(() => of<Genre[]>([]))), {
    initialValue: [] as Genre[],
  });

  protected readonly hasFilters = () => this.query().search !== '' || this.query().genreId !== null;

  constructor() {
    // digitar não enche o histórico: cada parada substitui a entrada anterior
    this.typed
      .pipe(debounceTime(SEARCH_DEBOUNCE_MS), takeUntilDestroyed())
      .subscribe((search) => this.navigate({ ...this.query(), search, page: 0 }, true));
  }

  protected onSearchInput(value: string): void {
    this.typed.next(value);
  }

  protected onGenreChange(value: string): void {
    this.navigate({ ...this.query(), genreId: value ? Number(value) : null, page: 0 });
  }

  protected clearFilters(): void {
    this.router.navigate(['/']);
  }

  protected tryAgain(): void {
    this.retry.next();
  }

  protected goToPage(page: number): void {
    this.navigate({ ...this.query(), page });
  }

  protected logout(): void {
    this.auth.logout();
    this.router.navigateByUrl('/entrar', { replaceUrl: true });
  }

  private navigate(query: CatalogQuery, replaceUrl = false): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: toQueryParams(query), replaceUrl });
  }
}
