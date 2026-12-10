import { describe, expect, it } from 'vitest';

import { joinAddr } from '../../src/lib/format.js';

describe('joinAddr', () => {
  it('joins present parts with a single comma+space', () => {
    expect(joinAddr(['12 Main Rd', 'HSR Layout', 'Bengaluru', '560102']))
      .toBe('12 Main Rd, HSR Layout, Bengaluru, 560102');
  });

  it('drops empty/null/undefined parts without artifacts', () => {
    expect(joinAddr(['12 Main Rd', null, '', undefined, '560102']))
      .toBe('12 Main Rd, 560102');
  });

  it('strips trailing commas in stored data (legacy rows)', () => {
    expect(joinAddr(['5th Cross, ', 'opposite HSR Trinity,', 'HSR Layout']))
      .toBe('5th Cross, opposite HSR Trinity, HSR Layout');
  });

  it('returns an empty string when nothing is present', () => {
    expect(joinAddr([null, '', '  '])).toBe('');
  });
});
