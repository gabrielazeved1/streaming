import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, throwError } from 'rxjs';
import { AdminMovie, MovieStatus, UploadState } from '../../admin.models';
import { AdminService } from '../../admin.service';
import { VideoUpload } from './video-upload';

function movie(status: MovieStatus): AdminMovie {
  return {
    id: 42, title: 'A General', synopsis: '', releaseYear: 1926, ageRating: 'L', genres: [], coverUrl: null, status,
    durationSeconds: null, failureMessage: null, hasVideo: status === 'READY',
    createdAt: '2027-01-02T10:00:00Z', updatedAt: '2027-01-02T10:00:00Z',
  };
}

describe('VideoUpload', () => {
  let events: Subject<UploadState>;
  let uploadVideo: ReturnType<typeof vi.fn>;

  async function render(status: MovieStatus) {
    const fixture = TestBed.createComponent(VideoUpload);
    fixture.componentRef.setInput('movie', movie(status));
    await fixture.whenStable();
    return fixture;
  }

  function choose(element: HTMLElement, file: File): void {
    const input = element.querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(input, 'files', { value: [file] });
    input.dispatchEvent(new Event('change'));
  }

  beforeEach(async () => {
    events = new Subject<UploadState>();
    uploadVideo = vi.fn(() => events);
    await TestBed.configureTestingModule({
      imports: [VideoUpload],
      providers: [{ provide: AdminService, useValue: { uploadVideo } }],
    }).compileComponents();
  });

  it('accepts only video files', async () => {
    const fixture = await render('DRAFT');
    expect(fixture.nativeElement.querySelector('input[type=file]').getAttribute('accept')).toBe('video/*');
  });

  it('sends the chosen video showing the progress and announces the conversion', async () => {
    const fixture = await render('DRAFT');
    const changed = vi.fn();
    fixture.componentInstance.changed.subscribe(changed);
    const element: HTMLElement = fixture.nativeElement;
    const file = new File(['video'], 'filme.mp4', { type: 'video/mp4' });

    choose(element, file);
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('button[data-action=send-video]')!.click();
    expect(uploadVideo).toHaveBeenCalledWith(42, file);

    events.next({ kind: 'progress', percent: 40 });
    await fixture.whenStable();
    const bar = element.querySelector('[role=progressbar]')!;
    expect(bar.getAttribute('aria-valuenow')).toBe('40');
    expect(element.textContent).toContain('40%');

    events.next({ kind: 'done', status: 'PROCESSING' });
    events.complete();
    await fixture.whenStable();
    expect(element.textContent).toContain('Vídeo recebido. A conversão começou.');
    expect(changed).toHaveBeenCalled();
  });

  it('also accepts a new video after a failure', async () => {
    const fixture = await render('FAILED');
    expect(fixture.nativeElement.querySelector('button[data-action=send-video]')).not.toBeNull();
  });

  it('waits for a file before sending', async () => {
    const fixture = await render('DRAFT');
    expect(fixture.nativeElement.querySelector('button[data-action=send-video]').disabled).toBe(true);
  });

  it('does not offer the upload while converting', async () => {
    const fixture = await render('PROCESSING');
    expect(fixture.nativeElement.querySelector('input[type=file]')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('O vídeo está em conversão.');
  });

  it('does not offer to replace the video of a ready movie', async () => {
    const fixture = await render('READY');
    expect(fixture.nativeElement.querySelector('input[type=file]')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain(
      'Este filme já tem vídeo. A troca de vídeo não faz parte desta versão.',
    );
  });

  it('stops the upload when leaving the page', async () => {
    const fixture = await render('DRAFT');
    choose(fixture.nativeElement, new File(['video'], 'filme.mp4'));
    await fixture.whenStable();
    fixture.nativeElement.querySelector('button[data-action=send-video]').click();
    expect(events.observed).toBe(true);
    fixture.destroy();
    expect(events.observed).toBe(false);
  });

  describe('when the server refuses', () => {
    async function sendFailing(status: number, detail?: string) {
      uploadVideo.mockReturnValue(throwError(() => new HttpErrorResponse({ status, error: detail ? { detail } : null })));
      const fixture = await render('DRAFT');
      const changed = vi.fn();
      fixture.componentInstance.changed.subscribe(changed);
      choose(fixture.nativeElement, new File(['video'], 'filme.mp4'));
      await fixture.whenStable();
      fixture.nativeElement.querySelector('button[data-action=send-video]').click();
      await fixture.whenStable();
      const alert = (fixture.nativeElement as HTMLElement).querySelector('[role=alert]')?.textContent?.trim();
      return { fixture, changed, alert };
    }

    it('explains a conflict and reloads the movie', async () => {
      const { alert, changed } = await sendFailing(409, 'Só filmes em rascunho ou com falha recebem vídeo.');
      expect(alert).toBe('Este filme não aceita vídeo agora.');
      expect(changed).toHaveBeenCalled();
    });

    it('shows the server detail for a file too large', async () => {
      const { alert, changed } = await sendFailing(413, 'O vídeo pode ter no máximo 2 GB.');
      expect(alert).toBe('O vídeo pode ter no máximo 2 GB.');
      expect(changed).not.toHaveBeenCalled();
    });

    it('shows the server detail for a file that is not a video', async () => {
      const { alert } = await sendFailing(
        422,
        'O arquivo não é um vídeo em formato aceito (MP4, MOV, MKV, WebM, AVI ou MPEG-TS).',
      );
      expect(alert).toBe('O arquivo não é um vídeo em formato aceito (MP4, MOV, MKV, WebM, AVI ou MPEG-TS).');
    });

    it('offers to try again when the queue is full', async () => {
      const { fixture, alert } = await sendFailing(503, 'Já há conversões demais na fila. Tente de novo em alguns minutos.');
      expect(alert).toContain('Já há conversões demais na fila.');
      uploadVideo.mockReturnValue(new Subject<UploadState>());
      const retry = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')]
        .find((button) => button.textContent?.includes('Tentar de novo'));
      retry!.click();
      expect(uploadVideo).toHaveBeenCalledTimes(2);
    });

    it('says the upload was interrupted and reloads the movie when the connection drops', async () => {
      const { alert, changed } = await sendFailing(0);
      expect(alert).toBe('O envio foi interrompido.');
      expect(changed).toHaveBeenCalled();
    });

    it('has a generic message for anything else', async () => {
      const { alert } = await sendFailing(500);
      expect(alert).toBe('Não foi possível enviar o vídeo. Tente de novo.');
    });
  });
});
