import { formatDuration } from './format-duration';

describe('formatDuration', () => {
  it.each([
    [600, '10 min'],
    [5400, '1 h 30 min'],
    [7200, '2 h'],
    [29, '1 min'],
    [5370, '1 h 30 min'],
  ])('formats %i seconds as "%s"', (seconds, expected) => {
    expect(formatDuration(seconds)).toBe(expected);
  });

  it('returns null when the duration is unknown', () => {
    expect(formatDuration(null)).toBeNull();
  });
});
