import { useState, type FormEvent } from 'react';
import { CheckCircle2, KeyRound, Loader2, RefreshCw, Shield } from 'lucide-react';
import { ErrorAlert } from '../components/ErrorAlert';
import { PasswordRulesHint } from '../components/PasswordRulesHint';
import { ActiveBadge, RoleBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/apiClient';
import { formatDateTime, getPasswordViolations } from '../lib/formatters';

export function AccountPage() {
  const { user, refreshUser } = useAuth();
  const [refreshingProfile, setRefreshingProfile] = useState(false);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<unknown>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  if (!user) {
    return null;
  }

  const handleRefreshProfile = async () => {
    setRefreshingProfile(true);
    try {
      await refreshUser();
    } finally {
      setRefreshingProfile(false);
    }
  };

  const handleChangePassword = async (event: FormEvent) => {
    event.preventDefault();
    setFormError(null);
    setSuccessMessage(null);

    if (!currentPassword) {
      setFormError(new Error('Current password is required.'));
      return;
    }
    const violations = getPasswordViolations(newPassword);
    if (violations.length > 0) {
      setFormError(new Error(violations[0]));
      return;
    }
    if (newPassword !== confirmPassword) {
      setFormError(new Error('New password and confirmation do not match.'));
      return;
    }

    setSubmitting(true);
    try {
      await api.auth.changePassword({ currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setSuccessMessage('Password updated. Any other active sessions on other devices have been signed out.');
    } catch (err) {
      setFormError(err);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Account & Security</h1>
        <p className="mt-1 text-sm text-slate-500">
          Inspect your account record from <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs">/api/v1/auth/me</code> and manage your password.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        {/* Profile card */}
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex items-center justify-between gap-4 border-b border-slate-100 pb-4">
            <div className="flex items-center gap-3">
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600">
                <Shield className="h-5 w-5" />
              </div>
              <div>
                <h2 className="text-base font-semibold text-slate-900">Profile Details</h2>
                <p className="text-xs text-slate-500">Loaded from the database</p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => void handleRefreshProfile()}
              disabled={refreshingProfile}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-60"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${refreshingProfile ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>

          <dl className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">User ID</dt>
              <dd className="mt-1 font-mono text-sm font-medium text-slate-900">#{user.id}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">Role</dt>
              <dd className="mt-1">
                <RoleBadge role={user.role} />
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">Full Name</dt>
              <dd className="mt-1 text-sm font-medium text-slate-900">{user.fullName}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">Status</dt>
              <dd className="mt-1">
                <ActiveBadge active={user.active} />
              </dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">Email</dt>
              <dd className="mt-1 text-sm font-medium text-slate-900">{user.email}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">Created At</dt>
              <dd className="mt-1 text-sm text-slate-700">{formatDateTime(user.createdAt)}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium uppercase tracking-wide text-slate-400">Last Login</dt>
              <dd className="mt-1 text-sm text-slate-700">{formatDateTime(user.lastLoginAt)}</dd>
            </div>
          </dl>
        </section>

        {/* Change password card */}
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex items-center gap-3 border-b border-slate-100 pb-4">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-amber-50 text-amber-600">
              <KeyRound className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-semibold text-slate-900">Change Password</h2>
              <p className="text-xs text-slate-500">Keeps this session active and ends all other sessions</p>
            </div>
          </div>

          <form onSubmit={(e) => void handleChangePassword(e)} className="mt-5 space-y-4" noValidate>
            <ErrorAlert error={formError} />

            {successMessage && (
              <div className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900">
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
                <p>{successMessage}</p>
              </div>
            )}

            <div>
              <label htmlFor="current-password" className="block text-sm font-medium text-slate-700">
                Current password
              </label>
              <input
                id="current-password"
                type="password"
                autoComplete="current-password"
                required
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
            </div>

            <div>
              <label htmlFor="new-password" className="block text-sm font-medium text-slate-700">
                New password
              </label>
              <input
                id="new-password"
                type="password"
                autoComplete="new-password"
                required
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
              <PasswordRulesHint password={newPassword} />
            </div>

            <div>
              <label htmlFor="confirm-password" className="block text-sm font-medium text-slate-700">
                Confirm new password
              </label>
              <input
                id="confirm-password"
                type="password"
                autoComplete="new-password"
                required
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-indigo-700 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
              <span>{submitting ? 'Updating...' : 'Update password'}</span>
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}
