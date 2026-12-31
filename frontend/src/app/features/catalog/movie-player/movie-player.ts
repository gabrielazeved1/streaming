import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, ElementRef, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import type Hls from 'hls.js';
import type { ErrorData, HlsConfig, LoadPolicy, RetryConfig } from 'hls.js';
import { Subscription } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { Playback } from '../catalog.models';
import { CatalogService } from '../catalog.service';
import { HLS_LOADER, HlsClass } from './hls-loader';

type PlayerState =
  | { status: 'loading' }
  | { status: 'playing' }
  | { status: 'not-found' }
  | { status: 'no-video' }
  | { status: 'unavailable' }
  | { status: 'error'; retry: 'request' | 'network' | 'media' }
  | { status: 'unsupported' };

const MAX_RETRIES = 3;

@Component({
  selector: 'app-movie-player',
  imports: [RouterLink],
  templateUrl: './movie-player.html',
})
export class MoviePlayer {
  private readonly catalog = inject(CatalogService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly loadHls = inject(HLS_LOADER);
  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');

  private hls: Hls | null = null;
  private request: Subscription | null = null;
  // cada início ganha um número, e respostas de um início anterior são descartadas
  private attempt = 0;

  readonly id = input.required<string>();

  protected readonly state = signal<PlayerState>({ status: 'loading' });
  protected readonly title = signal<string | null>(null);
  protected readonly manifestLoaded = signal(false);
  protected readonly showsVideo = computed(() => ['loading', 'playing'].includes(this.state().status));

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.start(id));
    });
    inject(DestroyRef).onDestroy(() => this.stop());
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
    const hls = new HlsPlayer(this.config(HlsPlayer));
    this.hls = hls;
    this.title.set(playback.title);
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

  private config(HlsPlayer: HlsClass): Partial<HlsConfig> {
    const defaults = HlsPlayer.DefaultConfig;
    return {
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
