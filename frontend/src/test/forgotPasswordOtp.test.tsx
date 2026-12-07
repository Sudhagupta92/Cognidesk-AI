import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { AuthProvider } from '../context/AuthContext';
import { setAccessToken } from '../lib/apiClient';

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

describe('Email OTP Forgot Password UI flow', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAccessToken(null);
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('navigates from LoginPage and completes email -> OTP -> new password flow', async () => {
    let stage = 0;
    globalThis.fetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(null, { status: 401 });
      }
      if (url.endsWith('/api/v1/auth/forgot-password')) {
        stage = 1;
        expect(JSON.parse(String(init?.body))).toEqual({ email: 'asha@example.com' });
        return new Response(
          JSON.stringify({
            message: 'If an account with that email exists, a 6-digit verification code has been sent.',
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/auth/forgot-password/verify-otp')) {
        stage = 2;
        expect(JSON.parse(String(init?.body))).toEqual({ email: 'asha@example.com', otp: '482910' });
        return new Response(JSON.stringify({ message: 'Verification code confirmed.' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/auth/forgot-password/reset-password')) {
        stage = 3;
        expect(JSON.parse(String(init?.body))).toEqual({
          email: 'asha@example.com',
          otp: '482910',
          newPassword: 'Fresh-pass-2027',
          confirmPassword: 'Fresh-pass-2027',
        });
        return new Response(JSON.stringify({ message: 'Password has been reset successfully.' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    renderAt(['/login']);

    await user.click(await screen.findByRole('link', { name: /forgot password\?/i }));
    await user.type(await screen.findByLabelText(/email address/i), 'asha@example.com');
    await user.click(screen.getByRole('button', { name: /send verification code/i }));

    await waitFor(() => expect(stage).toBe(1));
    await user.type(await screen.findByLabelText(/6-digit verification code/i), '482910');
    await user.click(screen.getByRole('button', { name: /verify code/i }));

    await waitFor(() => expect(stage).toBe(2));
    const newPwd = await screen.findByLabelText(/^new password$/i);
    const confirmPwd = screen.getByLabelText(/confirm new password/i);
    await user.type(newPwd, 'Fresh-pass-2027');
    await user.type(confirmPwd, 'Mismatch-2027');
    await user.click(screen.getByRole('button', { name: /^reset password$/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/do not match/i);

    await user.clear(confirmPwd);
    await user.type(confirmPwd, 'Fresh-pass-2027');
    await user.click(screen.getByRole('button', { name: /^reset password$/i }));

    await waitFor(() => expect(stage).toBe(3));
    expect(await screen.findByRole('status')).toHaveTextContent(/password has been reset successfully/i);
    expect(screen.getByRole('link', { name: /sign in with new password/i })).toHaveAttribute('href', '/login');
  });
});
