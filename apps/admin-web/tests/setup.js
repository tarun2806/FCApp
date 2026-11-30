// Test-env shims for jsdom/Node realm mismatches (Node 22.4+/25).
//
// 1) Node exposes a broken global `localStorage`; jsdom's may be absent for
//    opaque origins — guarantee a working Storage for both names.
function storageShim() {
  const m = new Map();
  return {
    getItem: (k) => (m.has(String(k)) ? m.get(String(k)) : null),
    setItem: (k, v) => m.set(String(k), String(v)),
    removeItem: (k) => m.delete(String(k)),
    clear: () => m.clear(),
    key: (i) => [...m.keys()][i] ?? null,
    get length() { return m.size; },
  };
}

function ensureStorage(name) {
  const w = typeof window !== 'undefined' ? window[name] : null;
  const ok = w && typeof w.getItem === 'function';
  Object.defineProperty(globalThis, name, {
    value: ok ? w : storageShim(),
    configurable: true,
    writable: true,
  });
}
ensureStorage('localStorage');
ensureStorage('sessionStorage');

// 2) React Router's data router builds `new Request(url, { signal })` for
//    internal navigation. In jsdom env the global `Request` is undici's, which
//    rejects jsdom-realm AbortSignals. Router requests are intercepted in
//    memory (never hit the network), so a minimal Request stand-in is enough.
if (typeof window !== 'undefined' && typeof Request === 'function') {
  class TestRequest {
    constructor(input, init = {}) {
      this.url = typeof input === 'string' ? input : input.url;
      this.method = (init.method || 'GET').toUpperCase();
      this.headers = new Headers(init.headers || {});
      this.body = init.body ?? null;
      this.signal = init.signal ?? null;
      this.credentials = init.credentials;
      this.redirect = init.redirect;
    }
    async text() { return typeof this.body === 'string' ? this.body : this.body == null ? '' : String(this.body); }
    async json() { return JSON.parse(await this.text()); }
    clone() { return new TestRequest(this.url, { method: this.method, headers: this.headers, body: this.body, signal: this.signal }); }
  }
  Object.defineProperty(globalThis, 'Request', { value: TestRequest, configurable: true, writable: true });
}
