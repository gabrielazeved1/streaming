import { Component, DestroyRef, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { AdminMovie } from '../../admin.models';
import { AdminService } from '../../admin.service';

type UploadPhase = 'idle' | 'sending' | 'done';

@Component({
  selector: 'app-video-upload',
  templateUrl: './video-upload.html',
})
export class VideoUpload {
  private readonly admin = inject(AdminService);
  private readonly destroyRef = inject(DestroyRef);

  readonly movie = input.required<AdminMovie>();
  // a página recarrega o filme para mostrar o status novo
  readonly changed = output<void>();

  protected readonly file = signal<File | null>(null);
  protected readonly phase = signal<UploadPhase>('idle');
  protected readonly percent = signal(0);
  protected readonly error = signal<string | null>(null);
  protected readonly canRetry = signal(false);

  protected choose(input: HTMLInputElement): void {
    this.file.set(input.files?.[0] ?? null);
    this.error.set(null);
  }

  // sair da página cancela a inscrição, o que aborta o envio; o servidor descarta o arquivo parcial
  protected send(): void {
    const file = this.file();
    if (!file) {
      return;
    }
    this.phase.set('sending');
    this.percent.set(0);
    this.error.set(null);
    this.canRetry.set(false);
    this.admin
      .uploadVideo(this.movie().id, file)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (state) => {
          if (state.kind === 'progress') {
            this.percent.set(state.percent);
          } else {
            this.phase.set('done');
            this.changed.emit();
          }
        },
        error: (error: HttpErrorResponse) => this.showError(error),
      });
  }

  private showError(error: HttpErrorResponse): void {
    this.phase.set('idle');
    const detail = typeof error.error?.detail === 'string' ? error.error.detail : null;
    switch (error.status) {
      case 409:
        this.error.set('Este filme não aceita vídeo agora.');
        this.changed.emit();
        break;
      case 413:
      case 422:
        this.error.set(detail ?? 'O arquivo não foi aceito.');
        break;
      case 503:
        this.error.set(detail ?? 'A fila de conversão está cheia. Tente de novo em alguns minutos.');
        this.canRetry.set(true);
        break;
      // a conexão caiu, ou o servidor recusou antes do fim do envio e o navegador só viu a falha de rede
      case 0:
        this.error.set('O envio foi interrompido.');
        this.changed.emit();
        break;
      default:
        this.error.set('Não foi possível enviar o vídeo. Tente de novo.');
    }
  }
}
