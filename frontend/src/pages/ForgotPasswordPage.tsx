import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, Eye, EyeOff, KeyRound, LifeBuoy, Loader2, Mail, ShieldCheck } from 'lucide-react';
import { ErrorAlert } from '../components/ErrorAlert';
import { PasswordRulesHint } from '../components/PasswordRulesHint';
import { api } from '../lib/apiClient';
import { getPasswordViolations } from '../lib/formatters';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const OTP_PATTERN = /^\d{6}$/;

type Step = 'email' | 'otp' | 'password' | 'done';

export function ForgotPasswordPage() {
  const [step, setStep] = useState<Step>('email');
  const [email, setEmail] = useState('');
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [infoMessage, setInfoMessage] = useState<string | null>(null);

  const handleRequestOtp = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setInfoMessage(null);

    const trimmedEmail = email.trim();
    if (!trimmedEmail) {
      setError(new Error('Email is required.'));
      return;
    }
    if (!EMAIL_PATTERN.test(trimmedEmail)) {
      setError(new Error('Please enter a valid email address.'));
      return;
    }

    setSubmitting(true);
    try {
      const response = await api.auth.requestPasswordResetOtp({ email: trimmedEmail });
      setEmail(trimmedEmail);
      setInfoMessage(
        response.message || 'If an account with that email exists, a 6-digit verification code has been sent.',
      );
      setStep('otp');
    } catch (err) {
      setError(err);
    } finally {
      setSubmitting(false);
    }
  };

  const handleVerifyOtp = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);

    const trimmedOtp = otp.trim();
    if (!OTP_PATTERN.test(trimmedOtp)) {
      setError(new Error('Please enter the 6-digit verification code.'));
      return;
    }

    setSubmitting(true);
    try {
      await api.auth.verifyPasswordResetOtp({ email: email.trim(), otp: trimmedOtp });
      setOtp(trimmedOtp);
      setStep('password');
    } catch (err) {
      setError(err);
    } finally {
      setSubmitting(false);
    }
  };

  const handleResetPassword = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);

    const violations = getPasswordViolations(newPassword);
    if (violations.length > 0) {
      setError(new Error(violations[0]));
      return;
    }
    if (newPassword !== confirmPassword) {
      setError(new Error('New password and confirmation do not match.'));
      return;
    }

    setSubmitting(true);
    try {
      const response = await api.auth.resetPasswordWithOtp({
        email: email.trim(),
        otp: otp.trim(),
        newPassword,
        confirmPassword,
      });
      setNewPassword('');
      setConfirmPassword('');
      setOtp('');
      setInfoMessage(response.message || 'Password has been reset successfully.');
      setStep('done');
    } catch (err) {
      setError(err);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-slate-50 via-white to-indigo-50/40 px-4 py-10">
      <div className="w-full max-w-md space-y-5">
        <div className="rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-indigo-600 text-white shadow-xs">
              {step === 'otp' ? (
                <ShieldCheck className="h-5 w-5" />
              ) : step === 'password' || step === 'done' ? (
                <KeyRound className="h-5 w-5" />
              ) : (
                <LifeBuoy className="h-5 w-5" />
              )}
            </div>
            <div>
              <h1 className="text-xl font-bold tracking-tight text-slate-900">Forgot your password?</h1>
              <p className="text-xs text-slate-500">Cognidesk AI email OTP recovery</p>
            </div>
          </div>

          {step === 'email' && (
            <form onSubmit={(e) => void handleRequestOtp(e)} className="mt-6 space-y-4" noValidate>
              <p className="text-sm text-slate-600">
                Enter your registered email address to receive a 6-digit verification code valid for 5 minutes.
              </p>

              <ErrorAlert error={error} />

              <div>
                <label htmlFor="otp-email" className="block text-sm font-medium text-slate-700">
                  Email address
                </label>
                <div className="relative mt-1.5">
                  <Mail className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    id="otp-email"
                    type="email"
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="you@example.com"
                    className="w-full rounded-xl border border-slate-200 bg-slate-50/50 py-2.5 pr-3.5 pl-10 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-500 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
                {submitting ? 'Sending code...' : 'Send verification code'}
              </button>
            </form>
          )}

          {step === 'otp' && (
            <form onSubmit={(e) => void handleVerifyOtp(e)} className="mt-6 space-y-4" noValidate>
              {infoMessage && (
                <div
                  role="status"
                  className="rounded-xl border border-indigo-200 bg-indigo-50 px-4 py-3 text-xs text-indigo-900"
                >
                  {infoMessage}
                </div>
              )}

              <ErrorAlert error={error} />

              <div>
                <label htmlFor="otp-code" className="block text-sm font-medium text-slate-700">
                  6-digit verification code
                </label>
                <input
                  id="otp-code"
                  type="text"
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  maxLength={6}
                  value={otp}
                  onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
                  placeholder="123456"
                  className="mt-1.5 w-full rounded-xl border border-slate-200 bg-slate-50/50 px-3.5 py-2.5 text-center font-mono text-lg tracking-widest text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-500 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
                {submitting ? 'Verifying...' : 'Verify code'}
              </button>

              <div className="flex items-center justify-between text-xs">
                <button
                  type="button"
                  onClick={() => {
                    setError(null);
                    setOtp('');
                    setStep('email');
                  }}
                  className="font-medium text-slate-600 hover:text-slate-900"
                >
                  Change email
                </button>
                <button
                  type="button"
                  disabled={submitting}
                  onClick={(e) => void handleRequestOtp(e)}
                  className="font-semibold text-indigo-600 hover:text-indigo-500 disabled:opacity-50"
                >
                  Resend code
                </button>
              </div>
            </form>
          )}

          {step === 'password' && (
            <form onSubmit={(e) => void handleResetPassword(e)} className="mt-6 space-y-4" noValidate>
              <p className="text-sm text-slate-600">Code verified. Choose a strong new password for your account.</p>

              <ErrorAlert error={error} />

              <div>
                <label htmlFor="otp-new-password" className="block text-sm font-medium text-slate-700">
                  New password
                </label>
                <div className="relative mt-1.5">
                  <input
                    id="otp-new-password"
                    type={showNewPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    placeholder="Create a strong password"
                    className="w-full rounded-xl border border-slate-200 bg-slate-50/50 py-2.5 pr-10 pl-3.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                  />
                  <button
                    type="button"
                    onClick={() => setShowNewPassword((prev) => !prev)}
                    aria-label={showNewPassword ? 'Hide new password' : 'Show new password'}
                    className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                  >
                    {showNewPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
                <PasswordRulesHint password={newPassword} />
              </div>

              <div>
                <label htmlFor="otp-confirm-password" className="block text-sm font-medium text-slate-700">
                  Confirm new password
                </label>
                <div className="relative mt-1.5">
                  <input
                    id="otp-confirm-password"
                    type={showConfirmPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder="Re-enter your new password"
                    className="w-full rounded-xl border border-slate-200 bg-slate-50/50 py-2.5 pr-10 pl-3.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((prev) => !prev)}
                    aria-label={showConfirmPassword ? 'Hide confirmation password' : 'Show confirmation password'}
                    className="absolute top-1/2 right-3 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                  >
                    {showConfirmPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-500 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
                {submitting ? 'Resetting password...' : 'Reset password'}
              </button>
            </form>
          )}

          {step === 'done' && (
            <div className="mt-6 space-y-4">
              <div
                role="status"
                className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3.5 text-sm text-emerald-900"
              >
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
                <div>
                  <p className="font-medium">{infoMessage}</p>
                  <p className="mt-1 text-xs text-emerald-800">
                    All existing sessions have been signed out. You can now sign in with your new password.
                  </p>
                </div>
              </div>
              <Link
                to="/login"
                className="inline-flex w-full items-center justify-center rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-500"
              >
                Sign in with new password
              </Link>
            </div>
          )}

          {step !== 'done' && (
            <p className="mt-6 text-center text-sm text-slate-600">
              Remember your password?{' '}
              <Link to="/login" className="font-semibold text-indigo-600 hover:text-indigo-500">
                Back to sign in
              </Link>
            </p>
          )}
        </div>
      </div>
    </div>
  );
}
