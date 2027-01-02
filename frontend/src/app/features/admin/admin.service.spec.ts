import { TestBed } from '@angular/core/testing';
import { HttpEventType, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom, toArray } from 'rxjs';
import { AdminMovie, MovieRequest, UploadState } from './admin.models';
import { AdminService } from './admin.service';
import { Page } from '../catalog/catalog.models';

const movie: AdminMovie = {
  id: 7, title: 'Metropolis', synopsis: 'Cidade do futuro.', releaseYear: 1927, ageRating: '12', genres: [],
  coverUrl: null, status: 'DRAFT', durationSeconds: null, failureMessage: null, hasVideo: false,
  createdAt: '2027-01-02T10:00:00Z', updatedAt: '2027-01-02T10:00:00Z',
};
const emptyPage: Page<AdminMovie> = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 };
const request: MovieRequest = {
  title: 'Metropolis', synopsis: 'Cidade do futuro.', releaseYear: 1927, ageRating: '12', genreIds: [1],
};

describe('AdminService', () => {
  let service: AdminService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(AdminService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists movies sending only the page when there is no status', async () => {
    const result = firstValueFrom(service.list(null, 0));
    const call = http.expectOne((r) => r.url === '/api/v1/admin/movies');
    expect(call.request.params.keys()).toEqual(['page']);
    expect(call.request.params.get('page')).toBe('0');
    call.flush(emptyPage);
    expect(await result).toEqual(emptyPage);
  });

  it('sends the status filter', async () => {
    const result = firstValueFrom(service.list('FAILED', 2));
    const call = http.expectOne((r) => r.url === '/api/v1/admin/movies');
    expect(call.request.params.get('status')).toBe('FAILED');
    expect(call.request.params.get('page')).toBe('2');
    call.flush(emptyPage);
    await result;
  });

  it('gets a movie by id', async () => {
    const result = firstValueFrom(service.get(7));
    const call = http.expectOne('/api/v1/admin/movies/7');
    expect(call.request.method).toBe('GET');
    call.flush(movie);
    expect(await result).toEqual(movie);
  });

  it('creates a movie', async () => {
    const result = firstValueFrom(service.create(request));
    const call = http.expectOne('/api/v1/admin/movies');
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toEqual(request);
    call.flush(movie, { status: 201, statusText: 'Created' });
    expect(await result).toEqual(movie);
  });

  it('updates a movie', async () => {
    const result = firstValueFrom(service.update(7, request));
    const call = http.expectOne('/api/v1/admin/movies/7');
    expect(call.request.method).toBe('PUT');
    expect(call.request.body).toEqual(request);
    call.flush(movie);
    expect(await result).toEqual(movie);
  });

  it('removes a movie', async () => {
    const result = firstValueFrom(service.remove(7));
    const call = http.expectOne('/api/v1/admin/movies/7');
    expect(call.request.method).toBe('DELETE');
    call.flush(null, { status: 204, statusText: 'No Content' });
    await result;
  });

  it('uploads the cover as raw bytes', async () => {
    const file = new File(['capa'], 'capa.png', { type: 'image/png' });
    const result = firstValueFrom(service.uploadCover(7, file));
    const call = http.expectOne('/api/v1/admin/movies/7/cover');
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toBe(file);
    expect(call.request.headers.get('Content-Type')).toBe('application/octet-stream');
    call.flush(null, { status: 204, statusText: 'No Content' });
    await result;
  });

  it('uploads the video reporting progress and the final status', async () => {
    const file = new File(['video'], 'filme.mp4', { type: 'video/mp4' });
    const states = firstValueFrom(service.uploadVideo(7, file).pipe(toArray()));
    const call = http.expectOne('/api/v1/admin/movies/7/video');
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toBe(file);
    expect(call.request.headers.get('Content-Type')).toBe('application/octet-stream');
    expect(call.request.reportProgress).toBe(true);

    call.event({ type: HttpEventType.Sent });
    call.event({ type: HttpEventType.UploadProgress, loaded: 1, total: 3 });
    call.event({ type: HttpEventType.UploadProgress, loaded: 3, total: 3 });
    call.flush({ movieId: 7, status: 'PROCESSING' }, { status: 202, statusText: 'Accepted' });

    expect(await states).toEqual<UploadState[]>([
      { kind: 'progress', percent: 33 },
      { kind: 'progress', percent: 100 },
      { kind: 'done', status: 'PROCESSING' },
    ]);
  });
});
