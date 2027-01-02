import { EMPTY, Observable, Subject, catchError, concatMap, tap } from 'rxjs';

type TrackedVideo = EventTarget & { currentTime: number; duration: number };
type TrackedDocument = EventTarget & { visibilityState: DocumentVisibilityState };

export interface ProgressTrackerOptions {
  video: TrackedVideo;
  durationSeconds: number | null;
  send: (position: number) => Observable<unknown>;
  sendOnExit: (position: number) => Observable<unknown>;
  window: EventTarget;
  document: TrackedDocument;
}

const SEND_INTERVAL_MS = 10_000;

export class ProgressTracker {
  private readonly queue = new Subject<number>();
  private readonly listeners: [EventTarget, string, () => void][];
  private started = false;
  private timer: ReturnType<typeof setInterval> | null = null;
  // a fila deduplica pelo último enviado, e a saída pelo último confirmado, porque um envio em andamento pode ser
  // cortado quando a aba fecha
  private lastQueued: number | null = null;
  private lastConfirmed: number | null = null;

  constructor(private readonly options: ProgressTrackerOptions) {
    // um envio periódico atrasado não pode chegar depois do envio da pausa e gravar uma posição mais velha
    this.queue
      .pipe(
        concatMap((position) =>
          options.send(position).pipe(
            tap({ complete: () => (this.lastConfirmed = position) }),
            catchError(() => {
              if (this.lastQueued === position) {
                this.lastQueued = null;
              }
              return EMPTY;
            }),
          ),
        ),
      )
      .subscribe();

    this.listeners = [
      [options.video, 'playing', () => this.onPlaying()],
      [options.video, 'pause', () => this.onStop(this.position())],
      [options.video, 'ended', () => this.onStop(options.durationSeconds ?? this.position())],
      [options.window, 'pagehide', () => this.sendOnExit()],
      [options.document, 'visibilitychange', () => this.onVisibilityChange()],
    ];
    for (const [target, type, listener] of this.listeners) {
      target.addEventListener(type, listener);
    }
  }

  // a fila termina sem ser cancelada, para um envio em andamento não ser abortado ao sair do player
  destroy(): void {
    this.sendOnExit();
    this.stopTimer();
    for (const [target, type, listener] of this.listeners) {
      target.removeEventListener(type, listener);
    }
    this.queue.complete();
  }

  private onPlaying(): void {
    this.started = true;
    // o playing dispara de novo depois de cada salto, e dois intervalos dobrariam os envios
    if (this.timer === null) {
      this.timer = setInterval(() => this.enqueue(this.position()), SEND_INTERVAL_MS);
    }
  }

  private onStop(position: number): void {
    this.stopTimer();
    if (this.started) {
      this.enqueue(position);
    }
  }

  private onVisibilityChange(): void {
    if (this.options.document.visibilityState === 'hidden') {
      this.sendOnExit();
    }
  }

  private enqueue(position: number): void {
    if (position === this.lastQueued) {
      return;
    }
    this.lastQueued = position;
    this.queue.next(position);
  }

  private sendOnExit(): void {
    const position = this.position();
    if (!this.started || position === this.lastConfirmed) {
      return;
    }
    this.options.sendOnExit(position).subscribe({
      complete: () => (this.lastConfirmed = position),
      error: () => undefined,
    });
  }

  // a duração do vídeo convertido pode passar da registrada por uma fração, e o servidor recusaria a posição
  private position(): number {
    const seconds = Math.floor(this.options.video.currentTime);
    const limit = this.options.durationSeconds;
    return limit === null ? seconds : Math.min(seconds, limit);
  }

  private stopTimer(): void {
    if (this.timer !== null) {
      clearInterval(this.timer);
      this.timer = null;
    }
  }
}
