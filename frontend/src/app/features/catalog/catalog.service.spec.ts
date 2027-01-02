import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { Genre, MovieDetail, MovieSummary, Page, Playback } from './catalog.models';
import { CatalogService } from './catalog.service';

const emptyPage: Page<MovieSummary> = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 };

describe('CatalogService', () => {
  let service: CatalogService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(CatalogService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists movies sending only the page when there are no filters', async () => {
    const result = firstValueFrom(service.listMovies({ search: '', genreId: null, page: 0 }));
    const request = http.expectOne((r) => r.url === '/api/v1/movies');
    expect(request.request.params.keys()).toEqual(['page']);
    expect(request.request.params.get('page')).toBe('0');
    request.flush(emptyPage);
    expect(await result).toEqual(emptyPage);
  });

  it('sends the search and the genre when present', async () => {
    const result = firstValueFrom(service.listMovies({ search: 'nosferatu', genreId: 3, page: 2 }));
    const request = http.expectOne((r) => r.url === '/api/v1/movies');
    expect(request.request.params.get('search')).toBe('nosferatu');
    expect(request.request.params.get('genreId')).toBe('3');
    expect(request.request.params.get('page')).toBe('2');
    request.flush(emptyPage);
    await result;
  });

  it('gets a movie by id', async () => {
    const movie: MovieDetail = {
      id: 7, title: 'Metropolis', synopsis: 'Cidade do futuro.', releaseYear: 1927, ageRating: '12',
      durationSeconds: null, genres: [], coverUrl: null, hasVideo: false,
    };
    const result = firstValueFrom(service.getMovie(7));
    http.expectOne('/api/v1/movies/7').flush(movie);
    expect(await result).toEqual(movie);
  });

  it('gets the playback data of a movie', async () => {
    const playback: Playback = { title: 'Big Buck Bunny', hlsUrl: '/videos/movies/10/master.m3u8', durationSeconds: 635, resumePositionSeconds: 0 };
    const result = firstValueFrom(service.getPlayback(10));
    http.expectOne('/api/v1/movies/10/playback').flush(playback);
    expect(await result).toEqual(playback);
  });

  it('lists all genres in a single page', async () => {
    const genres: Genre[] = [{ id: 1, name: 'Ação' }, { id: 2, name: 'Animação' }];
    const result = firstValueFrom(service.listGenres());
    const request = http.expectOne((r) => r.url === '/api/v1/genres');
    expect(request.request.params.get('size')).toBe('100');
    request.flush({ content: genres, page: 0, size: 100, totalElements: 2, totalPages: 1 });
    expect(await result).toEqual(genres);
  });
});
