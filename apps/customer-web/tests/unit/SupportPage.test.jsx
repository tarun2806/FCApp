import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import SupportPage from '../../src/pages/SupportPage.jsx';
import { api } from '../../src/lib/api.js';

vi.mock('../../src/lib/api.js', () => ({ api: vi.fn() }));
vi.mock('../../src/lib/auth.jsx', () => ({ useAuth: () => ({ isAuthed: true, ready: true }) }));
vi.mock('../../src/lib/toast.jsx', () => ({
  useToast: () => ({ toast: vi.fn(), error: vi.fn(), info: vi.fn() }),
}));

const ticket = (over = {}) => ({
  id: 7, ticketNumber: 'TKT-2026-000007', subject: 'Missing tomatoes', category: 'MISSING_ITEM',
  status: 'OPEN', priority: 'NORMAL', orderId: 42, storeId: 1, assignedTo: null,
  createdAt: '2026-01-01T10:00:00Z', updatedAt: '2026-01-01T11:00:00Z',
  lastActivityAt: '2026-01-01T11:00:00Z', lastMessagePreview: 'One item was missing', unreadCount: 2,
  ...over,
});

const detail = (over = {}) => ({
  ticket: ticket(over.ticket || {}),
  messages: over.messages || [
    { id: 1, senderId: 9, staff: false, kind: 'MESSAGE', body: 'Hello, item missing', attachmentUrl: null, createdAt: '2026-01-01T10:00:00Z' },
    { id: 2, senderId: 3, staff: true, kind: 'MESSAGE', body: 'Sorry about that', attachmentUrl: null, createdAt: '2026-01-01T10:30:00Z' },
  ],
  history: [], customer: null, order: { id: 42, orderNumber: 'F2C-1' }, store: null, assignee: null,
});

function renderPage() {
  return render(<MemoryRouter><SupportPage /></MemoryRouter>);
}

describe('SupportPage', () => {
  beforeEach(() => { vi.clearAllMocks(); cleanup(); });

  it('lists tickets with status tabs, preview and unread badge', async () => {
    api.mockImplementation((path) => {
      if (path === '/support/tickets') return Promise.resolve({ content: [ticket(), ticket({ id: 8, ticketNumber: 'TKT-2026-000008', status: 'RESOLVED', subject: 'Refund?', unreadCount: 0, lastMessagePreview: 'Refund processed' })] });
      return Promise.resolve({});
    });
    renderPage();
    expect(await screen.findByText('TKT-2026-000007')).toBeTruthy();
    expect(screen.getByText('Missing tomatoes')).toBeTruthy();
    expect(screen.getByText('2 new')).toBeTruthy();
    expect(screen.getByText('One item was missing')).toBeTruthy();
    // filter to Resolved tab
    fireEvent.click(screen.getByRole('button', { name: 'Resolved' }));
    expect(screen.queryByText('Missing tomatoes')).toBeNull();
    expect(screen.getByText('Refund?')).toBeTruthy();
  });

  it('opens a ticket conversation and sends a reply', async () => {
    api.mockImplementation((path, opts) => {
      if (path === '/support/tickets') return Promise.resolve({ content: [ticket()] });
      if (path === '/support/tickets/7') return Promise.resolve(detail());
      if (path === '/support/tickets/7/messages' && opts?.method === 'POST') {
        return Promise.resolve({ id: 3, senderId: 9, staff: false, kind: 'MESSAGE', body: 'Following up', attachmentUrl: null, createdAt: '2026-01-01T12:00:00Z' });
      }
      if (path === '/support/tickets/7/messages') return Promise.resolve([]);
      return Promise.resolve({});
    });
    renderPage();
    fireEvent.click(await screen.findByText('Missing tomatoes'));
    expect(await screen.findByText('Sorry about that')).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText('Write a message…'), { target: { value: 'Following up' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await waitFor(() => expect(api).toHaveBeenCalledWith('/support/tickets/7/messages', expect.objectContaining({ method: 'POST' })));
    const call = api.mock.calls.find(([p, o]) => p === '/support/tickets/7/messages' && o?.method === 'POST');
    expect(call[1].body).toBeInstanceOf(FormData);
    expect(call[1].body.get('body')).toBe('Following up');
  });

  it('shows reopen action on a resolved ticket', async () => {
    api.mockImplementation((path, opts) => {
      if (path === '/support/tickets') return Promise.resolve({ content: [ticket({ status: 'RESOLVED' })] });
      if (path === '/support/tickets/7/reopen' && opts?.method === 'POST') return Promise.resolve(detail({ ticket: { status: 'OPEN' } }));
      if (path === '/support/tickets/7') return Promise.resolve(detail({ ticket: { status: 'RESOLVED' } }));
      if (path === '/support/tickets/7/messages') return Promise.resolve([]);
      return Promise.resolve({});
    });
    renderPage();
    fireEvent.click(await screen.findByText('Missing tomatoes'));
    const reopen = await screen.findByRole('button', { name: /Reopen ticket/ });
    fireEvent.click(reopen);
    await waitFor(() => expect(api).toHaveBeenCalledWith('/support/tickets/7/reopen', expect.objectContaining({ method: 'POST' })));
  });

  it('raises a ticket via multipart form', async () => {
    api.mockImplementation((path, opts) => {
      if (path === '/orders') return Promise.resolve({ content: [] });
      if (path === '/support/tickets' && opts?.method === 'POST') {
        return Promise.resolve({ ticket: { id: 9, ticketNumber: 'TKT-2026-000009' }, messages: [] });
      }
      if (path === '/support/tickets') return Promise.resolve({ content: [] });
      if (path === '/support/tickets/9') return Promise.resolve(detail({ ticket: { id: 9, ticketNumber: 'TKT-2026-000009', subject: 'New issue' } }));
      if (path === '/support/tickets/9/messages') return Promise.resolve([]);
      return Promise.resolve({});
    });
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: '+ Raise ticket' }));
    fireEvent.change(screen.getByPlaceholderText('Short summary of the issue'), { target: { value: 'New issue' } });
    const desc = document.querySelector('textarea');
    fireEvent.change(desc, { target: { value: 'Details here' } });
    fireEvent.click(screen.getByRole('button', { name: 'Submit ticket' }));
    await waitFor(() => {
      const call = api.mock.calls.find(([p, o]) => p === '/support/tickets' && o?.method === 'POST');
      expect(call).toBeTruthy();
      expect(call[1].body).toBeInstanceOf(FormData);
      expect(call[1].body.get('subject')).toBe('New issue');
      expect(call[1].body.get('description')).toBe('Details here');
    });
    expect((await screen.findAllByText(/TKT-2026-000009/)).length).toBeGreaterThan(0);
  });
});
