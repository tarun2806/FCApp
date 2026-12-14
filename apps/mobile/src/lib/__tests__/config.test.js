const test = require('node:test');
const assert = require('node:assert/strict');

const { resolveApiBaseUrl } = require('../../constants/config.js');

test('dev build defaults to localhost:8082 when env unset', () => {
  assert.equal(resolveApiBaseUrl('', { dev: true }), 'http://localhost:8082/api/v1');
  assert.equal(resolveApiBaseUrl(undefined, { dev: true }), 'http://localhost:8082/api/v1');
});

test('explicit env URL is used and trailing slashes trimmed', () => {
  assert.equal(
    resolveApiBaseUrl('http://10.0.2.2:8082/api/v1/', { dev: true }),
    'http://10.0.2.2:8082/api/v1');
});

test('production build requires an explicit URL', () => {
  assert.throws(() => resolveApiBaseUrl('', { dev: false }), /required for production/);
});

test('production build rejects local/dev hosts', () => {
  for (const u of ['http://localhost:8082/api/v1', 'http://10.0.2.2:8082/api/v1', 'http://192.168.1.5:8082/api/v1']) {
    assert.throws(() => resolveApiBaseUrl(u, { dev: false }), /local\/dev host/);
  }
});

test('production build accepts a real https host', () => {
  assert.equal(resolveApiBaseUrl('https://api.f2c.example.com/api/v1', { dev: false }),
    'https://api.f2c.example.com/api/v1');
});

test('production build rejects non-https remote URLs', () => {
  assert.throws(() => resolveApiBaseUrl('http://api.farmers2customers.net/api/v1', { dev: false }), /must use HTTPS/);
});

test('invalid URL strings throw', () => {
  assert.throws(() => resolveApiBaseUrl('not a url', { dev: true }), /not a valid URL/);
});
