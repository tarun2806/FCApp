export const CATEGORY_LOGOS = {
  fruits: '/categories/fruits.png',
  vegetables: '/categories/vegetables.png',
  'leafy-vegetables': '/categories/leafy-vegetables.png',
  flowers: '/categories/flowers.png',
  sprouts: '/categories/sprouts.png',
  'dairy-products': '/categories/dairy-products.png',
  'masala-items': '/categories/masala-items.png',
};

export const CATEGORY_FALLBACK = {
  fruits: '🍎',
  vegetables: '🥦',
  'leafy-vegetables': '🥬',
  flowers: '🌸',
  sprouts: '🌱',
  'dairy-products': '🥛',
  'masala-items': '🧂',
};

export function getCategoryLogo(category) {
  if (!category) return null;
  return CATEGORY_LOGOS[category.slug] || category.imageUrl || null;
}
