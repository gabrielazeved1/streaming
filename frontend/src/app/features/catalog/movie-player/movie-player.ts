import { HttpErrorResponse } from '@angular/common/http';
import { DOCUMENT } from '@angular/common';
import { Component, DestroyRef, ElementRef, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import type Hls from 'hls.js';
import type { ErrorData, HlsConfig, LoadPolicy, RetryConfig } from 'hls.js';
import { Subscription } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { Playback } from '../catalog.models';
import { CatalogService } from '../catalog.service';
import { formatClock } from '../format-clock';
import { ProgressService } from '../progress.service';
import { HLS_LOADER, HlsClass } from './hls-loader';
import { ProgressTracker } from './progress-tracker';

type PlayerState =
  | { status: 'loading' }
  | { status: 'playing' }
  | { status: 'not-found' }
  | { status: 'no-video' }
  | { status: 'unavailable' }
  | { status: 'error'; retry: 'request' | 'network' | 'media' }
  | { status: 'unsupported' };

const MAX_RETRIES = 3;
const RESUME_NOTICE_MS = 5_000;

@Component({
  selector: 'app-movie-player',
  imports: [RouterLink],
  templateUrl: './movie-player.html',
})
export class MoviePlayer {
  private readonly catalog = inject(CatalogService);
  private readonly progress = inject(ProgressService);
  private readonly document = inject(DOCUMENT);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly loadHls = inject(HLS_LOADER);
  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');

  private hls: Hls | null = null;
  private tracker: ProgressTracker | null = null;
  private noticeTimer: ReturnType<typeof setTimeout> | null = null;
  private noticeVideo: HTMLVideoElement | null = null;
  private readonly hideNoticeSoon = () => {
    this.noticeTimer ??= setTimeout(() => this.resumedFrom.set(null), RESUME_NOTICE_MS);
  };
  private request: Subscription | null = null;
  // cada início ganha um número, e respostas de um início anterior são descartadas
  private attempt = 0;

  readonly id = input.required<string>();

  protected readonly state = signal<PlayerState>({ status: 'loading' });
  protected readonly title = signal<string | null>(null);
  protected readonly manifestLoaded = signal(false);
  protected readonly showsVideo = computed(() => ['loading', 'playing'].includes(this.state().status));
  protected readonly resumedFrom = signal<number | null>(null);
  protected readonly resumeLabel = computed(() => {
    const position = this.resumedFrom();
    return position === null ? null : formatClock(position);
  });

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.start(id));
    });
    inject(DestroyRef).onDestroy(() => this.stop());
  }

  protected restart(): void {
    this.video().nativeElement.currentTime = 0;
    this.hideNotice();
  }

  protected tryAgain(): void {
    const current = this.state();
    if (current.status !== 'error') {
      return;
    }
    if (current.retry === 'request' || !this.hls) {
      this.start(this.id());
      return;
    }
    this.state.set({ status: 'playing' });
    if (current.retry === 'network') {
      this.hls.startLoad(this.video().nativeElement.currentTime);
    } else {
      this.hls.recoverMediaError();
    }
  }

  private start(id: string): void {
    this.stop();
    const attempt = this.attempt;
    this.state.set({ status: 'loading' });
    if (!/^\d+$/.test(id)) {
      this.state.set({ status: 'not-found' });
      return;
    }
    if (this.auth.state() === 'expired') {
      this.endSession();
      return;
    }
    this.request = this.catalog.getPlayback(Number(id)).subscribe({
      next: (playback) => this.play(playback, attempt),
      error: (error: HttpErrorResponse) => this.handleRequestError(error),
    });
  }

  // o vídeo já existe no template, então o attachMedia sempre o encontra depois do import assíncrono
  private async play(playback: Playback, attempt: number): Promise<void> {
    const HlsPlayer = await this.loadHls();
    if (attempt !== this.attempt) {
      return;
    }
    if (!HlsPlayer.isSupported()) {
      this.state.set({ status: 'unsupported' });
      return;
    }
    const hls = new HlsPlayer(this.config(HlsPlayer, playback.resumePositionSeconds));
    this.hls = hls;
    this.title.set(playback.title);
    this.track(playback);
    hls.on(HlsPlayer.Events.MANIFEST_PARSED, () => {
      this.manifestLoaded.set(true);
      // o firefox pode recusar o autoplay, e aí os controles ficam para a pessoa tocar
      this.video().nativeElement.play().catch(() => undefined);
    });
    hls.on(HlsPlayer.Events.ERROR, (_event, data) => this.handlePlayerError(HlsPlayer, data));
    hls.attachMedia(this.video().nativeElement);
    hls.loadSource(playback.hlsUrl);
    this.state.set({ status: 'playing' });
  }

  private config(HlsPlayer: HlsClass, resumePosition: number): Partial<HlsConfig> {
    const defaults = HlsPlayer.DefaultConfig;
    return {
      // o hls.js já baixa os trechos a partir da posição salva, em vez de carregar o começo e saltar
      ...(resumePosition > 0 && { startPosition: resumePosition }),
      // com o worker o hls.js cria um script blob:, que a csp da borda não permite
      enableWorker: false,
      // o token vai no cabeçalho, nunca no endereço (adr-0003)
      xhrSetup: (xhr) => {
        const token = this.auth.token();
        if (token) {
          xhr.setRequestHeader('Authorization', `Bearer ${token}`);
        }
      },
      manifestLoadPolicy: withRetries(defaults.manifestLoadPolicy),
      playlistLoadPolicy: withRetries(defaults.playlistLoadPolicy),
      fragLoadPolicy: withRetries(defaults.fragLoadPolicy),
    };
  }

  private track(playback: Playback): void {
    const movieId = Number(this.id());
    const video = this.video().nativeElement;
    this.tracker = new ProgressTracker({
      video,
      durationSeconds: playback.durationSeconds,
      send: (position) => this.progress.save(movieId, position),
      sendOnExit: (position) => this.progress.saveOnExit(movieId, position),
      window: this.document.defaultView ?? window,
      document: this.document,
    });
    if (playback.resumePositionSeconds > 0) {
      this.resumedFrom.set(playback.resumePositionSeconds);
      // os 5 s contam do início da reprodução, para o aviso não sumir enquanto o autoplay está bloqueado
      video.addEventListener('playing', this.hideNoticeSoon);
      this.noticeVideo = video;
    }
  }

  private hideNotice(): void {
    this.noticeVideo?.removeEventListener('playing', this.hideNoticeSoon);
    this.noticeVideo = null;
    if (this.noticeTimer !== null) {
      clearTimeout(this.noticeTimer);
      this.noticeTimer = null;
    }
    this.resumedFrom.set(null);
  }

  private handleRequestError(error: HttpErrorResponse): void {
    if (error.status === 401) {
      this.endSession();
    } else if (error.status === 404 && error.error?.title === 'Vídeo indisponível') {
      this.state.set({ status: 'no-video' });
    } else if (error.status === 404 || error.status === 400) {
      this.state.set({ status: 'not-found' });
    } else {
      this.state.set({ status: 'error', retry: 'request' });
    }
  }

  private handlePlayerError(HlsPlayer: HlsClass, data: ErrorData): void {
    if (!data.fatal) {
      return;
    }
    const code = data.response?.code;
    if (code === 401) {
      this.endSession();
    } else if (code === 403 || code === 404) {
      this.stop();
      this.state.set({ status: 'unavailable' });
    } else {
      const retry = data.type === HlsPlayer.ErrorTypes.NETWORK_ERROR ? 'network' : 'media';
      this.state.set({ status: 'error', retry });
    }
  }

  private endSession(): void {
    this.stop();
    this.auth.logout();
    this.router.navigate(['/entrar'], { queryParams: { expirou: 1, voltar: this.router.url } });
  }

  private stop(): void {
    this.attempt++;
    this.request?.unsubscribe();
    this.request = null;
    this.tracker?.destroy();
    this.tracker = null;
    this.hideNotice();
    this.hls?.destroy();
    this.hls = null;
    this.manifestLoaded.set(false);
    this.title.set(null);
  }
}

function withRetries(policy: LoadPolicy): LoadPolicy {
  const config = policy.default;
  return {
    default: { ...config, errorRetry: limited(config.errorRetry), timeoutRetry: limited(config.timeoutRetry) },
  };
}

function limited(retry: RetryConfig | null): RetryConfig | null {
  return retry && { ...retry, maxNumRetry: MAX_RETRIES };
}
