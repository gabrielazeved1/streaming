import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Router, provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Observable, of, throwError } from 'rxjs';
import { authGuard } from '../../../core/auth/auth.guards';
import { AuthService, SessionState } from '../../../core/auth/auth.service';
import { Playback } from '../catalog.models';
import { CatalogService } from '../catalog.service';
import { HLS_LOADER, HlsClass } from './hls-loader';
import { MoviePlayer } from './movie-player';

@Component({ template: '' })
class Blank {}

type Handler = (event: string, data?: unknown) => void;

const policy = () => ({
  default: {
    maxTimeToFirstByteMs: 10_000,
    maxLoadTimeMs: 20_000,
    timeoutRetry: { maxNumRetry: 6, retryDelayMs: 0, maxRetryDelayMs: 0 },
    errorRetry: { maxNumRetry: 6, retryDelayMs: 1000, maxRetryDelayMs: 8000 },
  },
});

class FakeHls {
  static supported = true;
  static instances: FakeHls[] = [];
  static readonly Events = { MANIFEST_PARSED: 'hlsManifestParsed', ERROR: 'hlsError' };
  static readonly ErrorTypes = { NETWORK_ERROR: 'networkError', MEDIA_ERROR: 'mediaError' };
  static readonly DefaultConfig = {
    manifestLoadPolicy: policy(),
    playlistLoadPolicy: policy(),
    fragLoadPolicy: policy(),
  };

  static isSupported() {
    return FakeHls.supported;
  }

  private readonly handlers = new Map<string, Handler>();
  readonly loadSource = vi.fn();
  readonly attachMedia = vi.fn();
  readonly startLoad = vi.fn();
  readonly recoverMediaError = vi.fn();
  readonly destroy = vi.fn();

  constructor(readonly config: Record<string, any>) {
    FakeHls.instances.push(this);
  }

  on(event: string, handler: Handler) {
    this.handlers.set(event, handler);
  }

  emit(event: string, data?: unknown) {
    this.handlers.get(event)?.(event, data);
  }

  fatal(type: string, code?: number) {
    this.emit(FakeHls.Events.ERROR, { fatal: true, type, response: code === undefined ? undefined : { code } });
  }
}

const bunny: Playback = { title: 'Big Buck Bunny', hlsUrl: '/videos/movies/8/master.m3u8', durationSeconds: 635 };

