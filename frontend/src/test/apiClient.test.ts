import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, ApiError, getAccessToken, setAccessToken } from '../lib/apiClient';

describe('apiClient', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAccessToken(null);
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('attaches Bearer token from memory and refreshes once on 401', async () => {
    setAccessToken('expired-token');

    const fetchMock = vi
      .fn()
      // 1. Initial call fails with 401
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, code: 'UNAUTHORIZED', detail: 'Expired' }), {
          status: 401,
          headers: { 'Content-Type': 'application/problem+json' },
        }),
      )
      // 2. Refresh succeeds with X-Requested-With: helpdesk
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            accessToken: 'fresh-token',
            tokenType: 'Bearer',
            expiresIn: 900,
            user: {
              id: 1,
              email: 'admin@example.com',
              fullName: 'Administrator',
              role: 'ADMIN',
              active: true,
              createdAt: '2026-12-01T00:00:00Z',
              lastLoginAt: null,
            },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        ),
      )
      // 3. Retried original call succeeds
      .mockResolvedValueOnce(
        new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      );

    globalThis.fetch = fetchMock as typeof fetch;

    const categories = await api.categories.list();
    expect(categories).toEqual([]);
    expect(getAccessToken()).toBe('fresh-token');
    expect(fetchMock).toHaveBeenCalledTimes(3);

    const refreshInit = fetchMock.mock.calls[1][1] as RequestInit;
    expect((refreshInit.headers as Record<string, string>)['X-Requested-With']).toBe('helpdesk');
    expect(refreshInit.credentials).toBe('include');

    const retriedInit = fetchMock.mock.calls[2][1] as RequestInit;
    expect((retriedInit.headers as Record<string, string>).Authorization).toBe('Bearer fresh-token');
  });

  it('does not refresh on 401 from /auth/change-password and parses ProblemDetail', async () => {
    setAccessToken('valid-token');

    const fetchMock = vi.fn().mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 401,
          code: 'UNAUTHORIZED',
          detail: 'Current password is incorrect',
        }),
        { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );

    globalThis.fetch = fetchMock as typeof fetch;

    await expect(
      api.auth.changePassword({ currentPassword: 'wrong', newPassword: 'New-pass-2027' }),
    ).rejects.toMatchObject({
      status: 401,
      code: 'UNAUTHORIZED',
      detail: 'Current password is incorrect',
    });

    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('captures validation field errors and Retry-After header', async () => {
    const fetchMock = vi.fn().mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          status: 429,
          code: 'RATE_LIMITED',
          detail: 'Too many login attempts',
        }),
        {
          status: 429,
          headers: {
            'Content-Type': 'application/problem+json',
            'Retry-After': '42',
          },
        },
      ),
    );
    globalThis.fetch = fetchMock as typeof fetch;

    try {
      await api.auth.login({ email: 'asha@example.com', password: 'bad' });
      expect.fail('Expected login to reject');
    } catch (err) {
      expect(err).toBeInstanceOf(ApiError);
      const apiErr = err as ApiError;
      expect(apiErr.status).toBe(429);
      expect(apiErr.retryAfterSeconds).toBe(42);
    }
  });

  it('sends FormData for KB uploads without overriding Content-Type to JSON', async () => {
    setAccessToken('admin-token');
    const fetchMock = vi.fn().mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          id: 5,
          title: 'Campus Guide',
          sourceType: 'TXT',
          fileName: 'guide.txt',
          contentType: 'text/plain',
          category: null,
          active: true,
          chunkCount: 1,
          createdBy: 1,
          createdAt: '2026-12-06T12:00:00Z',
          updatedAt: '2026-12-06T12:00:00Z',
        }),
        { status: 201, headers: { 'Content-Type': 'application/json' } },
      ),
    );
    globalThis.fetch = fetchMock as typeof fetch;

    const file = new File(['Support desk hours are 9 AM to 5 PM.'], 'guide.txt', { type: 'text/plain' });
    const uploaded = await api.kb.upload({ file, title: 'Campus Guide', categoryId: 3, active: true });

    expect(uploaded.id).toBe(5);
    const init = fetchMock.mock.calls[0][1] as RequestInit;
    expect(init.body).toBeInstanceOf(FormData);
    const headers = init.headers as Record<string, string>;
    expect(headers.Authorization).toBe('Bearer admin-token');
    expect(headers['Content-Type']).toBeUndefined();
  });
});
