import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AccessDenied } from './access-denied';

describe('AccessDenied', () => {
  it('explains the person has no permission and links back home', async () => {
    await TestBed.configureTestingModule({ imports: [AccessDenied], providers: [provideRouter([])] }).compileComponents();
    const fixture = TestBed.createComponent(AccessDenied);
    await fixture.whenStable();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.textContent).toContain('Você não tem permissão para acessar esta página');
    expect(element.querySelector('a[href="/"]')).not.toBeNull();
  });
});
