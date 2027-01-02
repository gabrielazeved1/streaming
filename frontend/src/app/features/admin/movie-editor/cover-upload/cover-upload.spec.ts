import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { Subject, throwError } from 'rxjs';
import { AdminMovie } from '../../admin.models';
import { AdminService } from '../../admin.service';
import { CoverUpload } from './cover-upload';

const FIVE_MB = 5 * 1024 * 1024;

function movie(coverUrl: string | null = null): AdminMovie {
  return {
    id: 42, title: 'A General', synopsis: '', releaseYear: 1926, ageRating: 'L', genres: [], coverUrl,
    status: 'READY', durationSeconds: 60, failureMessage: null, hasVideo: true,
    createdAt: '2027-01-02T10:00:00Z', updatedAt: '2027-01-02T10:00:00Z',
  };
}

function image(type: string, size = 10, name = 'capa'): File {
  const file = new File(['x'], name, { type });
  Object.defineProperty(file, 'size', { value: size });
  return file;
}

describe('CoverUpload', () => {
  let response: Subject<void>;
  let uploadCover: ReturnType<typeof vi.fn>;
  let createObjectURL: ReturnType<typeof vi.fn>;
  let revokeObjectURL: ReturnType<typeof vi.fn>;

  async function render(coverUrl: string | null = null) {
    const fixture = TestBed.createComponent(CoverUpload);
    fixture.componentRef.setInput('movie', movie(coverUrl));
    await fixture.whenStable();
    return fixture;
  }

  async function choose(fixture: Awaited<ReturnType<typeof render>>, file: File) {
    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input[type=file]')!;
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  const sendButton = (fixture: Awaited<ReturnType<typeof render>>) =>
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button[data-action=send-cover]')!;

  const alertText = (fixture: Awaited<ReturnType<typeof render>>) =>
    (fixture.nativeElement as HTMLElement).querySelector('[role=alert]')?.textContent?.trim();

  beforeEach(async () => {
    response = new Subject<void>();
    uploadCover = vi.fn(() => response);
    let next = 0;
    createObjectURL = vi.fn(() => `blob:previa-${++next}`);
    revokeObjectURL = vi.fn();
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL, revokeObjectURL }));
    await TestBed.configureTestingModule({
      imports: [CoverUpload],
      providers: [{ provide: AdminService, useValue: { uploadCover } }],
    }).compileComponents();
  });

  afterEach(() => vi.unstubAllGlobals());

  it('accepts only the three image formats', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.querySelector('input[type=file]').getAttribute('accept'))
      .toBe('image/jpeg,image/png,image/webp');
  });

  it('shows the current cover before anything is chosen', async () => {
    const fixture = await render('/covers/42.png');
    expect(fixture.nativeElement.querySelector('img').getAttribute('src')).toBe('/covers/42.png');
  });

  it('previews the chosen image and revokes the previous preview', async () => {
    const fixture = await render('/covers/42.png');

    await choose(fixture, image('image/png'));
    expect(fixture.nativeElement.querySelector('img').getAttribute('src')).toBe('blob:previa-1');

    await choose(fixture, image('image/jpeg'));
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:previa-1');
    expect(fixture.nativeElement.querySelector('img').getAttribute('src')).toBe('blob:previa-2');
  });

  it('revokes the preview when leaving the page', async () => {
    const fixture = await render();
    await choose(fixture, image('image/webp'));

    fixture.destroy();

    expect(revokeObjectURL).toHaveBeenCalledWith('blob:previa-1');
  });

  it('refuses another type without asking the server', async () => {
    const fixture = await render();

    await choose(fixture, image('application/pdf', 10, 'capa.pdf'));

    expect(alertText(fixture)).toBe('Envie uma imagem JPEG, PNG ou WebP.');
    expect(sendButton(fixture).disabled).toBe(true);
    expect(createObjectURL).not.toHaveBeenCalled();
  });

  it('refuses more than 5 MB without asking the server', async () => {
    const fixture = await render();

    await choose(fixture, image('image/png', FIVE_MB + 1));

    expect(alertText(fixture)).toBe('A capa pode ter no máximo 5 MB.');
    expect(sendButton(fixture).disabled).toBe(true);
  });

  it('accepts exactly 5 MB', async () => {
    const fixture = await render();

    await choose(fixture, image('image/png', FIVE_MB));

    expect(alertText(fixture)).toBeUndefined();
    expect(sendButton(fixture).disabled).toBe(false);
  });

  it('sends the cover and asks the page to reload the movie', async () => {
    const fixture = await render();
    const changed = vi.fn();
    fixture.componentInstance.changed.subscribe(changed);
    const file = image('image/png');
    await choose(fixture, file);

    sendButton(fixture).click();
    await fixture.whenStable();
    expect(uploadCover).toHaveBeenCalledWith(42, file);
    expect(sendButton(fixture).disabled).toBe(true);

    response.next();
    response.complete();
    await fixture.whenStable();
    expect(changed).toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('[role=status]')?.textContent).toContain('Capa salva.');
  });

  it('shows the saved cover from the server instead of the preview after sending', async () => {
    const fixture = await render();
    await choose(fixture, image('image/png'));
    sendButton(fixture).click();
    response.next();
    response.complete();
    fixture.componentRef.setInput('movie', movie('/covers/42.png'));
    await fixture.whenStable();

    expect(revokeObjectURL).toHaveBeenCalledWith('blob:previa-1');
    expect(fixture.nativeElement.querySelector('img').getAttribute('src')).toBe('/covers/42.png');
    expect(sendButton(fixture).disabled).toBe(true);
  });

  it.each([
    [413, 'A capa pode ter no máximo 5 MB.'],
    [422, 'Envie uma imagem JPEG, PNG ou WebP.'],
  ])('shows the server detail for %i', async (status, detail) => {
    uploadCover.mockReturnValue(throwError(() => new HttpErrorResponse({ status, error: { detail } })));
    const fixture = await render();
    await choose(fixture, image('image/png'));

    sendButton(fixture).click();
    await fixture.whenStable();

    expect(alertText(fixture)).toBe(detail);
  });

  it('has a generic message for anything else', async () => {
    uploadCover.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = await render();
    await choose(fixture, image('image/png'));

    sendButton(fixture).click();
    await fixture.whenStable();

    expect(alertText(fixture)).toBe('Não foi possível enviar a capa. Tente de novo.');
  });
});
