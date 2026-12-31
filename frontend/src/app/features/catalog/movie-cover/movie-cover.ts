import { Component, input, signal } from '@angular/core';

@Component({
  selector: 'app-movie-cover',
  templateUrl: './movie-cover.html',
})
export class MovieCover {
  readonly title = input.required<string>();
  readonly coverUrl = input.required<string | null>();

  protected readonly failed = signal(false);
}
