import { describe, expect, it } from 'vitest';
import { currentLyricIndex, finiteUnit } from './protocol';

 describe('AURA visualiser protocol', () => {
  it('selects the current timed lyric and handles a lead-in', () => {
    const lines = [{ startMs: 1000, text: 'one' }, { startMs: 2500, text: 'two' }];
    expect(currentLyricIndex(lines, 0)).toBe(-1);
    expect(currentLyricIndex(lines, 1200)).toBe(0);
    expect(currentLyricIndex(lines, 3000)).toBe(1);
  });

  it('clamps measurements and rejects non-finite values', () => {
    expect(finiteUnit(0.4)).toBe(0.4);
    expect(finiteUnit(4)).toBe(1);
    expect(finiteUnit(Number.NaN)).toBe(0);
  });
});
