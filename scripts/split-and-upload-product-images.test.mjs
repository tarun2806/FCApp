import assert from 'node:assert/strict';
import test from 'node:test';
import { buildProductIndex, resolveProduct } from './split-and-upload-product-images.mjs';

const PRODUCTS = [
  { id: 586, sku: 'VEG-031', slug: 'broccoli', name: 'Broccoli' },
  { id: 647, sku: 'VEG-041', slug: 'broccoli-2', name: 'Broccoli' },
  { id: 576, sku: 'VEG-021', slug: 'coconut-veg', name: 'Coconut' },
  { id: 622, sku: 'FRU-019', slug: 'coconut-fruit', name: 'Coconut' },
  { id: 542, sku: 'FRU-011', slug: 'mosambi', name: 'Mosambi' },
];

test('rejects ambiguous duplicate product names instead of picking the first row', () => {
  const index = buildProductIndex(PRODUCTS);
  const res = resolveProduct('Broccoli', index);
  assert.equal(res.status, 'AMBIGUOUS');
  assert.equal(res.product, null);
  assert.equal(res.candidates.length, 2);
});

test('disambiguates by explicit SKU, slug, or ID, and preferSkuPrefix', () => {
  const index = buildProductIndex(PRODUCTS);

  assert.equal(resolveProduct('VEG-041', index).product.id, 647);
  assert.equal(resolveProduct('#586', index).product.id, 586);
  assert.equal(resolveProduct('broccoli-2', index).product.id, 647);
  assert.equal(resolveProduct('Coconut', index, 'VEG-').product.id, 576);
  assert.equal(resolveProduct('Mosambi', index).product.id, 542);
  assert.equal(resolveProduct('Nonexistent Item', index).status, 'NONE');
});
