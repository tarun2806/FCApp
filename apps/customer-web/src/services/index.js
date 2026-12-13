import { api, newIdempotencyKey } from '../lib/api.js';

/** Domain-organized API service layer for customer-web. */
export const authApi = {
  requestOtp: (destination) => api('/auth/otp/request', { method: 'POST', body: { destination }, auth: false }),
  verifyOtp: (destination, code) => api('/auth/otp/verify', { method: 'POST', body: { destination, code }, auth: false }),
  logout: () => api('/auth/logout', { method: 'POST', body: {}, auth: false }),
};

export const catalogApi = {
  categories: () => api('/categories', { auth: false }),
  products: (storeId, params) => api(`/stores/${storeId}/products`, { params, auth: false }),
  productDetail: (slug, storeId) => api(`/products/${slug}`, { params: { storeId }, auth: false }),
  relatedProducts: (productId, storeId) => api(`/products/${productId}/related`, { params: { storeId }, auth: false }),
};

export const locationApi = {
  discover: (body) => api('/store-discovery', { method: 'POST', body, auth: false }),
  addresses: () => api('/addresses'),
  createAddress: (body) => api('/addresses', { method: 'POST', body }),
  updateAddress: (id, body) => api(`/addresses/${id}`, { method: 'PUT', body }),
  deleteAddress: (id) => api(`/addresses/${id}`, { method: 'DELETE' }),
  setDefaultAddress: (id) => api(`/addresses/${id}/default`, { method: 'POST', body: {} }),
};

export const checkoutApi = {
  quote: (body) => api('/checkout/quote', { method: 'POST', body }),
  placeOrder: (body, idemKey = newIdempotencyKey()) => api('/checkout/place', { method: 'POST', body, idemKey }),
};

export const ordersApi = {
  list: (params) => api('/orders', { params }),
  detail: (orderId) => api(`/orders/${orderId}`),
  cancel: (orderId, reason) => api(`/orders/${orderId}/cancel`, { method: 'POST', body: { reason } }),
};

export const accountApi = {
  profile: () => api('/users/me'),
  updateProfile: (body) => api('/users/me', { method: 'PATCH', body }),
  notificationPrefs: () => api('/users/me/notification-preferences'),
  updateNotificationPrefs: (body) => api('/users/me/notification-preferences', { method: 'PATCH', body }),
  notifications: (params) => api('/notifications', { params }),
  markNotificationRead: (id) => api(`/notifications/${id}/read`, { method: 'POST', body: {} }),
  wishlist: () => api('/wishlist'),
  removeWishlist: (productId) => api(`/wishlist/items/${productId}`, { method: 'DELETE' }),
};

export const supportApi = {
  tickets: (params) => api('/support/tickets', { params }),
  ticketDetail: (id) => api(`/support/tickets/${id}`),
  createTicket: (body) => api('/support/tickets', { method: 'POST', body }),
  replyTicket: (id, body) => api(`/support/tickets/${id}/messages`, { method: 'POST', body }),
};
