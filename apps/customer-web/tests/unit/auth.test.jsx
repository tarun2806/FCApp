import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { AuthProvider, useAuth } from '../../src/lib/auth.jsx';
import { api, isRefreshRateLimited, isRefreshTransient, refreshSession, resetSessionGate, setAccessToken, setSessionExpiredHandler } from '../../src/lib/api.js';

vi.mock('../../src/lib/api.js', () => ({
  api: vi.fn(),
  isRefreshRateLimited: vi.fn(() => false),
  isRefreshTransient: vi.fn(() => false),
  refreshSession: vi.fn(),
  resetSessionGate: vi.fn(),
  setAccessToken: vi.fn(),
  setSessionExpiredHandler: vi.fn(),
}));

function Probe() {
  const { user, ready, isAuthed, unavailable } = useAuth();
  if (!ready) return <div>loading</div>;
  if (unavailable && !isAuthed) return <div data-testid="state">unavailable</div>;
  return <div data-testid="state">{isAuthed ? `authed:${user.userType}` : 'guest'}</div>;
}

const customerSession = {
  accessToken: 'at', expiresIn: 900,
  user: { id: 7, userType: 'CUSTOMER', fullName: 'Test Customer' },
};
const staffSession = {
  accessToken: 'at', expiresIn: 900,
  user: { id: 8, userType: 'STAFF', fullName: 'Admin' },
};

const stateText = async () => (await screen.findByTestId('state')).textContent;

describe('AuthProvider session restore', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    isRefreshRateLimited.mockReturnValue(false);
    isRefreshTransient.mockReturnValue(false);
    refreshSession.mockResolvedValue(null);
  });
  afterEach(cleanup);

  it('restores a CUSTOMER session from the refresh cookie', async () => {
    refreshSession.mockResolvedValue(customerSession);
    render(<AuthProvider><Probe /></AuthProvider>);
    expect(await stateText()).toBe('authed:CUSTOMER');
    expect(setAccessToken).toHaveBeenCalledWith('at');
    expect(resetSessionGate).toHaveBeenCalled();
  });

  it('rejects a STAFF profile — shared cookie must not grant customer auth', async () => {
    refreshSession.mockResolvedValue(staffSession);
    render(<AuthProvider><Probe /></AuthProvider>);
    expect(await stateText()).toBe('guest');
    expect(setAccessToken).toHaveBeenCalledWith(null);
  });

  it('retries transient restore failures with backoff until the backend recovers', async () => {
    isRefreshTransient.mockReturnValue(true);
    refreshSession
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce(null)
      .mockResolvedValue(customerSession);
    render(<AuthProvider><Probe /></AuthProvider>);
    await waitFor(() => expect(screen.getByTestId('state').textContent).toBe('authed:CUSTOMER'), { timeout: 6000 });
    expect(refreshSession).toHaveBeenCalledTimes(3);
  }, 10000);

  it('treats rate-limit cooldown at boot as transient → recovery state, not guest', async () => {
    isRefreshRateLimited.mockReturnValue(true);
    isRefreshTransient.mockReturnValue(false);
    refreshSession.mockResolvedValue(null);
    render(<AuthProvider><Probe /></AuthProvider>);
    // 429 cooldown counts as transient → bounded retries, then `unavailable`
    // (recovery screen with Retry) — never a false "signed out" state. The
    // refresh cookie is untouched, so Retry can still recover the session.
    await waitFor(() => expect(screen.getByTestId('state').textContent).toBe('unavailable'), { timeout: 8000 });
    expect(refreshSession).toHaveBeenCalledTimes(4);
  }, 12000);

  it('exhausted transient failures surface unavailable, not guest', async () => {
    isRefreshTransient.mockReturnValue(true);
    refreshSession.mockResolvedValue(null);
    render(<AuthProvider><Probe /></AuthProvider>);
    await waitFor(() => expect(screen.getByTestId('state').textContent).toBe('unavailable'), { timeout: 8000 });
    expect(refreshSession).toHaveBeenCalledTimes(4);
  }, 12000);

  it('retrySession restores the session from the recovery state', async () => {
    isRefreshTransient.mockReturnValue(true);
    refreshSession.mockResolvedValue(null);
    let ctx;
    function Capture() { ctx = useAuth(); return null; }
    render(<AuthProvider><Capture /></AuthProvider>);
    await waitFor(() => expect(ctx.ready).toBe(true), { timeout: 8000 });
    expect(ctx.unavailable).toBe(true);
    expect(ctx.isAuthed).toBe(false);
    // Backend recovers — first retry attempt succeeds immediately.
    refreshSession.mockResolvedValue(customerSession);
    await ctx.retrySession();
    await waitFor(() => expect(ctx.isAuthed).toBe(true));
    expect(ctx.unavailable).toBe(false);
    expect(ctx.user.userType).toBe('CUSTOMER');
  }, 12000);

  it('retrySession falls back to guest on definitive rejection', async () => {
    isRefreshTransient.mockReturnValue(true);
    refreshSession.mockResolvedValue(null);
    let ctx;
    function Capture() { ctx = useAuth(); return null; }
    render(<AuthProvider><Capture /></AuthProvider>);
    await waitFor(() => expect(ctx.ready).toBe(true), { timeout: 8000 });
    expect(ctx.unavailable).toBe(true);
    // Retry hits a definitive rejection — transient flag now false.
    isRefreshTransient.mockReturnValue(false);
    await ctx.retrySession();
    await waitFor(() => expect(ctx.unavailable).toBe(false));
    expect(ctx.isAuthed).toBe(false);
  }, 12000);

  it('resolves to guest on definitive rejection without extra retries', async () => {
    refreshSession.mockResolvedValue(null);
    render(<AuthProvider><Probe /></AuthProvider>);
    expect(await stateText()).toBe('guest');
    expect(refreshSession).toHaveBeenCalledTimes(1);
  });

  it('loginWithOtp applies a CUSTOMER session', async () => {
    api.mockResolvedValue(customerSession);
    let ctx;
    function Capture() { ctx = useAuth(); return null; }
    render(<AuthProvider><Capture /></AuthProvider>);
    await waitFor(() => expect(ctx.ready).toBe(true));
    await ctx.loginWithOtp('+919999900011', '123456');
    await waitFor(() => expect(ctx.isAuthed).toBe(true));
    expect(ctx.user.userType).toBe('CUSTOMER');
    expect(api).toHaveBeenCalledWith('/auth/otp/verify', expect.objectContaining({ method: 'POST' }));
  });

  it('logout clears the session', async () => {
    refreshSession.mockResolvedValue(customerSession);
    api.mockResolvedValue(null);
    let ctx;
    function Capture() { ctx = useAuth(); return null; }
    render(<AuthProvider><Capture /></AuthProvider>);
    await waitFor(() => expect(ctx.isAuthed).toBe(true));
    await ctx.logout();
    await waitFor(() => expect(ctx.isAuthed).toBe(false));
    expect(setAccessToken).toHaveBeenCalledWith(null);
  });
});
