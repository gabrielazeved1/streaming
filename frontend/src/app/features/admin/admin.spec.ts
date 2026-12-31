import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Admin } from './admin';

describe('Admin', () => {
  it('says the area is under construction and links back home', async () => {
    await TestBed.configureTestingModule({ imports: [Admin], providers: [provideRouter([])] }).compileComponents();
    const fixture = TestBed.createComponent(Admin);
    await fixture.whenStable();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.textContent).toContain('Área administrativa — em construção');
    expect(element.querySelector('a[href="/"]')).not.toBeNull();
  });
});
