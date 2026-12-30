import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';
import { HealthService } from './health.service';

describe('HealthService', () => {
  let service: HealthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(HealthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('reports available when the backend answers UP', async () => {
    const result = firstValueFrom(service.check());
    http.expectOne(environment.healthUrl).flush({ status: 'UP' });
    expect(await result).toBe('available');
  });

  it('reports unavailable when the backend answers DOWN with 503', async () => {
    const result = firstValueFrom(service.check());
    http
      .expectOne(environment.healthUrl)
      .flush({ status: 'DOWN' }, { status: 503, statusText: 'Service Unavailable' });
    expect(await result).toBe('unavailable');
  });

  it('reports unavailable when the edge cannot reach the backend', async () => {
    const result = firstValueFrom(service.check());
    http.expectOne(environment.healthUrl).flush('Bad Gateway', { status: 502, statusText: 'Bad Gateway' });
    expect(await result).toBe('unavailable');
  });

  it('reports unavailable on a network error', async () => {
    const result = firstValueFrom(service.check());
    http.expectOne(environment.healthUrl).error(new ProgressEvent('error'));
    expect(await result).toBe('unavailable');
  });
});
