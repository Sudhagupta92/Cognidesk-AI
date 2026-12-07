import { useState, type FormEvent } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, ChevronLeft, ChevronRight, Edit3, Eye, EyeOff, KeyRound, Loader2, Plus, Search } from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { Modal } from '../../components/Modal';
import { PasswordRulesHint } from '../../components/PasswordRulesHint';
import { ActiveBadge, RoleBadge } from '../../components/StatusBadge';
import { useAuth } from '../../context/AuthContext';
import { api, ApiError } from '../../lib/apiClient';
import { formatDateTime, getPasswordViolations } from '../../lib/formatters';
import type { Role, UserResponse } from '../../types/api';

const PAGE_SIZE = 10;

export function AdminUsersPage() {
  const { user: currentUser } = useAuth();
  const queryClient = useQueryClient();

  const [searchInput, setSearchInput] = useState('');
  const [roleFilter, setRoleFilter] = useState<Role | 'ALL'>('ALL');
  const [activeFilter, setActiveFilter] = useState<'ALL' | 'true' | 'false'>('ALL');
  const [sort, setSort] = useState('createdAt,desc');
  const [page, setPage] = useState(0);

  // Create modal state
  const [createOpen, setCreateOpen] = useState(false);
  const [newEmail, setNewEmail] = useState('');
  const [newName, setNewName] = useState('');
  const [newRole, setNewRole] = useState<Role>('AGENT');
  const [newPassword, setNewPassword] = useState('');
  const [createClientError, setCreateClientError] = useState<string | null>(null);

  // Edit modal state
  const [editingUser, setEditingUser] = useState<UserResponse | null>(null);
  const [editName, setEditName] = useState('');
  const [editRole, setEditRole] = useState<Role>('CUSTOMER');
  const [editActive, setEditActive] = useState(true);

  // Reset password modal state
  const [resettingUser, setResettingUser] = useState<UserResponse | null>(null);
  const [resetNewPassword, setResetNewPassword] = useState('');
  const [showResetPassword, setShowResetPassword] = useState(false);
  const [resetClientError, setResetClientError] = useState<string | null>(null);
  const [resetSuccessMessage, setResetSuccessMessage] = useState<string | null>(null);

  const usersQuery = useQuery({
    queryKey: ['users', { roleFilter, activeFilter, q: searchInput.trim(), page, sort }],
    queryFn: () =>
      api.users.list({
        role: roleFilter,
        active: activeFilter,
        q: searchInput,
        page,
        size: PAGE_SIZE,
        sort,
      }),
    placeholderData: keepPreviousData,
  });

  const createMutation = useMutation({
    mutationFn: api.users.create,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      setCreateOpen(false);
      setNewEmail('');
      setNewName('');
      setNewRole('AGENT');
      setNewPassword('');
      setCreateClientError(null);
    },
  });

  const updateMutation = useMutation({
    mutationFn: ({ id, payload }: { id: number; payload: { fullName?: string; role?: Role; active?: boolean } }) =>
      api.users.update(id, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      setEditingUser(null);
    },
  });

  const resetPasswordMutation = useMutation({
    mutationFn: ({ id, newPassword: pwd }: { id: number; newPassword: string }) =>
      api.users.resetPassword(id, { newPassword: pwd }),
    onSuccess: (_data, variables) => {
      const targetName = resettingUser?.id === variables.id ? resettingUser.fullName : 'user';
      setResettingUser(null);
      setResetNewPassword('');
      setShowResetPassword(false);
      setResetClientError(null);
      setResetSuccessMessage(`Password reset for ${targetName}. Active sessions have been signed out.`);
    },
  });

  const openResetPasswordModal = (target: UserResponse) => {
    resetPasswordMutation.reset();
    setResetClientError(null);
    setResetNewPassword('');
    setShowResetPassword(false);
    setResettingUser(target);
  };

  const handleResetPasswordSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!resettingUser) {
      return;
    }
    setResetClientError(null);
    resetPasswordMutation.reset();

    const violations = getPasswordViolations(resetNewPassword);
    if (violations.length > 0) {
      setResetClientError(violations[0]);
      return;
    }

    resetPasswordMutation.mutate({
      id: resettingUser.id,
      newPassword: resetNewPassword,
    });
  };

  const openEditModal = (target: UserResponse) => {
    updateMutation.reset();
    setEditingUser(target);
    setEditName(target.fullName);
    setEditRole(target.role);
    setEditActive(target.active);
  };

  const handleCreateSubmit = (event: FormEvent) => {
    event.preventDefault();
    setCreateClientError(null);
    createMutation.reset();

    if (!newName.trim() || !newEmail.trim()) {
      setCreateClientError('Email and full name are required.');
      return;
    }
    const violations = getPasswordViolations(newPassword);
    if (violations.length > 0) {
      setCreateClientError(violations[0]);
      return;
    }

    createMutation.mutate({
      email: newEmail.trim(),
      fullName: newName.trim(),
      role: newRole,
      password: newPassword,
    });
  };

  const handleEditSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!editingUser) {
      return;
    }

    const payload: { fullName?: string; role?: Role; active?: boolean } = {};
    const trimmed = editName.trim();
    if (trimmed !== editingUser.fullName) {
      payload.fullName = trimmed;
    }
    if (editRole !== editingUser.role) {
      payload.role = editRole;
    }
    if (editActive !== editingUser.active) {
      payload.active = editActive;
    }

    if (Object.keys(payload).length === 0) {
      setEditingUser(null);
      return;
    }

    updateMutation.mutate({ id: editingUser.id, payload });
  };

  const pageData = usersQuery.data;
  const users = pageData?.content ?? [];
  const createApiError = createMutation.error instanceof ApiError ? createMutation.error : null;

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">User Administration</h1>
          <p className="mt-1 text-sm text-slate-500">
            Create Customers, Agents, and Admins; filter, search, change roles, or disable accounts.
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            createMutation.reset();
            setCreateClientError(null);
            setCreateOpen(true);
          }}
          className="inline-flex items-center gap-2 self-start rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700"
        >
          <Plus className="h-4 w-4" />
          New user
        </button>
      </div>

      {/* Filters bar */}
      <div className="grid gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:grid-cols-2 lg:grid-cols-4">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            maxLength={100}
            value={searchInput}
            onChange={(e) => {
              setSearchInput(e.target.value);
              setPage(0);
            }}
            placeholder="Search name or email..."
            aria-label="Search users"
            className="w-full rounded-xl border border-slate-300 py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          />
        </div>

        <select
          aria-label="Filter by role"
          value={roleFilter}
          onChange={(e) => {
            setRoleFilter(e.target.value as Role | 'ALL');
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="ALL">All roles</option>
          <option value="CUSTOMER">Customers</option>
          <option value="AGENT">Agents</option>
          <option value="ADMIN">Admins</option>
        </select>

        <select
          aria-label="Filter by status"
          value={activeFilter}
          onChange={(e) => {
            setActiveFilter(e.target.value as 'ALL' | 'true' | 'false');
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="ALL">All statuses</option>
          <option value="true">Active only</option>
          <option value="false">Disabled only</option>
        </select>

        <select
          aria-label="Sort users"
          value={sort}
          onChange={(e) => {
            setSort(e.target.value);
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="createdAt,desc">Newest first</option>
          <option value="createdAt,asc">Oldest first</option>
          <option value="fullName,asc">Name (A-Z)</option>
          <option value="email,asc">Email (A-Z)</option>
          <option value="role,asc">Role (A-Z)</option>
          <option value="lastLoginAt,desc">Last login (recent)</option>
        </select>
      </div>

      {usersQuery.error && <ErrorAlert error={usersQuery.error} />}

      {/* Table */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs">
        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
            <thead className="bg-slate-50/70">
              <tr className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                <th className="px-5 py-3.5">User</th>
                <th className="px-4 py-3.5">Role</th>
                <th className="px-4 py-3.5">Status</th>
                <th className="px-4 py-3.5">Created</th>
                <th className="px-4 py-3.5">Last Login</th>
                <th className="px-5 py-3.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {usersQuery.isLoading ? (
                <tr>
                  <td colSpan={6} className="px-5 py-10 text-center text-slate-400">
                    Loading users...
                  </td>
                </tr>
              ) : users.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-5 py-10 text-center text-slate-500">
                    No users matched your filters.
                  </td>
                </tr>
              ) : (
                users.map((item) => (
                  <tr key={item.id} className="hover:bg-slate-50/60">
                    <td className="px-5 py-3.5">
                      <div className="flex items-center gap-2">
                        <p className="font-semibold text-slate-900">{item.fullName}</p>
                        {item.id === currentUser?.id && (
                          <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold uppercase text-slate-600">
                            You
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-slate-500">{item.email}</p>
                    </td>
                    <td className="px-4 py-3.5">
                      <RoleBadge role={item.role} />
                    </td>
                    <td className="px-4 py-3.5">
                      <ActiveBadge active={item.active} />
                    </td>
                    <td className="px-4 py-3.5 text-xs text-slate-500">{formatDateTime(item.createdAt)}</td>
                    <td className="px-4 py-3.5 text-xs text-slate-500">{formatDateTime(item.lastLoginAt)}</td>
                    <td className="px-5 py-3.5 text-right">
                      <div className="inline-flex items-center justify-end gap-2">
                        <button
                          type="button"
                          onClick={() => openResetPasswordModal(item)}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                        >
                          <KeyRound className="h-3.5 w-3.5" />
                          Reset Password
                        </button>
                        <button
                          type="button"
                          onClick={() => openEditModal(item)}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                        >
                          <Edit3 className="h-3.5 w-3.5" />
                          Edit
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        {pageData && (
          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-3 text-xs text-slate-600">
            <span>
              Page <strong>{pageData.page + 1}</strong> of <strong>{Math.max(1, pageData.totalPages)}</strong> (
              {pageData.totalElements} total users)
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                Prev
              </button>
              <button
                type="button"
                disabled={pageData.page + 1 >= pageData.totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
              >
                Next
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Create User Modal */}
      <Modal
        open={createOpen}
        title="Create new user"
        description="Creates an active user with the selected role."
        onClose={() => setCreateOpen(false)}
      >
        <form onSubmit={handleCreateSubmit} className="space-y-4" noValidate>
          {createClientError && <ErrorAlert error={new Error(createClientError)} />}
          <ErrorAlert error={createMutation.error} />

          <div>
            <label htmlFor="create-user-name" className="block text-sm font-medium text-slate-700">
              Full name
            </label>
            <input
              id="create-user-name"
              type="text"
              required
              maxLength={100}
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="Ravi Kumar"
              className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
            {createApiError?.fieldError('fullName') && (
              <p className="mt-1 text-xs text-rose-600">{createApiError.fieldError('fullName')}</p>
            )}
          </div>

          <div>
            <label htmlFor="create-user-email" className="block text-sm font-medium text-slate-700">
              Email
            </label>
            <input
              id="create-user-email"
              type="email"
              required
              maxLength={254}
              value={newEmail}
              onChange={(e) => setNewEmail(e.target.value)}
              placeholder="ravi@example.com"
              className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
            {createApiError?.fieldError('email') && (
              <p className="mt-1 text-xs text-rose-600">{createApiError.fieldError('email')}</p>
            )}
          </div>

          <div>
            <label htmlFor="create-user-role" className="block text-sm font-medium text-slate-700">
              Role
            </label>
            <select
              id="create-user-role"
              value={newRole}
              onChange={(e) => setNewRole(e.target.value as Role)}
              className="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            >
              <option value="CUSTOMER">CUSTOMER</option>
              <option value="AGENT">AGENT</option>
              <option value="ADMIN">ADMIN</option>
            </select>
          </div>

          <div>
            <label htmlFor="create-user-password" className="block text-sm font-medium text-slate-700">
              Initial password
            </label>
            <input
              id="create-user-password"
              type="password"
              required
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder="Temporary password"
              className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
            <PasswordRulesHint password={newPassword} />
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="rounded-xl border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={createMutation.isPending}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
            >
              {createMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
              Create user
            </button>
          </div>
        </form>
      </Modal>

      {/* Edit User Modal */}
      <Modal
        open={Boolean(editingUser)}
        title={editingUser ? `Edit ${editingUser.email}` : 'Edit user'}
        description="Changing role or disabling an account immediately revokes all of that user's refresh sessions."
        onClose={() => setEditingUser(null)}
      >
        {editingUser && (
          <form onSubmit={handleEditSubmit} className="space-y-4">
            <ErrorAlert error={updateMutation.error} />

            <div>
              <label htmlFor="edit-user-name" className="block text-sm font-medium text-slate-700">
                Full name
              </label>
              <input
                id="edit-user-name"
                type="text"
                required
                maxLength={100}
                value={editName}
                onChange={(e) => setEditName(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
            </div>

            <div>
              <label htmlFor="edit-user-role" className="block text-sm font-medium text-slate-700">
                Role
              </label>
              <select
                id="edit-user-role"
                value={editRole}
                onChange={(e) => setEditRole(e.target.value as Role)}
                className="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              >
                <option value="CUSTOMER">CUSTOMER</option>
                <option value="AGENT">AGENT</option>
                <option value="ADMIN">ADMIN</option>
              </select>
            </div>

            <label className="flex items-center gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-700">
              <input
                type="checkbox"
                checked={editActive}
                onChange={(e) => setEditActive(e.target.checked)}
                className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
              />
              <span>Account active (uncheck to disable login)</span>
            </label>

            {editingUser.id === currentUser?.id && (
              <p className="text-xs text-slate-500">
                Safety note: The backend prevents demoting or deactivating your own account or the last active admin.
              </p>
            )}

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setEditingUser(null)}
                className="rounded-xl border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={updateMutation.isPending}
                className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                {updateMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
                Save changes
              </button>
            </div>
          </form>
        )}
      </Modal>

      {resetSuccessMessage && (
        <div
          role="status"
          className="flex items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
        >
          <div className="flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
            <span>{resetSuccessMessage}</span>
          </div>
          <button
            type="button"
            onClick={() => setResetSuccessMessage(null)}
            className="text-xs font-medium text-emerald-700 hover:text-emerald-900"
          >
            Dismiss
          </button>
        </div>
      )}

      {/* Reset Password Modal */}
      <Modal
        open={Boolean(resettingUser)}
        title="Reset user password"
        description={
          resettingUser
            ? `Set a new password for ${resettingUser.fullName} (${resettingUser.email}). All active sessions will be signed out.`
            : undefined
        }
        onClose={() => {
          setResettingUser(null);
          setResetNewPassword('');
          setResetClientError(null);
        }}
      >
        {resettingUser && (
          <form onSubmit={handleResetPasswordSubmit} className="space-y-4" noValidate>
            {resetClientError && <ErrorAlert error={new Error(resetClientError)} />}
            <ErrorAlert error={resetPasswordMutation.error} />

            <div>
              <label htmlFor="admin-reset-password" className="block text-sm font-medium text-slate-700">
                New password
              </label>
              <div className="relative mt-1">
                <input
                  id="admin-reset-password"
                  type={showResetPassword ? 'text' : 'password'}
                  autoComplete="new-password"
                  required
                  value={resetNewPassword}
                  onChange={(e) => setResetNewPassword(e.target.value)}
                  placeholder="Enter a strong password"
                  className="block w-full rounded-xl border border-slate-300 px-3 py-2 pr-10 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
                <button
                  type="button"
                  onClick={() => setShowResetPassword((prev) => !prev)}
                  aria-label={showResetPassword ? 'Hide new password' : 'Show new password'}
                  className="absolute inset-y-0 right-0 flex items-center pr-3 text-slate-400 hover:text-slate-600"
                >
                  {showResetPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              <PasswordRulesHint password={resetNewPassword} />
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => {
                  setResettingUser(null);
                  setResetNewPassword('');
                  setResetClientError(null);
                }}
                className="rounded-xl border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={resetPasswordMutation.isPending}
                className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                {resetPasswordMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
                Reset password
              </button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
}
