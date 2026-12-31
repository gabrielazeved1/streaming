import { Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { AbstractControl, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { SERVER_UNAVAILABLE, applyServerFieldErrors, isServerUnavailable, serverMessage } from '../../../core/form-errors';

const MAX_PASSWORD_BYTES = 72;

function maxUtf8Bytes(control: AbstractControl<string>): ValidationErrors | null {
  return new TextEncoder().encode(control.value).length > MAX_PASSWORD_BYTES ? { maxBytes: true } : null;
}

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './register.html',
})
export class Register {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly form = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.minLength(8), maxUtf8Bytes]],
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
    this.auth.register(this.form.getRawValue()).subscribe({
      next: () => this.router.navigateByUrl('/'),
      error: (error: HttpErrorResponse) => this.showError(error),
    });
  }

  protected fieldError(field: 'name' | 'email' | 'password'): string | null {
    const control = this.form.controls[field];
    const fromServer = serverMessage(control.errors);
    if (fromServer) {
      return fromServer;
    }
    if (!control.touched || !control.errors) {
      return null;
    }
    return LOCAL_MESSAGES[field](control.errors);
  }

  private showError(error: HttpErrorResponse): void {
    this.sending.set(false);
    if (error.status === 409) {
      this.form.controls.email.setErrors({ server: 'Este e-mail já está cadastrado' });
    } else if (error.status === 400 && applyServerFieldErrors(this.form, error)) {
      return;
    } else if (isServerUnavailable(error)) {
      this.formError.set(SERVER_UNAVAILABLE);
    } else {
      this.formError.set('Não foi possível criar a conta. Tente de novo.');
    }
  }
}

const LOCAL_MESSAGES: Record<'name' | 'email' | 'password', (errors: ValidationErrors) => string> = {
  name: (errors) => (errors['required'] ? 'Informe seu nome.' : 'O nome pode ter no máximo 100 caracteres.'),
  email: (errors) => (errors['required'] ? 'Informe seu e-mail.' : 'Informe um e-mail válido.'),
  password: (errors) =>
    errors['maxBytes']
      ? 'A senha pode ter no máximo 72 bytes (letras acentuadas contam como 2).'
      : 'A senha precisa ter pelo menos 8 caracteres.',
};