describe('MoviePlayer', () => {
  let getPlayback: ReturnType<typeof vi.fn<(id: number) => Observable<Playback>>>;
  let sessionState: ReturnType<typeof vi.fn<() => SessionState>>;
  let logout: ReturnType<typeof vi.fn<() => void>>;
  let play: ReturnType<typeof vi.spyOn>;

  async function render(url = '/filmes/8/assistir') {
    const harness = await RouterTestingHarness.create(url);
    await settle(harness);
    return harness;
  }

  // o hls.js chega por uma promessa que o whenStable não acompanha
  async function settle(harness: RouterTestingHarness) {
    await new Promise((resolve) => setTimeout(resolve));
    await harness.fixture.whenStable();
  }

  const player = () => FakeHls.instances.at(-1)!;
  const text = (harness: RouterTestingHarness) => harness.routeNativeElement?.textContent ?? '';
  const url = () => TestBed.inject(Router).url;
  const button = (harness: RouterTestingHarness, label: string) =>
    Array.from(harness.routeNativeElement!.querySelectorAll('button')).find((b) => b.textContent?.trim() === label);

  beforeEach(async () => {
    FakeHls.supported = true;
    FakeHls.instances = [];
    getPlayback = vi.fn(() => of(bunny));
    sessionState = vi.fn(() => 'active');
    logout = vi.fn();
    play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue(undefined);
    await TestBed.configureTestingModule({
      providers: [
        provideRouter(
          [
            { path: '', component: Blank },
            { path: 'entrar', component: Blank },
            { path: 'filmes/:id/assistir', canActivate: [authGuard], component: MoviePlayer },
            { path: 'filmes/:id', component: Blank },
          ],
          withComponentInputBinding(),
        ),
        { provide: CatalogService, useValue: { getPlayback } },
        { provide: AuthService, useValue: { state: sessionState, token: () => 'token-da-ana', logout } },
        { provide: HLS_LOADER, useValue: () => Promise.resolve(FakeHls as unknown as HlsClass) },
      ],
    }).compileComponents();
  });

  afterEach(() => play.mockRestore());

  it('sends the session token in the header of every video request', async () => {
    await render();
    const xhr = { setRequestHeader: vi.fn() };
    player().config['xhrSetup'](xhr, '/videos/movies/8/720p/seg_00001.ts');
    expect(xhr.setRequestHeader).toHaveBeenCalledWith('Authorization', 'Bearer token-da-ana');
  });

  it('keeps the worker off so the page needs no blob script', async () => {
    await render();
    expect(player().config['enableWorker']).toBe(false);
  });

  it('retries each kind of load at most 3 times', async () => {
    await render();
    for (const name of ['manifestLoadPolicy', 'playlistLoadPolicy', 'fragLoadPolicy']) {
      const config = player().config[name].default;
      expect(config.errorRetry.maxNumRetry).toBe(3);
      expect(config.timeoutRetry.maxNumRetry).toBe(3);
      expect(config.maxLoadTimeMs).toBe(20_000);
    }
  });

  it('sends a visitor without session to login and back to the player afterwards', async () => {
    sessionState.mockReturnValue('none');
    await render();
    expect(url()).toBe('/entrar?voltar=%2Ffilmes%2F8%2Fassistir');
    expect(getPlayback).not.toHaveBeenCalled();
    expect(FakeHls.instances).toHaveLength(0);
  });

  it('loads the movie video into the video element and plays when the manifest arrives', async () => {
    const harness = await render();
    expect(getPlayback).toHaveBeenCalledWith(8);
    const video = harness.routeNativeElement!.querySelector('video')!;
    expect(player().attachMedia).toHaveBeenCalledWith(video);
    expect(player().loadSource).toHaveBeenCalledWith('/videos/movies/8/master.m3u8');
    expect(video.hasAttribute('controls')).toBe(true);
    expect(harness.routeNativeElement!.querySelector('[aria-busy=true]')).not.toBeNull();

    player().emit(FakeHls.Events.MANIFEST_PARSED);
    await settle(harness);

    expect(play).toHaveBeenCalled();
    expect(harness.routeNativeElement!.querySelector('[aria-busy=true]')).toBeNull();
  });

  it('shows the title and goes back to the movie page', async () => {
    const harness = await render();
    expect(harness.routeNativeElement!.querySelector('h1')?.textContent).toContain('Big Buck Bunny');
    const back = harness.routeNativeElement!.querySelector<HTMLAnchorElement>('a[data-action=back]')!;
    expect(back.textContent).toContain('Voltar ao filme');
    expect(back.getAttribute('href')).toBe('/filmes/8');
  });

  it('says the movie was not found without asking the server when the id is not a number', async () => {
    const harness = await render('/filmes/abc/assistir');
    expect(getPlayback).not.toHaveBeenCalled();
    expect(text(harness)).toContain('Filme não encontrado.');
    expect(harness.routeNativeElement!.querySelector('a[data-action=back]')?.getAttribute('href')).toBe('/');
  });

  it('says the movie has no video yet', async () => {
    getPlayback.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 404, error: { title: 'Vídeo indisponível' } })),
    );
    const harness = await render();
    expect(text(harness)).toContain('Este filme ainda não tem vídeo.');
    expect(harness.routeNativeElement!.querySelector('a[data-action=back]')?.getAttribute('href')).toBe('/filmes/8');
    expect(FakeHls.instances).toHaveLength(0);
  });

  it.each([
    [404, { title: 'Filme não encontrado' }],
    [400, { title: 'Parâmetro inválido' }],
  ])('says the movie was not found when the server answers %s', async (status, error) => {
    getPlayback.mockReturnValue(throwError(() => new HttpErrorResponse({ status, error })));
    const harness = await render();
    expect(text(harness)).toContain('Filme não encontrado.');
  });

  it('ends the session and goes to login when the server answers 401', async () => {
    getPlayback.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    await render();
    expect(logout).toHaveBeenCalled();
    expect(url()).toBe('/entrar?expirou=1&voltar=%2Ffilmes%2F8%2Fassistir');
  });

  it('ends the session and goes to login when a video file answers 401', async () => {
    const harness = await render();
    player().fatal(FakeHls.ErrorTypes.NETWORK_ERROR, 401);
    await settle(harness);
    expect(logout).toHaveBeenCalled();
    expect(player().destroy).toHaveBeenCalled();
    expect(url()).toBe('/entrar?expirou=1&voltar=%2Ffilmes%2F8%2Fassistir');
  });

  it.each([403, 404])('says the video is not available when a video file answers %s', async (code) => {
    const harness = await render();
    player().fatal(FakeHls.ErrorTypes.NETWORK_ERROR, code);
    await settle(harness);
    expect(text(harness)).toContain('Este vídeo não está disponível.');
    expect(harness.routeNativeElement!.querySelector('a[data-action=back]')?.getAttribute('href')).toBe('/filmes/8');
  });

  it.each([0, 500])('shows a friendly error and asks the server again when it answers %s', async (status) => {
    getPlayback.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status })));
    const harness = await render();
    expect(text(harness)).toContain('Não conseguimos carregar o vídeo agora. Tente de novo em instantes.');

    button(harness, 'Tentar de novo')!.click();
    await settle(harness);

    expect(getPlayback).toHaveBeenCalledTimes(2);
    expect(player().loadSource).toHaveBeenCalledWith('/videos/movies/8/master.m3u8');
  });

  it('resumes loading from the current position after a network failure', async () => {
    const harness = await render();
    player().fatal(FakeHls.ErrorTypes.NETWORK_ERROR);
    await settle(harness);
    expect(text(harness)).toContain('Não conseguimos carregar o vídeo agora. Tente de novo em instantes.');

    button(harness, 'Tentar de novo')!.click();
    await settle(harness);

    expect(player().startLoad).toHaveBeenCalledWith(0);
    expect(text(harness)).not.toContain('Não conseguimos carregar o vídeo agora.');
  });

  it('asks the player to recover after a media failure', async () => {
    const harness = await render();
    player().fatal(FakeHls.ErrorTypes.MEDIA_ERROR);
    await settle(harness);

    button(harness, 'Tentar de novo')!.click();
    await settle(harness);

    expect(player().recoverMediaError).toHaveBeenCalled();
  });

  it('ignores errors the player recovers from by itself', async () => {
    const harness = await render();
    player().emit(FakeHls.Events.ERROR, { fatal: false, type: FakeHls.ErrorTypes.NETWORK_ERROR });
    await settle(harness);
    expect(text(harness)).not.toContain('Não conseguimos carregar o vídeo agora.');
  });

  it('tells the browser cannot play the video', async () => {
    FakeHls.supported = false;
    const harness = await render();
    expect(text(harness)).toContain('Seu navegador não consegue tocar este vídeo. Use o Firefox.');
    expect(FakeHls.instances).toHaveLength(0);
  });

  it('ends the session without asking the server when it expired after the page opened', async () => {
    sessionState.mockReturnValueOnce('active').mockReturnValue('expired');
    await render();
    expect(getPlayback).not.toHaveBeenCalled();
    expect(logout).toHaveBeenCalled();
    expect(url()).toBe('/entrar?expirou=1&voltar=%2Ffilmes%2F8%2Fassistir');
  });

  it('stops the video and its requests when leaving the page', async () => {
    const harness = await render();
    await harness.navigateByUrl('/filmes/8');
    expect(player().destroy).toHaveBeenCalled();
  });
});
