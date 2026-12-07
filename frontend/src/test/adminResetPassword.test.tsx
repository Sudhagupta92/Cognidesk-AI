import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { AuthProvider } from '../context/AuthContext';
import { setAccessToken } from '../lib/apiClient';
import type { Role } from '../types/api';

function makeUser(id: number, role: Role, fullName: string, email: string) {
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

function renderAt(initialEntries: string[]) {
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

describe('Admin Reset Password & Login cleanup', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAccessToken(null);
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('renders Forgot password link on LoginPage', async () => {
    globalThis.fetch = vi.fn(async () => new Response(null, { status: 401 }));

    renderAt(['/login']);

    await screen.findByRole('button', { name: /sign in/i });
    expect(screen.getByRole('link', { name: /forgot password\?/i })).toHaveAttribute('href', '/forgot-password');
  });

  it('allows ADMIN to reset a user password from AdminUsersPage with password policy validation', async () => {
    const adminUser = makeUser(1, 'ADMIN', 'Admin User', 'admin@example.com');
    const customerUser = makeUser(5, 'CUSTOMER', 'Asha Rao', 'asha@example.com');
    let resetCalls = 0;

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/refresh')) {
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
      if (url.includes('/api/v1/users/5/reset-password')) {
        resetCalls += 1;
        expect(init?.method).toBe('POST');
        expect(JSON.parse(String(init?.body))).toEqual({ newPassword: 'Fresh-pass-2027' });
        return new Response(null, { status: 204 });
      }
      if (url.includes('/api/v1/users')) {
        return new Response(
          JSON.stringify({
            content: [adminUser, customerUser],
            page: 0,
            size: 10,
            totalElements: 2,
            totalPages: 1,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    renderAt(['/admin/users']);

    const resetButtons = await screen.findAllByRole('button', { name: /reset password/i });
    expect(resetButtons).toHaveLength(2);
    await user.click(resetButtons[1]);

    const newPwdInput = await screen.findByLabelText(/^new password$/i);
    await user.type(newPwdInput, 'short');
    await user.click(screen.getByRole('button', { name: 'Reset password' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/at least 8 characters/i);
    expect(resetCalls).toBe(0);

    await user.clear(newPwdInput);
    await user.type(newPwdInput, 'Fresh-pass-2027');
    await user.click(screen.getByRole('button', { name: 'Reset password' }));

    await waitFor(() => expect(resetCalls).toBe(1));
    expect(await screen.findByRole('status')).toHaveTextContent(/password reset for asha rao/i);
  });
});
