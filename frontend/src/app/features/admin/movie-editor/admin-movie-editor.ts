import { Location } from '@angular/common';
import { Component, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable, Subject, catchError, combineLatest, defer, map, of, repeat, startWith, switchMap, takeWhile } from 'rxjs';
import {
  SERVER_UNAVAILABLE,
  applyServerFieldErrors,
  isServerUnavailable,
  serverMessage,
} from '../../../core/form-errors';
import { AgeRating, Genre } from '../../catalog/catalog.models';
import { CatalogService } from '../../catalog/catalog.service';
import { AdminMovie, MovieRequest } from '../admin.models';
import { AdminService } from '../admin.service';
import { POLL_INTERVAL_MS, STATUS_BADGE, STATUS_LABEL } from '../movie-status';
import { CoverUpload } from './cover-upload/cover-upload';
import { VideoUpload } from './video-upload/video-upload';

type EditorState =
  | { status: 'new' }
  | { status: 'loading' }
  | { status: 'loaded'; movie: AdminMovie }
  | { status: 'not-found' }
  | { status: 'error' };

type Field = 'title' | 'synopsis' | 'releaseYear' | 'ageRating' | 'genreIds';

const FIRST_FILM_YEAR = 1888;
export const AGE_RATINGS: AgeRating[] = ['L', '10', '12', '14', '16', '18'];

function listUrlFrom(value: string | undefined): string {
  return value === '/admin' || value?.startsWith('/admin?') ? value : '/admin';
}

function notOnlySpaces(control: AbstractControl<string>): ValidationErrors | null {
  return control.value.trim() === '' ? { required: true } : null;
}

function atLeastOne(control: AbstractControl<number[]>): ValidationErrors | null {
  return control.value.length === 0 ? { required: true } : null;
}

@Component({
  selector: 'app-admin-movie-editor',
  imports: [ReactiveFormsModule, RouterLink, CoverUpload, VideoUpload],
  templateUrl: './admin-movie-editor.html',
})
export class AdminMovieEditor {
  private readonly admin = inject(AdminService);
  private readonly router = inject(Router);

  // vem da rota /admin/filmes/:id; em /novo fica indefinido
  readonly id = input<string>();

  // a listagem manda o próprio endereço, com filtro e página; aberto direto volta à listagem
  protected readonly backUrl = this.router.parseUrl(
    listUrlFrom((inject(Location).getState() as { listUrl?: string } | null)?.listUrl),
  );

  protected readonly label = STATUS_LABEL;
  protected readonly badge = STATUS_BADGE;
  protected readonly ageRatings = AGE_RATINGS;
  protected readonly serverUnavailable = SERVER_UNAVAILABLE;
  // o servidor confere de novo com o relógio dele
  protected readonly lastYear = new Date().getFullYear() + 1;

  protected readonly form = inject(NonNullableFormBuilder).group({
    title: ['', [Validators.required, notOnlySpaces, Validators.maxLength(200)]],
    synopsis: ['', [Validators.maxLength(2000)]],
    releaseYear: [null as number | null, [Validators.required, Validators.min(FIRST_FILM_YEAR), Validators.max(this.lastYear)]],
    ageRating: ['' as AgeRating | '', [Validators.required]],
    genreIds: [[] as number[], [atLeastOne]],
  });

  protected readonly genres = toSignal(
    inject(CatalogService).listGenres().pipe(catchError(() => of<Genre[]>([]))),
    { initialValue: [] as Genre[] },
  );

  private readonly reload = new Subject<void>();
  protected readonly state = signal<EditorState>({ status: 'loading' });
  // o formulário só é preenchido quando o filme chega, para a atualização do status não apagar o que o admin digita
  private filledFor: number | null = null;

  protected readonly sending = signal(false);
  protected readonly formError = signal<string | null>(null);
  protected readonly savedNotice = signal(false);
  protected readonly synopsisLength = toSignal(
    this.form.controls.synopsis.valueChanges.pipe(map((value) => value.length)),
    { initialValue: 0 },
  );

