import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../App';
import { AuthProvider } from '../context/AuthContext';
import { setAccessToken } from '../lib/apiClient';
import type { KbDocumentDetailResponse, KbDocumentResponse, Role } from '../types/api';

function makeUser(role: Role, id = 1, fullName = 'Test User', email = 'user@example.com') {
  return {
    id,
    email,
    fullName,
    role,
    active: true,
    createdAt: '2026-12-01T10:00:00Z',
    lastLoginAt: '2026-12-06T10:00:00Z',
  };
}

function makeDoc(overrides: Partial<KbDocumentResponse> = {}): KbDocumentResponse {
  return {
    id: 11,
    title: 'Eduroam Wi-Fi Setup',
    sourceType: 'MD',
    fileName: 'eduroam.md',
    contentType: 'text/markdown',
    category: { id: 3, name: 'Technical' },
    active: true,
    chunkCount: 2,
    createdBy: 1,
    createdAt: '2026-12-06T09:00:00Z',
    updatedAt: '2026-12-06T09:00:00Z',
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

describe('Knowledge Base and AI Assistant frontend flows', () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    setAccessToken(null);
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('redirects CUSTOMER away from /admin/knowledge-base and exposes AI Assistant nav to all roles', async () => {
    const customer = makeUser('CUSTOMER', 10, 'Asha Rao', 'asha@example.com');

    globalThis.fetch = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({ accessToken: 'cust-jwt', tokenType: 'Bearer', expiresIn: 900, user: customer }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/categories')) {
        return new Response(JSON.stringify([]), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.endsWith('/api/v1/sla-policies')) {
        return new Response(JSON.stringify([]), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.includes('/api/v1/tickets')) {
        return new Response(
          JSON.stringify({ content: [], page: 0, size: 5, totalElements: 0, totalPages: 0 }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      return new Response(null, { status: 404 });
    }) as typeof fetch;

    renderRoutes(['/admin/knowledge-base']);

    await screen.findByRole('heading', { name: /welcome, asha rao/i });
    expect(screen.queryByRole('link', { name: /knowledge base/i })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /^ai assistant$/i })).toBeInTheDocument();
  });

  it('allows ADMIN to upload, inspect chunks, toggle active status, and delete a KB document', async () => {
    const admin = makeUser('ADMIN', 1, 'Admin User', 'admin@example.com');
    let docs: KbDocumentResponse[] = [makeDoc()];
    const uploadedDoc = makeDoc({
      id: 12,
      title: 'VPN Troubleshooting Guide',
      sourceType: 'TXT',
      fileName: 'vpn-guide.txt',
      contentType: 'text/plain',
      chunkCount: 1,
    });

    const detailDoc: KbDocumentDetailResponse = {
      ...uploadedDoc,
      chunks: [
        {
          id: 101,
          chunkIndex: 0,
          sectionTitle: 'VPN Reset Steps',
          charCount: 64,
          content: 'Restart the Campus VPN client and re-authenticate with MFA.',
        },
      ],
    };

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({ accessToken: 'admin-jwt', tokenType: 'Bearer', expiresIn: 900, user: admin }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/api/v1/categories')) {
        return new Response(
          JSON.stringify([{ id: 3, name: 'Technical', description: 'IT support', active: true, createdAt: '', updatedAt: '' }]),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/kb/documents') && method === 'POST') {
        expect(init?.body).toBeInstanceOf(FormData);
        docs = [uploadedDoc, ...docs];
        return new Response(JSON.stringify(uploadedDoc), {
          status: 201,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/kb/documents/12') && method === 'GET') {
        return new Response(JSON.stringify(detailDoc), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/kb/documents/12') && method === 'PATCH') {
        const body = JSON.parse(String(init?.body)) as { active: boolean };
        const updated = { ...uploadedDoc, active: body.active };
        docs = docs.map((d) => (d.id === 12 ? updated : d));
        return new Response(JSON.stringify(updated), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (url.endsWith('/api/v1/kb/documents/12') && method === 'DELETE') {
        docs = docs.filter((d) => d.id !== 12);
        return new Response(null, { status: 204 });
      }
      if (url.includes('/api/v1/kb/documents') && method === 'GET') {
        return new Response(
          JSON.stringify({
            content: docs,
            page: 0,
            size: 10,
            totalElements: docs.length,
            totalPages: 1,
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      return new Response(null, { status: 404 });
    });

    globalThis.fetch = fetchMock as typeof fetch;

    const user = userEvent.setup();
    renderRoutes(['/admin/knowledge-base']);

    await screen.findByRole('heading', { name: /^knowledge base$/i });
    expect((await screen.findAllByText('Eduroam Wi-Fi Setup')).length).toBeGreaterThanOrEqual(1);

    // Reject unsupported extension via drag-and-drop without modifying input.files
    const badFile = new File(['abc'], 'photo.png', { type: 'image/png' });
    const dropzone = screen.getByText(/pdf, txt, or markdown up to 5 mb/i).closest('div')!.parentElement!;
    fireEvent.drop(dropzone, { dataTransfer: { files: [badFile] } });
    expect(await screen.findByText(/unsupported file type/i)).toBeInTheDocument();

    // Upload valid TXT file with title & category
    const fileInput = document.getElementById('kb-file-input') as HTMLInputElement;
    const validFile = new File(
      ['Restart the Campus VPN client and re-authenticate with MFA.'],
      'vpn-guide.txt',
      { type: 'text/plain' },
    );
    await user.upload(fileInput, validFile);
    await user.type(screen.getByLabelText(/document title/i), 'VPN Troubleshooting Guide');
    await user.selectOptions(screen.getByLabelText(/category \(optional\)/i), '3');
    await user.click(screen.getByRole('button', { name: /upload document/i }));

    expect(await screen.findByRole('status')).toHaveTextContent(/uploaded vpn troubleshooting guide/i);
    expect((await screen.findAllByText('VPN Troubleshooting Guide')).length).toBeGreaterThanOrEqual(1);

    // Inspect uploaded document chunk previews via View Details
    await user.click(screen.getByRole('button', { name: /view chunks/i }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('VPN Reset Steps')).toBeInTheDocument();
    expect(within(dialog).getByText(/restart the campus vpn client/i)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: /close modal/i }));

    // Deactivate document #12
    const deactivateButtons = screen.getAllByRole('button', { name: /deactivate/i });
    await user.click(deactivateButtons[0]);
    await waitFor(() => {
      expect(screen.getAllByText(/disabled/i).length).toBeGreaterThanOrEqual(1);
    });

    // Delete document #12 via confirmation modal
    const deleteButtons = screen.getAllByRole('button', { name: /^delete$/i });
    await user.click(deleteButtons[0]);
    const deleteDialog = await screen.findByRole('dialog');
    await user.click(within(deleteDialog).getByRole('button', { name: /delete document/i }));

    await waitFor(() => {
      expect(screen.queryByText('VPN Troubleshooting Guide')).not.toBeInTheDocument();
    });
  }, 15_000);

  it('lets authenticated users ask the AI Assistant, view citations, and see insufficient context notices', async () => {
    const customer = makeUser('CUSTOMER', 10, 'Asha Rao', 'asha@example.com');
    let resolveAsk: ((value: Response) => void) | null = null;

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url.endsWith('/api/v1/auth/refresh')) {
        return new Response(
          JSON.stringify({ accessToken: 'cust-jwt', tokenType: 'Bearer', expiresIn: 900, user: customer }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.endsWith('/api/v1/ai/ask') && method === 'POST') {
        const req = JSON.parse(String(init?.body)) as { question: string };
        if (req.question.includes('Eduroam')) {
          return new Promise<Response>((resolve) => {
            resolveAsk = resolve;
          });
        }
        return new Response(
          JSON.stringify({
            question: req.question,
            answer:
              'The knowledge base does not contain sufficient information to answer your question. Please submit a support ticket if you need further assistance.',
            answered: false,
            provider: 'fake',
            semanticMode: false,
            citations: [],
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        );
      }
      if (url.includes('/actuator/health')) {
        return new Response(JSON.stringify({ status: 'UP' }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      return new Response(null, { status: 404 });
    });

    globalThis.fetch = fetchMock as typeof fetch;

    const user = userEvent.setup();
    renderRoutes(['/assistant']);

    await screen.findByRole('heading', { name: /ai support assistant/i });

    const input = screen.getByLabelText(/ask a support question/i);
    await user.type(input, 'How do I connect to Eduroam Wi-Fi?{enter}');

    // Shows loading state and disables submit to block duplicate requests while pending
    expect(await screen.findByRole('status')).toHaveTextContent(/searching knowledge base/i);
    expect(screen.getByRole('button', { name: /thinking/i })).toBeDisabled();

    // Resolve answer with citation
    resolveAsk!(
      new Response(
        JSON.stringify({
          question: 'How do I connect to Eduroam Wi-Fi?',
          answer: '[1] Use your institutional email address and portal password to connect to eduroam.',
          answered: true,
          provider: 'fake',
          semanticMode: false,
          citations: [
            {
              documentId: 11,
              documentTitle: 'Eduroam Wi-Fi Setup',
              sectionTitle: 'Connect to Eduroam',
              chunkIndex: 0,
              excerpt: 'Use your institutional email address and portal password to connect to eduroam.',
              similarityScore: 0.875,
            },
          ],
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      ),
    );

    expect(
      await screen.findByText(/\[1\] Use your institutional email address and portal password/i),
    ).toBeInTheDocument();
    expect(screen.getByText('Eduroam Wi-Fi Setup')).toBeInTheDocument();
    expect(screen.getByText('Connect to Eduroam')).toBeInTheDocument();
    expect(screen.getByText('Score: 0.875')).toBeInTheDocument();

    // Ask unknown question -> insufficient context notice + Create a support ticket link
    await user.type(input, 'Can you book a flight to Paris?');
    await user.click(screen.getByRole('button', { name: /^send$/i }));

    expect(await screen.findByText(/insufficient knowledge base context/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /create a support ticket/i })).toBeInTheDocument();
  }, 15_000);
});
