export const APP_NAME = import.meta.env.VITE_APP_NAME || 'Farmers2Customers Admin';
export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8082/api/v1').replace(/\/+$/, '');
export const REQUEST_TIMEOUT_MS = Number(import.meta.env.VITE_REQUEST_TIMEOUT_MS) || 15000;
export const IS_TEST_ENV = import.meta.env.MODE === 'test';
