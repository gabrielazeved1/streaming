import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CatalogQuery } from './catalog-query';
import { Genre, MovieDetail, MovieSummary, Page, Playback } from './catalog.models';

@Injectable({ providedIn: 'root' })
export class CatalogService {
  private readonly http = inject(HttpClient);

  listMovies(query: CatalogQuery): Observable<Page<MovieSummary>> {
    let params = new HttpParams().set('page', query.page);
    if (query.search) {
      params = params.set('search', query.search);
    }
    if (query.genreId !== null) {
      params = params.set('genreId', query.genreId);
    }
    return this.http.get<Page<MovieSummary>>(`${environment.apiBaseUrl}/movies`, { params });
  }

  getMovie(id: number): Observable<MovieDetail> {
    return this.http.get<MovieDetail>(`${environment.apiBaseUrl}/movies/${id}`);
  }

  getPlayback(id: number): Observable<Playback> {
    return this.http.get<Playback>(`${environment.apiBaseUrl}/movies/${id}/playback`);
  }

  // são poucos gêneros fixos, então uma página de 100 traz todos
  listGenres(): Observable<Genre[]> {
    return this.http
      .get<Page<Genre>>(`${environment.apiBaseUrl}/genres`, { params: { size: 100 } })
      .pipe(map((page) => page.content));
  }
}
