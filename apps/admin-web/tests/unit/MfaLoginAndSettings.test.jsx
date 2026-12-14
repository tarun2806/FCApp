import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';

import LoginPage from '../../src/pages/LoginPage.jsx';

const mocks = vi.hoisted(() => ({
  staffLogin: vi.fn(),
  verifyStaffMfa: vi.fn(),
  completeMfaSession: vi.fn(),
  api: vi.fn(),
  toastError: vi.fn(),
  navigate: vi.fn(),
}));

vi.mock('../../src/lib/auth.jsx', () => ({
  useAuth: () => ({
    staffLogin: mocks.staffLogin,
    verifyStaffMfa: mocks.verifyStaffMfa,
    completeMfaSession: mocks.completeMfaSession,
    isAuthed: false,
    ready: true,
  }),
}));

vi.mock('../../src/lib/api.js', () => ({
  api: (...args) => mocks.api(...args),
}));

vi.mock('../../src/lib/toast.jsx', () => ({
  useToast: () => ({ error: mocks.toastError, toast: vi.fn() }),
}));

vi.mock('react-router-dom', async (orig) => {
  const actual = await orig();
  return { ...actual, useNavigate: () => mocks.navigate };
});

describe('Admin LoginPage MFA challenge & enrollment flows', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
  });

  it('transitions from password to MFA challenge and supports recovery code toggle', async () => {
    mocks.staffLogin.mockResolvedValue({ mfaRequired: true, challengeToken: 'chal-1', expiresIn: 300 });
    mocks.verifyStaffMfa.mockResolvedValue({ id: 1, roles: ['SUPER_ADMIN'] });

    render(<MemoryRouter><LoginPage /></MemoryRouter>);

    fireEvent.change(screen.getByLabelText(/Email/i), { target: { value: 'admin@f2c.local' } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'Passw0rd!' } });
    fireEvent.click(screen.getByRole('button', { name: /Sign in/i }));

    await waitFor(() => expect(screen.getByText(/6-digit code from your authenticator app/i)).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: /Use a recovery code/i }));
    fireEvent.change(screen.getByLabelText(/Recovery code/i), { target: { value: 'ABCDE-12345' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & sign in/i }));

    await waitFor(() => {
      expect(mocks.verifyStaffMfa).toHaveBeenCalledWith('chal-1', { recoveryCode: 'ABCDE-12345' });
      expect(mocks.navigate).toHaveBeenCalledWith('/', { replace: true });
    });
  });

  it('handles mandatory MFA enrollment bootstrap and displays recovery codes before continuing', async () => {
    mocks.staffLogin.mockResolvedValue({ mfaEnrollmentRequired: true, mfaEnrollmentToken: 'boot-jwt', expiresIn: 300 });
    mocks.api
      .mockResolvedValueOnce({ secret: 'JBSWY3DPEHPK3PXP', otpauthUri: 'otpauth://totp/F2C:admin' })
      .mockResolvedValueOnce({
        mfaEnabled: true,
        recoveryCodes: ['CODE1-11111', 'CODE2-22222'],
        accessToken: 'full-jwt',
        user: { id: 1, roles: ['SUPER_ADMIN'] },
      });

    render(<MemoryRouter><LoginPage /></MemoryRouter>);

    fireEvent.change(screen.getByLabelText(/Email/i), { target: { value: 'admin@f2c.local' } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'Passw0rd!' } });
    fireEvent.click(screen.getByRole('button', { name: /Sign in/i }));

    await waitFor(() => expect(screen.getByText('JBSWY3DPEHPK3PXP')).toBeTruthy());

    fireEvent.change(screen.getByLabelText(/Authenticator code/i), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Confirm & enable MFA/i }));

    await waitFor(() => expect(screen.getByText('CODE1-11111')).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: /I saved my codes/i }));
    expect(mocks.completeMfaSession).toHaveBeenCalled();
    expect(mocks.navigate).toHaveBeenCalledWith('/', { replace: true });
  });
});
