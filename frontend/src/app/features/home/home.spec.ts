import { TestBed } from '@angular/core/testing';
import { Subject } from 'rxjs';
import { HealthService, HealthStatus } from '../../core/health.service';
import { Home } from './home';

describe('Home', () => {
  let health: Subject<HealthStatus>;

  async function render() {
    const fixture = TestBed.createComponent(Home);
    await fixture.whenStable();
    return fixture;
  }

  beforeEach(async () => {
    health = new Subject<HealthStatus>();
    await TestBed.configureTestingModule({
      imports: [Home],
      providers: [{ provide: HealthService, useValue: { check: () => health.asObservable() } }],
    }).compileComponents();
  });

  it('shows the product name', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('h1')?.textContent).toContain('Streaming');
  });

  it('says it is checking while the answer has not arrived', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('Verificando o serviço…');
  });

  it('says the service is available', async () => {
    const fixture = await render();
    health.next('available');
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('Serviço disponível');
  });

  it('says the service is unavailable with a friendly message', async () => {
    const fixture = await render();
    health.next('unavailable');
    await fixture.whenStable();
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('Serviço indisponível');
    expect(text).toContain('Não conseguimos falar com o servidor agora. Tente de novo em instantes.');
  });
});
