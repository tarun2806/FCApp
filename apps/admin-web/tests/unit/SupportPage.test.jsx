import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';

import SupportPage from '../../src/pages/SupportPage.jsx';
import { ToastProvider } from '../../src/lib/toast.jsx';
import { api } from '../../src/lib/api.js';

vi.mock('../../src/lib/api.js', () => ({ api: vi.fn() }));

const TICKET = {
  id: 7, ticketNumber: 'TKT-2026-000007', subject: 'Real customer issue',
  category: 'ORDER', status: 'OPEN', priority: 'NORMAL',
  lastMessagePreview: 'hello', lastActivityAt: '2026-12-01T10:00:00Z',
  createdAt: '2026-12-01T09:00:00Z', updatedAt: '2026-12-01T10:00:00Z',
};
const DETAIL = {
  ticket: { ...TICKET, resolvedAt: null },
  customer: { id: 42, fullName: 'Real Customer', phone: '+919800000000' },
  store: { id: 1, name: 'HSR Layout' },
  order: null, assignee: null, history: [],
  messages: [{ id: 1, kind: 'MESSAGE', staff: false, body: 'hello', createdAt: '2026-12-01T09:30:00Z' }],
};

function renderPage(initial = '/support') {
  return render(
    <MemoryRouter initialEntries={[initial]}>
      <ToastProvider>
        <Routes>
          <Route path="/support" element={<SupportPage />} />
          <Route path="/support/:id" element={<SupportPage />} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  );
}

async function openTicket() {
  fireEvent.click(await screen.findByText('Real customer issue'));
  await screen.findByText('Ticket details');
}

beforeEach(() => {
  api.mockReset();
  api.mockImplementation((path, opts) => {
    if (path === '/admin/stores') return Promise.resolve([]);
    if (path === '/admin/support/tickets' && !opts?.method) {
      return Promise.resolve({ content: [TICKET], page: { number: 0 } });
    }
    if (path === '/admin/support/tickets/7' && !opts?.method) return Promise.resolve(DETAIL);
    if (path === '/admin/support/tickets/7/messages' && opts?.method === 'POST') {
      return Promise.resolve({ id: 2, kind: 'MESSAGE', staff: true, body: 'staff reply', createdAt: '2026-12-01T11:00:00Z' });
    }
    if (path === '/admin/support/tickets/7/notes' && opts?.method === 'POST') {
      return Promise.resolve({ id: 3, kind: 'INTERNAL_NOTE', staff: true, body: 'check stock', createdAt: '2026-12-01T11:05:00Z' });
    }
    if (path === '/admin/support/tickets/7' && opts?.method === 'PUT') {
      return Promise.resolve({ ...DETAIL.ticket, status: opts.body.status ?? 'OPEN' });
    }
    return Promise.resolve({ content: [], messages: [] });
  });
});
afterEach(cleanup);

test('inbox renders persisted tickets from the API — no demo data', async () => {
  renderPage();
  expect(await screen.findByText('Real customer issue')).toBeTruthy();
  expect(screen.getByText('TKT-2026-000007')).toBeTruthy();
  // suspicious fixture subjects must never appear
  expect(screen.queryByText('B secret')).toBeNull();
  expect(screen.queryByText(/vhgcfhjyg/)).toBeNull();
});

test('empty database shows empty state', async () => {
  api.mockImplementation((path) => {
    if (path === '/admin/stores') return Promise.resolve([]);
    if (path === '/admin/support/tickets') return Promise.resolve({ content: [], page: { number: 0 } });
    return Promise.resolve({});
  });
  renderPage();
  expect(await screen.findByText('No tickets')).toBeTruthy();
});

test('status update succeeds: success toast, no error, details refreshed', async () => {
  renderPage();
  await openTicket();
  const statusSelect = screen.getByLabelText('Status');
  fireEvent.change(statusSelect, { target: { value: 'RESOLVED' } });

  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/support/tickets/7',
    expect.objectContaining({ method: 'PUT', body: { status: 'RESOLVED' } })));
  expect(await screen.findByText('Ticket updated')).toBeTruthy();
  expect(screen.queryByText(/is not a function|went wrong/i)).toBeNull();
});

test('status update API failure shows error toast and no success toast', async () => {
  api.mockImplementation((path, opts) => {
    if (path === '/admin/stores') return Promise.resolve([]);
    if (path === '/admin/support/tickets' && !opts?.method) {
      return Promise.resolve({ content: [TICKET], page: { number: 0 } });
    }
    if (path === '/admin/support/tickets/7' && opts?.method === 'PUT') {
      return Promise.reject(new Error('Forbidden'));
    }
    if (path === '/admin/support/tickets/7' && !opts?.method) return Promise.resolve(DETAIL);
    if (path.startsWith('/admin/support/tickets/7/messages')) return Promise.resolve({ content: [], messages: [] });
    return Promise.resolve({});
  });
  renderPage();
  await openTicket();
  fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'RESOLVED' } });

  expect(await screen.findByText('Forbidden')).toBeTruthy();
  expect(screen.queryByText('Ticket updated')).toBeNull();
});

test('staff reply success shows toast and appends message once', async () => {
  renderPage();
  await openTicket();
  fireEvent.change(screen.getByPlaceholderText('Reply to customer…'), { target: { value: 'We are on it' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send' }));

  expect(await screen.findByText('Reply sent')).toBeTruthy();
  await waitFor(() => expect(screen.getAllByText('staff reply')).toHaveLength(1));
});

test('internal note uses the notes endpoint and shows note toast', async () => {
  renderPage();
  await openTicket();
  fireEvent.click(screen.getByRole('button', { name: 'Note' }));
  fireEvent.change(screen.getByPlaceholderText(/Internal note/), { target: { value: 'check stock' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send' }));

  await waitFor(() => expect(api).toHaveBeenCalledWith('/admin/support/tickets/7/notes',
    expect.objectContaining({ method: 'POST', body: { body: 'check stock' } })));
  expect(await screen.findByText('Internal note added')).toBeTruthy();
});
