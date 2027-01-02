import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, of } from 'rxjs';
import { ContinueWatchingItem } from '../../catalog/catalog.models';
import { MovieCover } from '../../catalog/movie-cover/movie-cover';
import { ProgressService } from '../../catalog/progress.service';

@Component({
  selector: 'app-continue-watching',
  imports: [RouterLink, MovieCover],
  templateUrl: './continue-watching.html',
})
export class ContinueWatching {
  // sem a faixa a home continua inteira, então um erro vira lista vazia
  protected readonly items = toSignal(
    inject(ProgressService)
      .continueWatching()
      .pipe(catchError(() => of<ContinueWatchingItem[]>([]))),
    { initialValue: [] as ContinueWatchingItem[] },
  );

  protected percent(item: ContinueWatchingItem): number {
    return Math.round((item.positionSeconds / item.durationSeconds) * 100);
  }
}