  constructor() {
    combineLatest([toObservable(this.id), this.reload.pipe(startWith(undefined))])
      .pipe(
        switchMap(([id]) => (id === undefined ? of<EditorState>({ status: 'new' }) : this.watch(Number(id)))),
        takeUntilDestroyed(),
      )
      .subscribe((state) => this.show(state));
  }

  protected reloadMovie(): void {
    this.reload.next();
  }

  // em PROCESSING pergunta de novo a cada 5 s e para quando a conversão termina (fr-029)
  private watch(id: number): Observable<EditorState> {
    // o defer faz cada repetição pedir o filme de novo
    return defer(() => this.admin.get(id)).pipe(
      repeat({ delay: POLL_INTERVAL_MS }),
      takeWhile((movie) => movie.status === 'PROCESSING', true),
      map((movie): EditorState => ({ status: 'loaded', movie })),
      catchError((error: HttpErrorResponse) =>
        of<EditorState>(error.status === 404 ? { status: 'not-found' } : { status: 'error' }),
      ),
    );
  }

  private show(state: EditorState): void {
    this.state.set(state);
    if (state.status === 'loaded' && this.filledFor !== state.movie.id) {
      this.filledFor = state.movie.id;
      this.fill(state.movie);
    }
  }

  protected isChecked(genreId: number): boolean {
    return this.form.controls.genreIds.value.includes(genreId);
  }

  protected toggleGenre(genreId: number, checked: boolean): void {
    const control = this.form.controls.genreIds;
    const current = control.value.filter((id) => id !== genreId);
    control.setValue(checked ? [...current, genreId] : current);
    control.markAsTouched();
  }

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.sending.set(true);
    this.formError.set(null);
    this.savedNotice.set(false);
    const current = this.state();
    const request = this.request();
    if (current.status === 'loaded') {
      this.admin.update(current.movie.id, request).subscribe({
        next: (movie) => {
          this.sending.set(false);
          this.state.set({ status: 'loaded', movie });
          this.fill(movie);
          this.savedNotice.set(true);
        },
        error: (error: HttpErrorResponse) => this.showError(error),
      });
    } else {
      this.admin.create(request).subscribe({
        next: (movie) => this.router.navigate(['/admin/filmes', movie.id], { replaceUrl: true }),
        error: (error: HttpErrorResponse) => this.showError(error),
      });
    }
  }

  protected fieldError(field: Field): string | null {
    const control = this.form.controls[field];
    const fromServer = serverMessage(control.errors);
    if (fromServer) {
      return fromServer;
    }
    if (!control.touched || !control.errors) {
      return null;
    }
    return this.localMessage(field, control.errors);
  }

  private localMessage(field: Field, errors: ValidationErrors): string {
    switch (field) {
      case 'title':
        return errors['required'] ? 'Informe o título.' : 'O título pode ter no máximo 200 caracteres.';
      case 'synopsis':
        return 'A sinopse pode ter no máximo 2000 caracteres.';
      case 'releaseYear':
        return errors['required'] ? 'Informe o ano.' : `O ano precisa estar entre ${FIRST_FILM_YEAR} e ${this.lastYear}.`;
      case 'ageRating':
        return 'Escolha uma classificação indicativa válida.';
      case 'genreIds':
        return 'Escolha ao menos um gênero.';
    }
  }

  private request(): MovieRequest {
    const value = this.form.getRawValue();
    return {
      title: value.title.trim(),
      synopsis: value.synopsis,
      releaseYear: Number(value.releaseYear),
      ageRating: value.ageRating as AgeRating,
      genreIds: value.genreIds,
    };
  }

  private fill(movie: AdminMovie): void {
    this.form.reset({
      title: movie.title,
      synopsis: movie.synopsis,
      releaseYear: movie.releaseYear,
      ageRating: movie.ageRating,
      genreIds: movie.genres.map((genre) => genre.id),
    });
  }

  private showError(error: HttpErrorResponse): void {
    this.sending.set(false);
    if (error.status === 400 && applyServerFieldErrors(this.form, error)) {
      return;
    }
    if (error.status === 404) {
      this.formError.set('Filme não encontrado.');
    } else if (isServerUnavailable(error)) {
      this.formError.set(SERVER_UNAVAILABLE);
    } else {
      this.formError.set('Não foi possível salvar o filme. Tente de novo.');
    }
  }
}
