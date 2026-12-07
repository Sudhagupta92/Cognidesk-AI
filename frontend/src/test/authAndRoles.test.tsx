import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { AuthProvider } from '../context/AuthContext';
import { setAccessToken } from '../lib/apiClient';
import type { Role } from '../types/api';

function makeUser(role: Role, fullName = 'Test User', email = 'user@example.com') {
  return {
    id: 7,
    email,
    fullName,
    role,
    active: true,
    createdAt: '2026-12-01T10:00:00Z',
    lastLoginAt: '2026-12-05T10:00:00Z',
  };
}

function renderWithRouter(initialEntries: string[]) {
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

describe('Authentication and role-based routing', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAccessToken(null);
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('logs in as ADMIN and navigates to Admin Dashboard', async () => {
    const adminUser = makeUser('ADMIN', 'Administrator', 'admin@example.com');

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(null, { status: 401 });
      }
      if (url.endsWith('/api/v1/auth/login')) {
        return new Response(
          JSON.stringify({
            accessToken: 'admin-jwt',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: adminUser,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/api/v1/users')) {
        return new Response(
          JSON.stringify({ content: [adminUser], page: 0, size: 1, totalElements: 1, totalPages: 1 }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/api/v1/categories')) {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.includes('/api/v1/sla-policies')) {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.includes('/api/v1/tickets')) {
        return new Response(
          JSON.stringify({ content: [], page: 0, size: 5, totalElements: 0, totalPages: 0 }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/api/v1/settings')) {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.includes('/api/v1/tickets')) {
        return new Response(
          JSON.stringify({ content: [], page: 0, size: 1, totalElements: 0, totalPages: 0 }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP', groups: ['liveness', 'readiness'] }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/actuator/info')) {
        return new Response(JSON.stringify({ build: { version: '0.0.1-SNAPSHOT' } }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      return new Response(null, { status: 404 });
    }) as typeof fetch;

    const user = userEvent.setup();
    renderWithRouter(['/login']);

    await screen.findByRole('heading', { name: /sign in to cognidesk ai/i });
    await user.type(screen.getByLabelText(/email address/i), 'admin@example.com');
    await user.type(screen.getByLabelText(/^password$/i), 'HelpdeskAdmin2026');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    await screen.findByRole('heading', { name: /admin dashboard/i });
    expect(screen.getByRole('link', { name: /^users$/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /^settings$/i })).toBeInTheDocument();
  });

  it('redirects CUSTOMER away from /admin to /customer and hides admin nav', async () => {
    const customerUser = makeUser('CUSTOMER', 'Asha Rao', 'asha@example.com');

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({
            accessToken: 'customer-jwt',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: customerUser,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/categories')) {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/sla-policies')) {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/actuator/info')) {
        return new Response(JSON.stringify({}), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      return new Response(null, { status: 404 });
    }) as typeof fetch;

    renderWithRouter(['/admin']);

    await screen.findByRole('heading', { name: /welcome, asha rao/i });
    await waitFor(() => {
      expect(screen.queryByRole('link', { name: /^users$/i })).not.toBeInTheDocument();
      expect(screen.getByRole('link', { name: /customer portal/i })).toBeInTheDocument();
    });
  });

  it('renders Agent Workspace for AGENT role', async () => {
    const agentUser = makeUser('AGENT', 'Ravi Kumar', 'ravi@example.com');

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({
            accessToken: 'agent-jwt',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: agentUser,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/categories')) {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/sla-policies')) {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/actuator/info')) {
        return new Response(JSON.stringify({}), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      return new Response(null, { status: 404 });
    }) as typeof fetch;

    renderWithRouter(['/customer']);

    await screen.findByRole('heading', { name: /agent workspace/i });
    expect(screen.getByRole('link', { name: /agent workspace/i })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /^settings$/i })).not.toBeInTheDocument();
  });
});
