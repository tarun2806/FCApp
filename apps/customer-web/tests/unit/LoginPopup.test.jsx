import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import LoginPopup from '../../src/components/LoginPopup.jsx';
import { LoginModalProvider, useLoginModal } from '../../src/lib/loginModal.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { AuthProvider } from '../../src/lib/auth.jsx';
import { resetSessionGate, setAccessToken } from '../../src/lib/api.js';

const json = (data, status = 200) =>
  Promise.resolve(new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } }));

function Harness({ route = '/' }) {
  return (
    <MemoryRouter initialEntries={[route]}>
      <ToastProvider>
        <AuthProvider>
          <LoginModalProvider>
            <LoginPopup />
            <OpenButton />
          </LoginModalProvider>
        </AuthProvider>
      </ToastProvider>
    </MemoryRouter>
  );
}

function OpenButton() {
  const { openLogin } = useLoginModal();
  return <button onClick={openLogin}>open-login-test</button>;
}

afterEach(cleanup);

const fetchMock = vi.fn();

beforeEach(() => {
  fetchMock.mockReset();
  sessionStorage.clear();
  setAccessToken(null);
  resetSessionGate();
  vi.stubGlobal('fetch', fetchMock);
  fetchMock.mockImplementation((url) => {
    const u = String(url);
    if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
    if (u.includes('/auth/otp/request')) return json({ expiresInSeconds: 300 });
    if (u.includes('/auth/otp/verify')) {
      return json({ accessToken: 'tok', user: { id: 1, userType: 'CUSTOMER', phone: '+919800000001', fullName: 'Asha' } });
    }
    return json({});
  });
});

async function openPopup() {
  render(<Harness />);
  // auto-prompt fires on '/' for guests once auth is ready
  return screen.findByRole('dialog', { name: /sign in/i });
}

describe('LoginPopup', () => {
  it('auto-opens on homepage for guests and closes via close button', async () => {
    const dialog = await openPopup();
    expect(dialog).toBeTruthy();
    expect(screen.getByText(/Freshness Delivered to Your Doorstep/i)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /close sign in/i }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('does not auto-open when sessionStorage flag is set', async () => {
    sessionStorage.setItem('f2c.loginPrompted', '1');
    render(<Harness />);
    // give auth refresh a tick
    await waitFor(() => expect(fetchMock).toHaveBeenCalled());
    expect(screen.queryByRole('dialog')).toBeNull();
    fireEvent.click(screen.getByText('open-login-test'));
    expect(await screen.findByRole('dialog')).toBeTruthy();
  });

  it('rejects invalid phone numbers and disables Continue', async () => {
    await openPopup();
    const input = screen.getByPlaceholderText(/98765/);
    const btn = screen.getByRole('button', { name: /continue/i });
    expect(btn.disabled).toBe(true);
    fireEvent.change(input, { target: { value: '12345' } });
    expect(btn.disabled).toBe(true);
    fireEvent.blur(input);
    expect(await screen.findByText(/valid 10-digit/i)).toBeTruthy();
    fireEvent.click(btn);
    expect(fetchMock.mock.calls.some(([u]) => String(u).includes('otp/request'))).toBe(false);
  });

  it('sends E.164 phone to otp/request and advances to OTP step', async () => {
    await openPopup();
    fireEvent.change(screen.getByPlaceholderText(/98765/), { target: { value: '9876500001' } });
    fireEvent.click(screen.getByRole('button', { name: /continue/i }));
    expect(await screen.findByText(/Enter the OTP/i)).toBeTruthy();
    const req = fetchMock.mock.calls.find(([u]) => String(u).includes('/auth/otp/request'));
    expect(req).toBeTruthy();
    const body = JSON.parse(req[1].body);
    expect(body.phone).toBe('+919876500001');
    expect(body.channel).toBe('SMS');
  });

  it('verifies OTP and closes popup on success', async () => {
    await openPopup();
    fireEvent.change(screen.getByPlaceholderText(/98765/), { target: { value: '9876500001' } });
    fireEvent.click(screen.getByRole('button', { name: /continue/i }));
    const otpInput = await screen.findByPlaceholderText('••••••');
    fireEvent.change(otpInput, { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /verify/i }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    const verify = fetchMock.mock.calls.find(([u]) => String(u).includes('/auth/otp/verify'));
    expect(JSON.parse(verify[1].body)).toMatchObject({ phone: '+919876500001', code: '123456' });
  });

  it('asks new users without a name for primary details after OTP verification', async () => {
    fetchMock.mockImplementation((url, opts) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/auth/otp/request')) return json({ expiresInSeconds: 300 });
      if (u.includes('/auth/otp/verify')) {
        return json({ accessToken: 'tok', user: { id: 2, userType: 'CUSTOMER', phone: '+919876500001' } });
      }
      if (u.includes('/users/me') && opts?.method === 'PATCH') {
        return json({ id: 2, userType: 'CUSTOMER', phone: '+919876500001', fullName: 'Karthik Rao' });
      }
      if (u.includes('/users/me')) {
        return json({ id: 2, userType: 'CUSTOMER', phone: '+919876500001', fullName: 'Karthik Rao' });
      }
      return json({});
    });
    await openPopup();
    fireEvent.change(screen.getByPlaceholderText(/98765/), { target: { value: '9876500001' } });
    fireEvent.click(screen.getByRole('button', { name: /continue/i }));
    const otpInput = await screen.findByPlaceholderText('••••••');
    fireEvent.change(otpInput, { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /verify/i }));
    const nameInput = await screen.findByPlaceholderText(/enter your full name/i);
    fireEvent.change(nameInput, { target: { value: 'Karthik Rao' } });
    fireEvent.click(screen.getByRole('button', { name: /save & continue/i }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    const patch = fetchMock.mock.calls.find(([u, o]) => String(u).includes('/users/me') && o?.method === 'PATCH');
    expect(JSON.parse(patch[1].body)).toEqual({ fullName: 'Karthik Rao' });
  });

  it('shows API error on OTP request failure', async () => {
    fetchMock.mockImplementation((url) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) return json({ message: 'no session' }, 401);
      if (u.includes('/auth/otp/request')) return json({ message: 'Too many OTP requests' }, 429);
      return json({});
    });
    await openPopup();
    fireEvent.change(screen.getByPlaceholderText(/98765/), { target: { value: '9876500001' } });
    fireEvent.click(screen.getByRole('button', { name: /continue/i }));
    expect(await screen.findByText(/too many otp requests/i)).toBeTruthy();
  });

  it('Escape key closes the popup', async () => {
    await openPopup();
    fireEvent.keyDown(document, { key: 'Escape' });
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });
});
