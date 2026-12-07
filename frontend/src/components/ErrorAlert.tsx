import { AlertCircle } from 'lucide-react';
import { ApiError } from '../lib/apiClient';

interface ErrorAlertProps {
  error: unknown;
  className?: string;
}

export function ErrorAlert({ error, className = '' }: ErrorAlertProps) {
  if (!error) {
    return null;
  }

  let message = 'Something went wrong. Please try again.';
  let code: string | undefined;
  let fieldErrors: { field: string; message: string }[] = [];
  let retryAfterSeconds: number | undefined;

  if (error instanceof ApiError) {
    message = error.detail;
    code = error.code;
    fieldErrors = error.errors;
    retryAfterSeconds = error.retryAfterSeconds;
  } else if (error instanceof Error) {
    message = error.message;
  }

  return (
    <div
      role="alert"
      className={`rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-900 ${className}`}
    >
      <div className="flex items-start gap-2.5">
        <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <p className="font-medium">{message}</p>
            {code && (
              <span className="rounded bg-rose-100 px-1.5 py-0.5 font-mono text-[11px] font-medium text-rose-700">
                {code}
              </span>
            )}
          </div>
          {retryAfterSeconds !== undefined && (
            <p className="mt-1 text-xs text-rose-700">
              Rate limit active — please wait {retryAfterSeconds} seconds before retrying.
            </p>
          )}
          {fieldErrors.length > 0 && (
            <ul className="mt-2 list-disc space-y-0.5 pl-4 text-xs text-rose-800">
              {fieldErrors.map((err, index) => (
                <li key={`${err.field}-${index}`}>
                  <span className="font-semibold">{err.field}:</span> {err.message}
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
}
