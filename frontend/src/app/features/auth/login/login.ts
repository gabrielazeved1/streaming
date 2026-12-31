import { Component, inject, input, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { safeRedirect } from '../../../core/auth/safe-redirect';
import { SERVER_UNAVAILABLE, applyServerFieldErrors, isServerUnavailable, serverMessage } from '../../../core/form-errors';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login.html',
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  // vêm da query string pelo withComponentInputBinding
  readonly expirou = input<string>();
  readonly voltar = input<string>();

  protected readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required]],
    password: ['', [Validators.required]],
  });
  protected readonly sending = signal(false);
  protected readonly formError = signal<string | null>(null);

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.sending.set(true);
    this.formError.set(null);
    this.auth.login(this.form.getRawValue()).subscribe({
      next: () => this.router.navigateByUrl(safeRedirect(this.voltar())),
      error: (error: HttpErrorResponse) => this.showError(error),
    });
  }

  protected fieldError(field: 'email' | 'password'): string | null {
    const control = this.form.controls[field];
    const fromServer = serverMessage(control.errors);
    if (fromServer) {
      return fromServer;
    }
    if (!control.touched || !control.errors) {
      return null;
    }
    return field === 'email' ? 'Informe seu e-mail.' : 'Informe sua senha.';
  }

  private showError(error: HttpErrorResponse): void {
    this.sending.set(false);
    if (error.status === 401) {
      this.form.controls.password.reset();
      this.formError.set('E-mail ou senha inválidos');
    } else if (error.status === 400 && applyServerFieldErrors(this.form, error)) {
      return;
    } else if (isServerUnavailable(error)) {
      this.formError.set(SERVER_UNAVAILABLE);
    } else {
      this.formError.set('Não foi possível entrar. Tente de novo.');
    }
  }
}
