import { safeRedirect } from './safe-redirect';

describe('safeRedirect', () => {
  it('keeps an internal path', () => {
    expect(safeRedirect('/admin')).toBe('/admin');
    expect(safeRedirect('/admin?aba=1')).toBe('/admin?aba=1');
  });

  it.each(['//evil.com', '/\\evil.com', 'https://evil.com', 'admin', '', null, undefined])(
    'falls back to the home page for %s',
    (value) => {
      expect(safeRedirect(value)).toBe('/');
    },
  );
});
