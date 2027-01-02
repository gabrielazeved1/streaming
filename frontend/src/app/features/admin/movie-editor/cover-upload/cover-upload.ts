import { Component, DestroyRef, computed, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { AdminMovie } from '../../admin.models';
import { AdminService } from '../../admin.service';

const ACCEPTED_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const MAX_BYTES = 5 * 1024 * 1024;

@Component({
  selector: 'app-cover-upload',
  templateUrl: './cover-upload.html',
})
export class CoverUpload {
  private readonly admin = inject(AdminService);
  private readonly destroyRef = inject(DestroyRef);

  readonly movie = input.required<AdminMovie>();
  // a página recarrega o filme para mostrar a capa nova
  readonly changed = output<void>();

  protected readonly accept = ACCEPTED_TYPES.join(',');
  protected readonly file = signal<File | null>(null);
  protected readonly preview = signal<string | null>(null);
  protected readonly sending = signal(false);
  protected readonly saved = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly shown = computed(() => this.preview() ?? this.movie().coverUrl);

  constructor() {
    this.destroyRef.onDestroy(() => this.revokePreview());
  }

  // a recusa local poupa o envio; o servidor confere de novo pelo conteúdo
  protected choose(input: HTMLInputElement): void {
    const chosen = input.files?.[0] ?? null;
    this.revokePreview();
    this.file.set(null);
    this.saved.set(false);
    this.error.set(null);
    if (!chosen) {
      return;
    }
    if (!ACCEPTED_TYPES.includes(chosen.type)) {
      this.error.set('Envie uma imagem JPEG, PNG ou WebP.');
      return;
    }
    if (chosen.size > MAX_BYTES) {
      this.error.set('A capa pode ter no máximo 5 MB.');
      return;
    }
    this.file.set(chosen);
    this.preview.set(URL.createObjectURL(chosen));
  }

  protected send(): void {
    const file = this.file();
    if (!file) {
      return;
    }
    this.sending.set(true);
    this.error.set(null);
    this.admin
      .uploadCover(this.movie().id, file)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        // a prévia sai, e a capa vem do filme recarregado, já pelo endereço do servidor
        complete: () => {
          this.sending.set(false);
          this.saved.set(true);
          this.revokePreview();
          this.file.set(null);
          this.changed.emit();
        },
        error: (error: HttpErrorResponse) => this.showError(error),
      });
  }

  private showError(error: HttpErrorResponse): void {
    this.sending.set(false);
    const detail = typeof error.error?.detail === 'string' ? error.error.detail : null;
    const fromServer = error.status === 413 || error.status === 422;
    this.error.set(fromServer && detail ? detail : 'Não foi possível enviar a capa. Tente de novo.');
  }

  private revokePreview(): void {
    const url = this.preview();
    if (url) {
      URL.revokeObjectURL(url);
      this.preview.set(null);
    }
  }
}
