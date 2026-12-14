export const HIGHLIGHT_LABELS = {
  productType: 'Product Type',
  variety: 'Variety',
  dietaryPreference: 'Dietary Preference',
  originCountry: 'Country of Origin',
  seasonality: 'Seasonality',
  goodFor: 'Good For',
  topNutrients: 'Top Nutrients',
  keyFeatures: 'Key Features',
  packagingType: 'Packaging',
  storageType: 'Storage',
  freshness: 'Freshness',
  usage: 'Usage',
};

/**
 * Builds deduplicated product highlight rows matching customer-web's ProductHighlights.
 * Omits empty/null entries and avoids repeating keys already shown in Key Details.
 */
export function buildHighlightRows(product, existingLabels = []) {
  if (!product) return [];
  const seen = new Set(existingLabels.map((l) => String(l).toLowerCase()));
  const rows = [];
  const push = (label, value) => {
    if (value == null) return;
    const text = String(value).trim();
    if (!text) return;
    const key = label.toLowerCase();
    if (seen.has(key)) return;
    seen.add(key);
    rows.push({ label, value: text });
  };

  push('Product Type', product.productType || product.category?.name);
  push('Dietary Preference', product.dietaryPreference);
  push('Origin', product.originCountry);
  push('Storage', product.storageType);

  if (product.highlights && typeof product.highlights === 'object' && !Array.isArray(product.highlights)) {
    for (const [k, v] of Object.entries(product.highlights)) {
      const label = HIGHLIGHT_LABELS[k]
        || k.replace(/([A-Z])/g, ' $1').replace(/^./, (c) => c.toUpperCase());
      push(label, v);
    }
  }

  return rows;
}
