import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, provideRouter } from '@angular/router';
import { Subject } from 'rxjs';
import { AuthResponse } from '../../../core/auth/auth.models';
import { AuthService } from '../../../core/auth/auth.service';
import { Register } from './register';

const UNAVAILABLE = 'Não conseguimos falar com o servidor agora. Tente de novo em instantes.';

describe('Register', () => {
  let response: Subject<AuthResponse>;
  let register: ReturnType<typeof vi.fn>;
  let navigate: ReturnType<typeof vi.spyOn>;

  async function render() {
    const fixture = TestBed.createComponent(Register);
    await fixture.whenStable();
    return fixture;
  }

  function type(element: HTMLElement, selector: string, value: string) {
    const input = element.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  async function fillAndSubmit(fixture: Awaited<ReturnType<typeof render>>, password = 'segredo123') {
    const element: HTMLElement = fixture.nativeElement;
    type(element, '#name', 'Ana');
    type(element, '#email', 'ana@exemplo.com');
    type(element, '#password', password);
    element.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    await fixture.whenStable();
  }

  function fail(status: number, body: unknown = null) {
    response.error(new HttpErrorResponse({ status, error: body }));
  }

  beforeEach(async () => {
    response = new Subject<AuthResponse>();
    register = vi.fn(() => response.asObservable());
    await TestBed.configureTestingModule({
      imports: [Register],
      providers: [provideRouter([]), { provide: AuthService, useValue: { register } }],
    }).compileComponents();
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  });

  it('creates the account and goes to the home page', async () => {
    const fixture = await render();
    await fillAndSubmit(fixture);
    expect(register).toHaveBeenCalledWith({ name: 'Ana', email: 'ana@exemplo.com', password: 'segredo123' });
    response.next({} as AuthResponse);
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('does not call the server while the form is invalid and shows why', async () => {
    const fixture = await render();
    await fillAndSubmit(fixture, '123');
    expect(register).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('A senha precisa ter pelo menos 8 caracteres.');
  });

  it('shows the server field errors next to each field and keeps what was typed', async () => {
    const fixture = await render();
    await fillAndSubmit(fixture);
    fail(400, { title: 'Dados inválidos', errors: [{ field: 'name', message: 'O nome pode ter no máximo 100 caracteres.' }] });
    await fixture.whenStable();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('#name-error')?.textContent).toContain('O nome pode ter no máximo 100 caracteres.');
    expect(element.querySelector<HTMLInputElement>('#name')!.value).toBe('Ana');
    expect(element.querySelector<HTMLInputElement>('#password')!.value).toBe('segredo123');
  });

  it('says the email is taken on 409', async () => {
    const fixture = await render();
    await fillAndSubmit(fixture);
    fail(409, { title: 'E-mail já cadastrado' });
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('#email-error')?.textContent).toContain('Este e-mail já está cadastrado');
  });

  it.each([0, 502])('says the server is unavailable on status %s', async (status) => {
    const fixture = await render();
    await fillAndSubmit(fixture);
    fail(status);
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain(UNAVAILABLE);
  });

  it('disables the button while sending', async () => {
    const fixture = await render();
    await fillAndSubmit(fixture);
    expect(fixture.nativeElement.querySelector('button[type=submit]').disabled).toBe(true);
  });

  it('links to the login page', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('a[href="/entrar"]')?.textContent).toContain('Já tenho conta');
  });
});
