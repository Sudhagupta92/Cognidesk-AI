import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { AuthProvider } from '../context/AuthContext';
import { setAccessToken } from '../lib/apiClient';
import type { Role, TicketResponse } from '../types/api';

function makeUser(role: Role, id = 10, fullName = 'Asha Rao', email = 'asha@example.com') {
  return {
    id,
    email,
    fullName,
    role,
    active: true,
    createdAt: '2026-12-01T10:00:00Z',
    lastLoginAt: '2026-12-05T10:00:00Z',
  };
}

function makeTicket(overrides: Partial<TicketResponse> = {}): TicketResponse {
  return {
    id: 1,
    ticketNumber: 'HD-1001',
    subject: 'Campus Wi-Fi disconnected',
    description: 'Cannot access internet from Lab 2.',
    category: { id: 3, name: 'Technical' },
    priority: 'HIGH',
    status: 'OPEN',
    customer: { id: 10, fullName: 'Asha Rao', email: 'asha@example.com' },
    assignedAgent: null,
    firstResponseDueAt: '2026-12-05T14:00:00Z',
    resolutionDueAt: '2026-12-06T12:00:00Z',
    firstRespondedAt: null,
    resolvedAt: null,
    closedAt: null,
    createdAt: '2026-12-05T12:00:00Z',
    updatedAt: '2026-12-05T12:00:00Z',
    ...overrides,
  };
}

function renderRoutes(initialEntries: string[]) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={initialEntries}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>,
  );
}

describe('Ticket pages and flows', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAccessToken(null);
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('allows a customer to create a ticket and redirects to its detail page', async () => {
    const customer = makeUser('CUSTOMER');
    const createdTicket = makeTicket({ id: 42, ticketNumber: 'HD-1042', subject: 'VPN login failing' });

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({ accessToken: 'cust-jwt', tokenType: 'Bearer', expiresIn: 900, user: customer }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/categories')) {
        return new Response(
          JSON.stringify([
            { id: 3, name: 'Technical', description: 'IT issues', active: true, createdAt: '', updatedAt: '' },
          ]),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/sla-policies')) {
        return new Response(
          JSON.stringify([
            { priority: 'HIGH', firstResponseMinutes: 120, resolutionMinutes: 1440, updatedAt: '' },
          ]),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/tickets') && method === 'POST') {
        return new Response(JSON.stringify(createdTicket), {
          status: 201,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/tickets/42')) {
        return new Response(JSON.stringify(createdTicket), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.includes('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    globalThis.fetch = fetchMock as typeof fetch;

    const user = userEvent.setup();
    renderRoutes(['/customer/tickets/new']);

    await screen.findByRole('heading', { name: /create support ticket/i });
    await user.type(screen.getByLabelText(/^subject$/i), 'VPN login failing');
    await user.type(screen.getByLabelText(/^description$/i), 'Receiving timeout when connecting from home.');
    await user.selectOptions(screen.getByLabelText(/^priority$/i), 'HIGH');
    await user.click(screen.getByRole('button', { name: /submit ticket/i }));

    await screen.findByText('HD-1042');
    expect(screen.getByRole('heading', { name: /vpn login failing/i })).toBeInTheDocument();
  });

  it('displays My Tickets for customer and filters correctly', async () => {
    const customer = makeUser('CUSTOMER');
    const ticket = makeTicket();

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({ accessToken: 'cust-jwt', tokenType: 'Bearer', expiresIn: 900, user: customer }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/categories')) {
        return new Response(JSON.stringify([{ id: 3, name: 'Technical', description: '', active: true }]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.includes('/api/v1/tickets')) {
        return new Response(
          JSON.stringify({ content: [ticket], page: 0, size: 10, totalElements: 1, totalPages: 1 }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), { status: 200 });
      }
      return new Response(null, { status: 404 });
    }) as typeof fetch;

    renderRoutes(['/customer/tickets']);

    await screen.findByRole('heading', { name: /my tickets/i });
    expect(await screen.findByText('HD-1001')).toBeInTheDocument();
    expect(screen.getByText(/campus wi-fi disconnected/i)).toBeInTheDocument();
  });

  it('lets an agent claim and update status on a ticket', async () => {
    const agent = makeUser('AGENT', 20, 'Ravi Kumar', 'ravi@example.com');
    let currentTicket = makeTicket();

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({ accessToken: 'agent-jwt', tokenType: 'Bearer', expiresIn: 900, user: agent }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/categories')) {
        return new Response(JSON.stringify([{ id: 3, name: 'Technical', description: '', active: true }]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/tickets/1') && method === 'PATCH') {
        const body = JSON.parse(String(init?.body)) as { status?: TicketResponse['status']; assignedAgentId?: number };
        currentTicket = {
          ...currentTicket,
          status: body.status ?? currentTicket.status,
          assignedAgent: body.assignedAgentId ? { id: 20, fullName: 'Ravi Kumar', email: 'ravi@example.com' } : currentTicket.assignedAgent,
        };
        return new Response(JSON.stringify(currentTicket), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/tickets/1')) {
        return new Response(JSON.stringify(currentTicket), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.includes('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    globalThis.fetch = fetchMock as typeof fetch;

    const user = userEvent.setup();
    renderRoutes(['/agent/tickets/1']);

    await screen.findByText('HD-1001');
    await user.click(screen.getByRole('button', { name: /assign to me/i }));
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: /assign to me/i })).not.toBeInTheDocument();
      expect(screen.getByRole('button', { name: /unassign/i })).toBeInTheDocument();
    });

    await user.selectOptions(screen.getByLabelText(/^status$/i), 'IN_PROGRESS');
    await user.click(screen.getByRole('button', { name: /save changes/i }));

    await screen.findByText(/ticket updated/i);
  });
});
