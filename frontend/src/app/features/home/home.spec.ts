import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Subject } from 'rxjs';
import { Role, UserResponse } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { HealthService, HealthStatus } from '../../core/health.service';
import { Home } from './home';

describe('Home', () => {
  let health: Subject<HealthStatus>;
  let me: Subject<UserResponse>;
  let logout: ReturnType<typeof vi.fn>;
  let role: Role;

  const ana = (role: Role = 'USER'): UserResponse => ({ id: 1, name: 'Ana', email: 'ana@exemplo.com', role });

  async function render() {
    const fixture = TestBed.createComponent(Home);
    await fixture.whenStable();
    return fixture;
  }

  beforeEach(async () => {
    health = new Subject<HealthStatus>();
    me = new Subject<UserResponse>();
    logout = vi.fn();
    role = 'USER';
    await TestBed.configureTestingModule({
      imports: [Home],
      providers: [
        provideRouter([]),
        { provide: HealthService, useValue: { check: () => health.asObservable() } },
        { provide: AuthService, useValue: {
          user: () => ana(role),
          isAdmin: () => role === 'ADMIN',
          loadMe: () => me.asObservable(),
          logout,
        } },
      ],
    }).compileComponents();
  });

  it('shows the product name', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('h1')?.textContent).toContain('Streaming');
  });

  it('greets the person with the stored name until the server answers', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('Olá, Ana');
  });

  it('greets the person with the name the server returns', async () => {
    const fixture = await render();
    me.next({ ...ana(), name: 'Ana Souza' });
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('Olá, Ana Souza');
  });

  it('hides the admin shortcut from a regular user', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('a[href="/admin"]')).toBeNull();
  });

  it('shows the admin shortcut to an admin', async () => {
    role = 'ADMIN';
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('a[href="/admin"]')?.textContent).toContain('Área administrativa');
  });

  it('logs out and goes to login replacing the history entry', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const fixture = await render();
    fixture.nativeElement.querySelector('button[data-action=logout]')!.click();
    expect(logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/entrar', { replaceUrl: true });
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
