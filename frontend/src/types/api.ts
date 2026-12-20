export type Role = 'CUSTOMER' | 'AGENT' | 'ADMIN';

export type Priority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'WAITING_FOR_CUSTOMER' | 'RESOLVED' | 'CLOSED';

export type SettingType = 'BOOLEAN' | 'INTEGER';

export type ErrorCode =
  | 'VALIDATION_FAILED'
  | 'BAD_REQUEST'
  | 'UNAUTHORIZED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CONFLICT'
  | 'RATE_LIMITED'
  | 'AI_UNAVAILABLE'
  | 'INTERNAL_ERROR'
  | (string & {});

export interface FieldViolation {
  field: string;
  message: string;
}

export interface ProblemDetail {
  status: number;
  title?: string;
  detail?: string;
  instance?: string;
  code?: ErrorCode;
  errors?: FieldViolation[];
}

export interface UserResponse {
  id: number;
  email: string;
  fullName: string;
  role: Role;
  active: boolean;
  createdAt: string;
  lastLoginAt: string | null;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserResponse;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  email: string;
  password: string;
  fullName: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export interface CreateUserRequest {
  email: string;
  fullName: string;
  role: Role;
  password: string;
}

export interface UpdateUserRequest {
  fullName?: string;
  role?: Role;
  active?: boolean;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CategoryResponse {
  id: number;
  name: string;
  description: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateCategoryRequest {
  name: string;
  description?: string;
}

export interface UpdateCategoryRequest {
  name?: string;
  description?: string;
  active?: boolean;
}

export interface SlaPolicyResponse {
  priority: Priority;
  firstResponseMinutes: number;
  resolutionMinutes: number;
  updatedAt: string;
}

export interface UpdateSlaPolicyRequest {
  firstResponseMinutes: number;
  resolutionMinutes: number;
}

export interface SettingResponse {
  key: string;
  type: SettingType;
  value: boolean | number;
  defaultValue: boolean | number;
  overridden: boolean;
  min: number | null;
  max: number | null;
  description: string;
  updatedAt: string | null;
  updatedBy: number | null;
}

export interface UpdateSettingRequest {
  value: string;
}

export interface ActuatorHealth {
  status: string;
  groups?: string[];
}

export interface ActuatorInfo {
  build?: {
    artifact?: string;
    name?: string;
    version?: string;
    group?: string;
  };
}

export interface TicketCategorySummary {
  id: number;
  name: string;
}

export interface TicketUserSummary {
  id: number;
  fullName: string;
  email: string;
}

export interface TicketResponse {
  id: number;
  ticketNumber: string;
  subject: string;
  description: string;
  category: TicketCategorySummary;
  priority: Priority;
  status: TicketStatus;
  customer: TicketUserSummary;
  assignedAgent: TicketUserSummary | null;
  firstResponseDueAt: string;
  resolutionDueAt: string;
  firstRespondedAt: string | null;
  resolvedAt: string | null;
  closedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TicketMessageResponse {
  id: number;
  body: string;
  senderId: number;
  senderName: string;
  senderRole: Role;
  createdAt: string;
}

export interface CreateTicketRequest {
  subject: string;
  description: string;
  categoryId: number;
  priority: Priority;
}

export interface UpdateTicketRequest {
  status?: TicketStatus;
  priority?: Priority;
  categoryId?: number;
  assignedAgentId?: number;
  unassign?: boolean;
}

export type KbSourceType = 'TXT' | 'MD' | 'PDF' | 'ARTICLE';

export interface KbCategorySummary {
  id: number;
  name: string;
}

export interface KbDocumentResponse {
  id: number;
  title: string;
  sourceType: KbSourceType;
  fileName: string | null;
  contentType: string | null;
  category: KbCategorySummary | null;
  active: boolean;
  chunkCount: number;
  createdBy: number | null;
  createdAt: string;
  updatedAt: string;
}

export interface KbChunkPreview {
  id: number;
  chunkIndex: number;
  sectionTitle: string;
  charCount: number;
  content: string;
}

export interface KbDocumentDetailResponse extends KbDocumentResponse {
  chunks: KbChunkPreview[];
}

export interface UploadKbDocumentRequest {
  file: File;
  title?: string;
  categoryId?: number;
  active?: boolean;
}

export interface UpdateKbDocumentRequest {
  active: boolean;
}

export interface AskQuestionRequest {
  question: string;
  topK?: number;
}

export interface Citation {
  documentId: number;
  documentTitle: string;
  sectionTitle: string;
  chunkIndex: number;
  excerpt: string;
  similarityScore: number;
}

export interface AskQuestionResponse {
  question: string;
  answer: string;
  answered: boolean;
  provider: string;
  semanticMode: boolean;
  citations: Citation[];
}

export interface AdminResetPasswordRequest {
  newPassword: string;
}

export interface ForgotPasswordOtpRequest {
  email: string;
}

export interface VerifyOtpRequest {
  email: string;
  otp: string;
}

export interface ResetPasswordWithOtpRequest {
  email: string;
  otp: string;
  newPassword: string;
  confirmPassword: string;
}

export interface MessageResponse {
  message: string;
}
