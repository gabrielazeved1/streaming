import { HttpErrorResponse } from '@angular/common/http';
import { FormGroup } from '@angular/forms';
import { ValidationProblem } from './auth/auth.models';

export const SERVER_UNAVAILABLE = 'Não conseguimos falar com o servidor agora. Tente de novo em instantes.';

// status 0 é falta de rede; 5xx é o backend fora ou a borda sem conseguir falar com ele
export function isServerUnavailable(error: HttpErrorResponse): boolean {
  return error.status === 0 || error.status >= 500;
}

export function applyServerFieldErrors(form: FormGroup, error: HttpErrorResponse): boolean {
  const problem = error.error as ValidationProblem | null;
  const fieldErrors = problem?.errors ?? [];
  for (const { field, message } of fieldErrors) {
    form.get(field)?.setErrors({ server: message });
  }
  return fieldErrors.length > 0;
}

export function serverMessage(errors: Record<string, unknown> | null): string | null {
  return typeof errors?.['server'] === 'string' ? errors['server'] : null;
}
