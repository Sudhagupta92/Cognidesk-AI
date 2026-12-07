import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Loader2, RotateCcw, SlidersHorizontal } from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { api } from '../../lib/apiClient';
import { formatDateTime } from '../../lib/formatters';
import type { SettingResponse } from '../../types/api';

function SettingRow({
  setting,
  onSave,
  isSaving,
}: {
  setting: SettingResponse;
  onSave: (key: string, value: string) => void;
  isSaving: boolean;
}) {
  const [draft, setDraft] = useState(String(setting.value));

  useEffect(() => {
    setDraft(String(setting.value));
  }, [setting.value]);

  const isBoolean = setting.type === 'BOOLEAN';
  const boolValue = draft === 'true';
  const isDirty = draft !== String(setting.value);
  const differsFromDefault = String(setting.value) !== String(setting.defaultValue);

  return (
    <div className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-xs sm:flex-row sm:items-center sm:justify-between">
      <div className="space-y-1">
        <div className="flex flex-wrap items-center gap-2">
          <code className="rounded-lg bg-slate-100 px-2 py-0.5 font-mono text-sm font-semibold text-slate-900">
            {setting.key}
          </code>
          <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
            {setting.type}
          </span>
          {setting.overridden && (
            <span className="rounded-full bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700">
              Overridden
            </span>
          )}
        </div>
        <p className="text-sm text-slate-600">{setting.description}</p>
        <p className="text-xs text-slate-400">
          Default: <span className="font-mono text-slate-600">{String(setting.defaultValue)}</span>
          {setting.min !== null && setting.max !== null && (
            <>
              {' '}
              · Allowed: {setting.min} to {setting.max}
            </>
          )}
          {setting.updatedAt && <> · Updated {formatDateTime(setting.updatedAt)}</>}
          {setting.updatedBy !== null && <> by User #{setting.updatedBy}</>}
        </p>
      </div>

      <div className="flex shrink-0 flex-wrap items-center gap-2">
        {isBoolean ? (
          <button
            type="button"
            disabled={isSaving}
            onClick={() => onSave(setting.key, String(!boolValue))}
            aria-pressed={boolValue}
            className={`inline-flex items-center gap-2 rounded-xl border px-3.5 py-2 text-sm font-semibold transition disabled:opacity-60 ${
              boolValue
                ? 'border-indigo-200 bg-indigo-50 text-indigo-700 hover:bg-indigo-100'
                : 'border-slate-200 bg-slate-50 text-slate-700 hover:bg-slate-100'
            }`}
          >
            {isSaving ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : (
              <span className={`h-2.5 w-2.5 rounded-full ${boolValue ? 'bg-indigo-600' : 'bg-slate-400'}`} />
            )}
            <span>{boolValue ? 'Enabled (true)' : 'Disabled (false)'}</span>
          </button>
        ) : (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              onSave(setting.key, draft);
            }}
            className="flex items-center gap-2"
          >
            <input
              type="number"
              min={setting.min ?? undefined}
              max={setting.max ?? undefined}
              step={1}
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
              aria-label={setting.key}
              className="w-24 rounded-xl border border-slate-300 px-3 py-2 text-sm font-medium text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
            <button
              type="submit"
              disabled={isSaving || !isDirty}
              className="inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-3.5 py-2 text-sm font-semibold text-white transition hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-50"
            >
              {isSaving ? <Loader2 className="h-4 w-4 animate-spin" /> : <Check className="h-4 w-4" />}
              Save
            </button>
          </form>
        )}

        {differsFromDefault && (
          <button
            type="button"
            disabled={isSaving}
            onClick={() => onSave(setting.key, String(setting.defaultValue))}
            title="Set back to default value"
            className="inline-flex items-center gap-1 rounded-xl border border-slate-200 px-2.5 py-2 text-xs font-medium text-slate-600 hover:bg-slate-50 disabled:opacity-50"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            Default
          </button>
        )}
      </div>
    </div>
  );
}

export function AdminSettingsPage() {
  const queryClient = useQueryClient();
  const [savingKey, setSavingKey] = useState<string | null>(null);

  const settingsQuery = useQuery({
    queryKey: ['settings'],
    queryFn: api.settings.list,
  });

  const updateMutation = useMutation({
    mutationFn: ({ key, value }: { key: string; value: string }) => api.settings.update(key, { value }),
    onMutate: ({ key }) => {
      setSavingKey(key);
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['settings'] });
    },
    onSettled: () => {
      setSavingKey(null);
    },
  });

  return (
    <div className="space-y-6">
      <div className="flex items-start gap-3">
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600">
          <SlidersHorizontal className="h-5 w-5" />
        </div>
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">System Settings</h1>
          <p className="mt-1 text-sm text-slate-500">
            Update runtime helpdesk behavior settings backed by `/api/v1/settings`.
          </p>
        </div>
      </div>

      {settingsQuery.error && <ErrorAlert error={settingsQuery.error} />}
      {updateMutation.error && <ErrorAlert error={updateMutation.error} />}

      <div className="space-y-4">
        {settingsQuery.isLoading ? (
          Array.from({ length: 3 }).map((_, idx) => (
            <div key={idx} className="h-28 animate-pulse rounded-2xl bg-slate-200/70" />
          ))
        ) : (
          (settingsQuery.data ?? []).map((setting) => (
            <SettingRow
              key={setting.key}
              setting={setting}
              isSaving={savingKey === setting.key}
              onSave={(key, value) => {
                updateMutation.reset();
                updateMutation.mutate({ key, value });
              }}
            />
          ))
        )}
      </div>
    </div>
  );
}
