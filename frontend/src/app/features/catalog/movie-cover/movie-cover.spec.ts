import { TestBed } from '@angular/core/testing';
import { MovieCover } from './movie-cover';

describe('MovieCover', () => {
  async function render(title: string, coverUrl: string | null) {
    const fixture = TestBed.createComponent(MovieCover);
    fixture.componentRef.setInput('title', title);
    fixture.componentRef.setInput('coverUrl', coverUrl);
    await fixture.whenStable();
    return fixture;
  }

  it('shows the cover image when there is one', async () => {
    const fixture = await render('Nosferatu', '/covers/3.jpg');
    const img: HTMLImageElement = fixture.nativeElement.querySelector('img');
    expect(img.getAttribute('src')).toBe('/covers/3.jpg');
    expect(img.alt).toBe('Capa de Nosferatu');
    expect(img.getAttribute('loading')).toBe('lazy');
  });

  it('shows the neutral image with the title when there is no cover', async () => {
    const fixture = await render('Nosferatu', null);
    expect(fixture.nativeElement.querySelector('img')).toBeNull();
    const placeholder: HTMLElement = fixture.nativeElement.querySelector('[role="img"]');
    expect(placeholder.getAttribute('aria-label')).toBe('Nosferatu');
    expect(placeholder.textContent).toContain('Nosferatu');
  });

  it('falls back to the neutral image when the cover fails to load', async () => {
    const fixture = await render('Nosferatu', '/covers/inexistente.jpg');
    fixture.nativeElement.querySelector('img').dispatchEvent(new Event('error'));
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('img')).toBeNull();
    expect(fixture.nativeElement.querySelector('[role="img"]')).not.toBeNull();
  });

  it('keeps the 2:3 proportion with and without cover', async () => {
    const withCover = await render('Nosferatu', '/covers/3.jpg');
    expect(withCover.nativeElement.querySelector('.aspect-\\[2\\/3\\]')).not.toBeNull();
    const withoutCover = await render('Nosferatu', null);
    expect(withoutCover.nativeElement.querySelector('.aspect-\\[2\\/3\\]')).not.toBeNull();
  });
});
