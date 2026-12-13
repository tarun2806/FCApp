import { api, apiUpload, downloadAdminCsv, newIdempotencyKey } from '../lib/api.js';

/** Domain-organized API service layer for admin-web. */
export const adminAnalyticsApi = {
  sales: (params) => api('/admin/analytics/sales', { params }),
  dailyRevenue: (params) => api('/admin/analytics/daily-revenue', { params }),
  orders: (params) => api('/admin/analytics/orders', { params }),
  inventory: (params) => api('/admin/analytics/inventory', { params }),
  notificationsSummary: (storeId) => api('/admin/notifications/summary', { params: { storeId: storeId ?? undefined } }),
};

export const adminOrdersApi = {
  listAll: (params) => api('/admin/orders', { params }),
  listByStore: (storeId, params) => api(`/admin/stores/${storeId}/orders`, { params }),
  detail: (storeId, orderId) => api(`/admin/stores/${storeId}/orders/${orderId}`),
  transition: (storeId, orderId, body) => api(`/admin/stores/${storeId}/orders/${orderId}/status`, { method: 'POST', body }),
  reject: (storeId, orderId, reason) => api(`/admin/stores/${storeId}/orders/${orderId}/reject`, { method: 'POST', body: { reason } }),
  exportCsv: (params) => downloadAdminCsv('/admin/exports/orders.csv', 'orders.csv', params),
};

export const adminCatalogApi = {
  products: (params) => api('/admin/products', { params }),
  productDetail: (id) => api(`/admin/products/${id}`),
  createProduct: (body) => api('/admin/products', { method: 'POST', body }),
  updateProduct: (id, body) => api(`/admin/products/${id}`, { method: 'PUT', body }),
  uploadProductImage: (id, formData) => apiUpload(`/admin/products/${id}/images`, formData),
  exportProductsCsv: () => downloadAdminCsv('/admin/exports/products.csv', 'products.csv'),
  categories: (all = true) => api('/admin/categories', { params: { all } }),
};

export const adminInventoryApi = {
  list: (storeId, params) => api(`/admin/stores/${storeId}/inventory`, { params }),
  adjust: (storeId, inventoryId, body) => api(`/admin/stores/${storeId}/inventory/${inventoryId}/adjustments`, { method: 'POST', body }),
  movements: (storeId, params) => api(`/admin/stores/${storeId}/stock-movements`, { params }),
  exportCsv: (storeId) => downloadAdminCsv('/admin/exports/inventory.csv', `inventory-store-${storeId}.csv`, { storeId }),
};

export const adminCustomersApi = {
  list: (params) => api('/admin/customers', { params }),
  detail: (userId) => api(`/admin/customers/${userId}`),
  updateStatus: (userId, status) => api(`/admin/customers/${userId}/status`, { method: 'PUT', body: { status } }),
};

export const adminPaymentsApi = {
  payments: (params) => api('/admin/payments', { params }),
  transactions: (paymentId) => api(`/admin/payments/${paymentId}/transactions`),
  refunds: (params) => api('/admin/refunds', { params }),
  initiateRefund: (orderId, body) => api(`/admin/orders/${orderId}/refunds`, { method: 'POST', body, idemKey: newIdempotencyKey() }),
  codReconciliation: (params) => api('/admin/reconciliation/cod', { params }),
};
