import { describe, expect, it } from 'vitest';

import { dedupeAddresses } from '../../src/lib/addresses.js';

const addr = (over = {}) => ({
  id: 1, label: 'Home', line1: '77 Dedup Lane', line2: null, area: 'Koramangala',
  city: 'Bengaluru', pincode: '560034', isDefault: true, ...over,
});

describe('dedupeAddresses', () => {
  it('returns distinct addresses unchanged', () => {
    const list = [addr({ id: 1 }), addr({ id: 2, line1: '78 Other St' })];
    expect(dedupeAddresses(list)).toHaveLength(2);
  });

  it('collapses identical legacy duplicates, keeping the first', () => {
    const list = [addr({ id: 31 }), addr({ id: 32 }), addr({ id: 33 })];
    const out = dedupeAddresses(list);
    expect(out).toHaveLength(1);
    expect(out[0].id).toBe(31);
  });

  it('treats formatting variants as the same address', () => {
    const list = [
      addr({ id: 1, line1: '77 Dedup Lane', area: 'Koramangala' }),
      addr({ id: 2, line1: '  77   dedup  lane ', area: 'KORAMANGALA' }),
    ];
    expect(dedupeAddresses(list)).toHaveLength(1);
  });

  it('keeps same-pincode addresses with different streets', () => {
    const list = [
      addr({ id: 1, line1: '12 Main Road' }),
      addr({ id: 2, line1: '45 Church Street' }),
    ];
    expect(dedupeAddresses(list)).toHaveLength(2);
  });

  it('handles null/empty input', () => {
    expect(dedupeAddresses(null)).toEqual([]);
    expect(dedupeAddresses([])).toEqual([]);
  });
});
