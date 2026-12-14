import test from 'node:test';
import assert from 'node:assert/strict';

import { buildHighlightRows } from '../productHighlights.js';

test('buildHighlightRows maps highlights and omits empty values', () => {
  const rows = buildHighlightRows({
    productType: 'Fresh Fruit',
    dietaryPreference: 'Vegan',
    highlights: {
      goodFor: 'Daily snacking',
      topNutrients: 'Vitamin C',
      freshness: 'Harvested daily',
      emptyField: '   ',
      nullField: null,
    },
  });

  assert.deepEqual(rows, [
    { label: 'Product Type', value: 'Fresh Fruit' },
    { label: 'Dietary Preference', value: 'Vegan' },
    { label: 'Good For', value: 'Daily snacking' },
    { label: 'Top Nutrients', value: 'Vitamin C' },
    { label: 'Freshness', value: 'Harvested daily' },
  ]);
});

test('buildHighlightRows deduplicates against existing key-detail labels', () => {
  const rows = buildHighlightRows(
    {
      productType: 'Organic Greens',
      highlights: {
        productType: 'Duplicate',
        variety: 'Baby Spinach',
      },
    },
    ['Product Type']
  );

  assert.deepEqual(rows, [{ label: 'Variety', value: 'Baby Spinach' }]);
});

test('buildHighlightRows returns empty array for null product', () => {
  assert.deepEqual(buildHighlightRows(null), []);
});
