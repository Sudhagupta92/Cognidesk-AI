import type {
  ActuatorHealth,
  ActuatorInfo,
  AskQuestionRequest,
  AskQuestionResponse,
  AuthResponse,
  CategoryResponse,
  AdminResetPasswordRequest,
  ChangePasswordRequest,
  ForgotPasswordOtpRequest,
  MessageResponse,
  ResetPasswordWithOtpRequest,
  VerifyOtpRequest,
  CreateCategoryRequest,
  CreateUserRequest,
  ErrorCode,
  FieldViolation,
  KbDocumentDetailResponse,
  KbDocumentResponse,
  KbSourceType,
  LoginRequest,
  PageResponse,
  Priority,
  ProblemDetail,
  RegisterRequest,
  Role,
  SettingResponse,
  SlaPolicyResponse,
  TicketResponse,
  TicketMessageResponse,
  TicketStatus,
  UpdateCategoryRequest,
  UpdateKbDocumentRequest,
  UpdateSettingRequest,
  UpdateSlaPolicyRequest,
  UpdateTicketRequest,
  UpdateUserRequest,
  UploadKbDocumentRequest,
  UserResponse,
} from '../types/api';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '');

function buildUrl(path: string): string {
  return `${API_BASE_URL}${path}`;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code?: ErrorCode;
  readonly detail: string;
  readonly errors: FieldViolation[];
  readonly retryAfterSeconds?: number;

  constructor(params: {
    status: number;
    code?: ErrorCode;
    detail: string;
    errors?: FieldViolation[];
    retryAfterSeconds?: number;
  }) {
    super(params.detail);
    this.name = 'ApiError';
    this.status = params.status;
    this.code = params.code;
    this.detail = params.detail;
    this.errors = params.errors ?? [];
    this.retryAfterSeconds = params.retryAfterSeconds;
  }

  fieldError(field: string): string | undefined {
    return this.errors.find((item) => item.field === field)?.message;
  }
}

interface AuthCallbacks {
  onRefreshed?: (session: AuthResponse) => void;
  onCleared?: () => void;
}

// Access token lives strictly in memory (never in localStorage/sessionStorage).
let inMemoryAccessToken: string | null = null;
let refreshInFlight: Promise<AuthResponse | null> | null = null;
let authCallbacks: AuthCallbacks = {};

export function setAccessToken(token: string | null): void {
  inMemoryAccessToken = token;
}

export function getAccessToken(): string | null {
  return inMemoryAccessToken;
}

export function registerAuthCallbacks(callbacks: AuthCallbacks): () => void {
  authCallbacks = callbacks;
  return () => {
    authCallbacks = {};
  };
}

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms);
  });
}

async function parseProblemDetail(response: Response): Promise<ApiError> {
  const retryAfterHeader = response.headers.get('Retry-After');
  const parsedRetryAfter = retryAfterHeader ? Number.parseInt(retryAfterHeader, 10) : Number.NaN;
  const retryAfterSeconds = Number.isFinite(parsedRetryAfter) ? parsedRetryAfter : undefined;

  const contentType = response.headers.get('Content-Type') ?? '';
  if (contentType.includes('json')) {
    try {
      const body = (await response.json()) as Partial<ProblemDetail>;
      const detail =
        body.detail ||
        body.title ||
        (response.status === 429 && retryAfterSeconds
          ? `Too many attempts. Please wait ${retryAfterSeconds} seconds.`
          : `Request failed with status ${response.status}.`);
      return new ApiError({
        status: response.status,
        code: body.code,
        detail,
        errors: Array.isArray(body.errors) ? body.errors : [],
        retryAfterSeconds,
      });
    } catch {
      // Fallback below if JSON parsing fails.
    }
  }

  return new ApiError({
    status: response.status,
    detail: `Request failed with status ${response.status}.`,
    retryAfterSeconds,
  });
}

async function callRefreshEndpoint(): Promise<Response> {
  return fetch(buildUrl('/api/v1/auth/refresh'), {
    method: 'POST',
    credentials: 'include',
    headers: {
      'X-Requested-With': 'helpdesk',
    },
  });
}

/**
 * Single-flight refresh using the HttpOnly helpdesk_refresh cookie.
 * Per docs/API.md, retries once after a brief pause if the first refresh gets 401
 * (concurrent two-tab rotation race).
 */
