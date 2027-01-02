import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { ContinueWatchingItem } from './catalog.models';
import { ProgressService } from './progress.service';

describe('ProgressService', () => {
  let service: ProgressService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ProgressService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('saves the position of a movie', async () => {
    const result = firstValueFrom(service.save(8, 212));
    const request = http.expectOne('/api/v1/progress/8');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ positionSeconds: 212 });
    expect(request.request.keepalive).toBe(false);
    request.flush(null, { status: 204, statusText: 'No Content' });
    await result;
  });

  it('saves the position on exit with keepalive, so the browser finishes it while the tab closes', async () => {
    const result = firstValueFrom(service.saveOnExit(8, 212));
    const request = http.expectOne('/api/v1/progress/8');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ positionSeconds: 212 });
    expect(request.request.keepalive).toBe(true);
    request.flush(null, { status: 204, statusText: 'No Content' });
    await result;
  });

  it('lists the movies to continue watching', async () => {
    const items: ContinueWatchingItem[] = [
      { movieId: 8, title: 'Big Buck Bunny', coverUrl: null, durationSeconds: 635, positionSeconds: 212 },
    ];
    const result = firstValueFrom(service.continueWatching());
    const request = http.expectOne('/api/v1/progress/continue-watching');
    expect(request.request.method).toBe('GET');
    request.flush(items);
    expect(await result).toEqual(items);
  });
});
