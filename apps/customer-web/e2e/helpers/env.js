/** Shared E2E environment — backend under test + seeded admin credentials. */
export const API = process.env.E2E_API_URL || 'http://localhost:18081/api/v1';
export const BASE_URL = process.env.E2E_BASE_URL || 'http://localhost:5199';
export const ADMIN_EMAIL = process.env.F2C_ADMIN_EMAIL || 'admin@farmers2customers.local';
export const ADMIN_PASSWORD = process.env.F2C_ADMIN_PASSWORD || 'admin-password';