export async function refreshSession(): Promise<AuthResponse | null> {
  if (refreshInFlight) {
    return refreshInFlight;
  }

  refreshInFlight = (async () => {
    try {
      let response = await callRefreshEndpoint();
      if (response.status === 401) {
        await sleep(150);
        response = await callRefreshEndpoint();
      }

      if (!response.ok) {
        inMemoryAccessToken = null;
        authCallbacks.onCleared?.();
        return null;
      }

      const session = (await response.json()) as AuthResponse;
      inMemoryAccessToken = session.accessToken;
      authCallbacks.onRefreshed?.(session);
      return session;
    } catch {
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  headers?: Record<string, string>;
  skipAuth?: boolean;
  skipAuthRefresh?: boolean;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, headers = {}, skipAuth = false, skipAuthRefresh = false } = options;
  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;
  const serializedBody = body === undefined ? undefined : isFormData ? body : JSON.stringify(body);

  const buildHeaders = (token: string | null): Record<string, string> => {
    const merged: Record<string, string> = { ...headers };
    if (body !== undefined && !isFormData) {
      merged['Content-Type'] = 'application/json';
    }
    if (!skipAuth && token) {
      merged.Authorization = `Bearer ${token}`;
    }
    return merged;
  };

  let response = await fetch(buildUrl(path), {
    method,
    credentials: 'include',
    headers: buildHeaders(inMemoryAccessToken),
    body: serializedBody,
  });

  if (response.status === 401 && !skipAuth && !skipAuthRefresh) {
    const refreshed = await refreshSession();
    if (refreshed?.accessToken) {
      response = await fetch(buildUrl(path), {
        method,
        credentials: 'include',
        headers: buildHeaders(refreshed.accessToken),
        body: serializedBody,
      });
    }
  }

  if (!response.ok) {
    throw await parseProblemDetail(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }
  return JSON.parse(text) as T;
}

export interface ListUsersParams {
  role?: Role | 'ALL';
  active?: 'ALL' | 'true' | 'false';
  q?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export interface ListTicketsParams {
  status?: TicketStatus | 'ALL';
  priority?: Priority | 'ALL';
  categoryId?: number | 'ALL';
  assignedAgentId?: number;
  assignedToMe?: boolean;
  unassigned?: boolean;
  q?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export interface ListKbDocumentsParams {
  active?: 'ALL' | 'true' | 'false';
  categoryId?: number | 'ALL';
  sourceType?: KbSourceType | 'ALL';
  q?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export const api = {
  auth: {
    register(payload: RegisterRequest): Promise<AuthResponse> {
      return request<AuthResponse>('/api/v1/auth/register', {
        method: 'POST',
        body: payload,
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },
    login(payload: LoginRequest): Promise<AuthResponse> {
      return request<AuthResponse>('/api/v1/auth/login', {
        method: 'POST',
        body: payload,
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },
    logout(): Promise<void> {
      return request<void>('/api/v1/auth/logout', {
        method: 'POST',
        headers: { 'X-Requested-With': 'helpdesk' },
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },
    me(): Promise<UserResponse> {
      return request<UserResponse>('/api/v1/auth/me');
    },
    changePassword(payload: ChangePasswordRequest): Promise<void> {
      // Per docs/API.md: 401 here means wrong current password, so never refresh-and-retry.
      return request<void>('/api/v1/auth/change-password', {
        method: 'POST',
        body: payload,
        skipAuthRefresh: true,
      });
    },

    requestPasswordResetOtp(payload: ForgotPasswordOtpRequest): Promise<MessageResponse> {
      return request<MessageResponse>('/api/v1/auth/forgot-password', {
        method: 'POST',
        body: payload,
        skipAuthRefresh: true,
      });
    },

    verifyPasswordResetOtp(payload: VerifyOtpRequest): Promise<MessageResponse> {
      return request<MessageResponse>('/api/v1/auth/forgot-password/verify-otp', {
        method: 'POST',
        body: payload,
        skipAuthRefresh: true,
      });
    },

    resetPasswordWithOtp(payload: ResetPasswordWithOtpRequest): Promise<MessageResponse> {
      return request<MessageResponse>('/api/v1/auth/forgot-password/reset-password', {
        method: 'POST',
        body: payload,
        skipAuthRefresh: true,
      });
    },
  },

  users: {
    list(params: ListUsersParams = {}): Promise<PageResponse<UserResponse>> {
      const search = new URLSearchParams();
      if (params.role && params.role !== 'ALL') {
        search.set('role', params.role);
      }
      if (params.active && params.active !== 'ALL') {
        search.set('active', params.active);
      }
      const q = params.q?.trim();
      if (q) {
        search.set('q', q);
      }
      if (params.page !== undefined) {
        search.set('page', String(params.page));
      }
      if (params.size !== undefined) {
        search.set('size', String(params.size));
      }
      if (params.sort) {
        search.set('sort', params.sort);
      }
      const qs = search.toString();
      return request<PageResponse<UserResponse>>(`/api/v1/users${qs ? `?${qs}` : ''}`);
    },
    get(id: number): Promise<UserResponse> {
      return request<UserResponse>(`/api/v1/users/${id}`);
    },
    create(payload: CreateUserRequest): Promise<UserResponse> {
      return request<UserResponse>('/api/v1/users', {
        method: 'POST',
        body: payload,
      });
    },
    update(id: number, payload: UpdateUserRequest): Promise<UserResponse> {
      return request<UserResponse>(`/api/v1/users/${id}`, {
        method: 'PATCH',
        body: payload,
      });
    },

    resetPassword(id: number, payload: AdminResetPasswordRequest): Promise<void> {
      return request<void>(`/api/v1/users/${id}/reset-password`, {
        method: 'POST',
        body: payload,
      });
    },
  },

  categories: {
    list(all = false): Promise<CategoryResponse[]> {
      return request<CategoryResponse[]>(`/api/v1/categories${all ? '?all=true' : ''}`);
    },
    get(id: number): Promise<CategoryResponse> {
      return request<CategoryResponse>(`/api/v1/categories/${id}`);
    },
    create(payload: CreateCategoryRequest): Promise<CategoryResponse> {
      return request<CategoryResponse>('/api/v1/categories', {
        method: 'POST',
        body: payload,
      });
    },
    update(id: number, payload: UpdateCategoryRequest): Promise<CategoryResponse> {
      return request<CategoryResponse>(`/api/v1/categories/${id}`, {
        method: 'PATCH',
        body: payload,
      });
    },
    delete(id: number): Promise<void> {
      return request<void>(`/api/v1/categories/${id}`, {
        method: 'DELETE',
      });
    },
  },

  slaPolicies: {
    list(): Promise<SlaPolicyResponse[]> {
      return request<SlaPolicyResponse[]>('/api/v1/sla-policies');
    },
    update(priority: Priority, payload: UpdateSlaPolicyRequest): Promise<SlaPolicyResponse> {
      return request<SlaPolicyResponse>(`/api/v1/sla-policies/${priority}`, {
        method: 'PUT',
        body: payload,
      });
    },
  },

  settings: {
    list(): Promise<SettingResponse[]> {
      return request<SettingResponse[]>('/api/v1/settings');
    },
    get(key: string): Promise<SettingResponse> {
      return request<SettingResponse>(`/api/v1/settings/${encodeURIComponent(key)}`);
    },
    update(key: string, payload: UpdateSettingRequest): Promise<SettingResponse> {
      return request<SettingResponse>(`/api/v1/settings/${encodeURIComponent(key)}`, {
        method: 'PUT',
        body: payload,
      });
    },
  },

  actuator: {
    health(): Promise<ActuatorHealth> {
      return request<ActuatorHealth>('/actuator/health', {
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },
    info(): Promise<ActuatorInfo> {
      return request<ActuatorInfo>('/actuator/info', {
        skipAuth: true,
        skipAuthRefresh: true,
      });
    },
  },

  tickets: {
    messages(id: number): Promise<TicketMessageResponse[]> {
      return request<TicketMessageResponse[]>(`/api/v1/tickets/${id}/messages`);
    },
    sendMessage(id: number, body: string): Promise<TicketMessageResponse> {
      return request<TicketMessageResponse>(`/api/v1/tickets/${id}/messages`, { method: 'POST', body: { body } });
    },
    list(params: ListTicketsParams = {}): Promise<PageResponse<TicketResponse>> {
      const search = new URLSearchParams();
      if (params.status && params.status !== 'ALL') {
        search.set('status', params.status);
      }
      if (params.priority && params.priority !== 'ALL') {
        search.set('priority', params.priority);
      }
      if (params.categoryId !== undefined && params.categoryId !== 'ALL') {
        search.set('categoryId', String(params.categoryId));
      }
      if (params.assignedAgentId !== undefined) {
        search.set('assignedAgentId', String(params.assignedAgentId));
      }
      if (params.assignedToMe) {
        search.set('assignedToMe', 'true');
      }
      if (params.unassigned) {
        search.set('unassigned', 'true');
      }
      const q = params.q?.trim();
      if (q) {
        search.set('q', q);
      }
      if (params.page !== undefined) {
        search.set('page', String(params.page));
      }
      if (params.size !== undefined) {
        search.set('size', String(params.size));
      }
      if (params.sort) {
        search.set('sort', params.sort);
      }
      const qs = search.toString();
      return request<PageResponse<TicketResponse>>(`/api/v1/tickets${qs ? `?${qs}` : ''}`);
    },
    get(id: number): Promise<TicketResponse> {
      return request<TicketResponse>(`/api/v1/tickets/${id}`);
    },
    create(payload: import('../types/api').CreateTicketRequest): Promise<TicketResponse> {
      return request<TicketResponse>('/api/v1/tickets', {
        method: 'POST',
        body: payload,
      });
    },
    update(id: number, payload: UpdateTicketRequest): Promise<TicketResponse> {
      return request<TicketResponse>(`/api/v1/tickets/${id}`, {
        method: 'PATCH',
        body: payload,
      });
    },
    close(id: number): Promise<TicketResponse> {
      return request<TicketResponse>(`/api/v1/tickets/${id}/close`, {
        method: 'POST',
      });
    },
    reopen(id: number): Promise<TicketResponse> {
      return request<TicketResponse>(`/api/v1/tickets/${id}/reopen`, {
        method: 'POST',
      });
    },
  },

  kb: {
    list(params: ListKbDocumentsParams = {}): Promise<PageResponse<KbDocumentResponse>> {
      const search = new URLSearchParams();
      if (params.active && params.active !== 'ALL') {
        search.set('active', params.active);
      }
      if (params.categoryId !== undefined && params.categoryId !== 'ALL') {
        search.set('categoryId', String(params.categoryId));
      }
      if (params.sourceType && params.sourceType !== 'ALL') {
        search.set('sourceType', params.sourceType);
      }
      const q = params.q?.trim();
      if (q) {
        search.set('q', q);
      }
      if (params.page !== undefined) {
        search.set('page', String(params.page));
      }
      if (params.size !== undefined) {
        search.set('size', String(params.size));
      }
      if (params.sort) {
        search.set('sort', params.sort);
      }
      const qs = search.toString();
      return request<PageResponse<KbDocumentResponse>>(`/api/v1/kb/documents${qs ? `?${qs}` : ''}`);
    },
    get(id: number): Promise<KbDocumentDetailResponse> {
      return request<KbDocumentDetailResponse>(`/api/v1/kb/documents/${id}`);
    },
    upload(payload: UploadKbDocumentRequest): Promise<KbDocumentResponse> {
      const formData = new FormData();
      formData.append('file', payload.file);
      const trimmedTitle = payload.title?.trim();
      if (trimmedTitle) {
        formData.append('title', trimmedTitle);
      }
      if (payload.categoryId !== undefined) {
        formData.append('categoryId', String(payload.categoryId));
      }
      if (payload.active !== undefined) {
        formData.append('active', String(payload.active));
      }
      return request<KbDocumentResponse>('/api/v1/kb/documents', {
        method: 'POST',
        body: formData,
      });
    },
    update(id: number, payload: UpdateKbDocumentRequest): Promise<KbDocumentResponse> {
      return request<KbDocumentResponse>(`/api/v1/kb/documents/${id}`, {
        method: 'PATCH',
        body: payload,
      });
    },
    delete(id: number): Promise<void> {
      return request<void>(`/api/v1/kb/documents/${id}`, {
        method: 'DELETE',
      });
    },
  },

  ai: {
    ask(payload: AskQuestionRequest): Promise<AskQuestionResponse> {
      return request<AskQuestionResponse>('/api/v1/ai/ask', {
        method: 'POST',
        body: payload,
      });
    },
  },
};
