import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, provideRouter } from '@angular/router';
import { Subject } from 'rxjs';
import { AuthResponse } from '../../../core/auth/auth.models';
import { AuthService } from '../../../core/auth/auth.service';
import { Login } from './login';

describe('Login', () => {
  let response: Subject<AuthResponse>;
  let login: ReturnType<typeof vi.fn>;
  let navigate: ReturnType<typeof vi.spyOn>;

  async function render(inputs: { expirou?: string; voltar?: string } = {}) {
    const fixture = TestBed.createComponent(Login);
    for (const [name, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(name, value);
    }
    await fixture.whenStable();
    return fixture;
  }

  function type(element: HTMLElement, selector: string, value: string) {
    const input = element.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  async function submit(fixture: Awaited<ReturnType<typeof render>>) {
    const element: HTMLElement = fixture.nativeElement;
    type(element, '#email', 'ana@exemplo.com');
    type(element, '#password', 'segredo123');
    element.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    await fixture.whenStable();
  }

  beforeEach(async () => {
    response = new Subject<AuthResponse>();
    login = vi.fn(() => response.asObservable());
    await TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideRouter([]), { provide: AuthService, useValue: { login } }],
    }).compileComponents();
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  });

  it('logs in and goes back to where the person was', async () => {
    const fixture = await render({ voltar: '/admin' });
    await submit(fixture);
    expect(login).toHaveBeenCalledWith({ email: 'ana@exemplo.com', password: 'segredo123' });
    response.next({} as AuthResponse);
    expect(navigate).toHaveBeenCalledWith('/admin');
  });

  it('ignores an external return address', async () => {
    const fixture = await render({ voltar: '//evil.com' });
    await submit(fixture);
    response.next({} as AuthResponse);
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('shows the generic message on 401 and clears only the password', async () => {
    const fixture = await render();
    await submit(fixture);
    response.error(new HttpErrorResponse({ status: 401 }));
    await fixture.whenStable();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.textContent).toContain('E-mail ou senha inválidos');
    expect(element.querySelector<HTMLInputElement>('#email')!.value).toBe('ana@exemplo.com');
    expect(element.querySelector<HTMLInputElement>('#password')!.value).toBe('');
  });

  it.each([0, 503])('says the server is unavailable on status %s', async (status) => {
    const fixture = await render();
    await submit(fixture);
    response.error(new HttpErrorResponse({ status }));
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain(
      'Não conseguimos falar com o servidor agora. Tente de novo em instantes.',
    );
  });

  it('explains that the session expired', async () => {
    const fixture = await render({ expirou: '1' });
    expect(fixture.nativeElement.textContent).toContain('Sua sessão expirou. Entre de novo.');
  });

  it('links to the sign up page', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('a[href="/cadastro"]')?.textContent).toContain('Criar conta');
  });
});
