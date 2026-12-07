import { useMemo, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Clock, Edit3, Loader2 } from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { Modal } from '../../components/Modal';
import { PriorityBadge } from '../../components/StatusBadge';
import { api } from '../../lib/apiClient';
import { formatDateTime, formatDurationMinutes, getPriorityRank } from '../../lib/formatters';
import type { Priority, SlaPolicyResponse } from '../../types/api';

export function AdminSlaPoliciesPage() {
  const queryClient = useQueryClient();

  const [editing, setEditing] = useState<SlaPolicyResponse | null>(null);
  const [firstResponse, setFirstResponse] = useState('');
  const [resolution, setResolution] = useState('');
  const [clientError, setClientError] = useState<string | null>(null);

  const slaQuery = useQuery({
    queryKey: ['sla-policies'],
    queryFn: api.slaPolicies.list,
  });

  const updateMutation = useMutation({
    mutationFn: ({
      priority,
      firstResponseMinutes,
      resolutionMinutes,
    }: {
      priority: Priority;
      firstResponseMinutes: number;
      resolutionMinutes: number;
    }) => api.slaPolicies.update(priority, { firstResponseMinutes, resolutionMinutes }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['sla-policies'] });
      setEditing(null);
    },
  });

  const sortedPolicies = useMemo(() => {
    return [...(slaQuery.data ?? [])].sort(
      (a, b) => getPriorityRank(a.priority) - getPriorityRank(b.priority),
    );
  }, [slaQuery.data]);

  const openEdit = (policy: SlaPolicyResponse) => {
    updateMutation.reset();
    setClientError(null);
    setEditing(policy);
    setFirstResponse(String(policy.firstResponseMinutes));
    setResolution(String(policy.resolutionMinutes));
  };

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!editing) {
      return;
    }
    setClientError(null);

    const firstNum = Number(firstResponse);
    const resNum = Number(resolution);
    if (!Number.isInteger(firstNum) || !Number.isInteger(resNum)) {
      setClientError('Both values must be whole numbers in minutes.');
      return;
    }
    if (firstNum < 1 || firstNum > 86400 || resNum < 1 || resNum > 86400) {
      setClientError('Minutes must be between 1 and 86400 (60 days).');
      return;
    }
    if (firstNum >= resNum) {
      setClientError('First response minutes must be less than resolution minutes.');
      return;
    }

    updateMutation.mutate({
      priority: editing.priority,
      firstResponseMinutes: firstNum,
      resolutionMinutes: resNum,
    });
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">SLA Policies</h1>
        <p className="mt-1 text-sm text-slate-500">
          Configure wall-clock response and resolution deadlines (1 to 86,400 minutes) per priority.
        </p>
      </div>

      {slaQuery.error && <ErrorAlert error={slaQuery.error} />}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {slaQuery.isLoading
          ? Array.from({ length: 4 }).map((_, i) => (
              <div key={i} className="h-44 animate-pulse rounded-2xl bg-slate-200/70" />
            ))
          : sortedPolicies.map((policy) => (
              <div
                key={policy.priority}
                className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-5 shadow-xs"
              >
                <div>
                  <div className="flex items-center justify-between">
                    <PriorityBadge priority={policy.priority} />
                    <Clock className="h-4 w-4 text-slate-400" />
                  </div>

                  <dl className="mt-4 space-y-2.5 text-sm">
                    <div className="flex items-center justify-between">
                      <dt className="text-slate-500">First response</dt>
                      <dd className="font-semibold text-slate-900">
                        {formatDurationMinutes(policy.firstResponseMinutes)}
                      </dd>
                    </div>
                    <div className="flex items-center justify-between">
                      <dt className="text-slate-500">Resolution</dt>
                      <dd className="font-semibold text-slate-900">
                        {formatDurationMinutes(policy.resolutionMinutes)}
                      </dd>
                    </div>
                    <div className="flex items-center justify-between text-xs text-slate-400">
                      <dt>Raw minutes</dt>
                      <dd className="font-mono">
                        {policy.firstResponseMinutes}m / {policy.resolutionMinutes}m
                      </dd>
                    </div>
                  </dl>
                </div>

                <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-3">
                  <span className="text-[11px] text-slate-400">{formatDateTime(policy.updatedAt)}</span>
                  <button
                    type="button"
                    onClick={() => openEdit(policy)}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    <Edit3 className="h-3.5 w-3.5" />
                    Edit
                  </button>
                </div>
              </div>
            ))}
      </div>

      <Modal
        open={Boolean(editing)}
        title={editing ? `Update ${editing.priority} SLA Policy` : 'Update SLA Policy'}
        description="First response must be strictly less than resolution (max 86400 minutes)."
        onClose={() => setEditing(null)}
      >
        {editing && (
          <form onSubmit={handleSubmit} className="space-y-4">
            {clientError && <ErrorAlert error={new Error(clientError)} />}
            <ErrorAlert error={updateMutation.error} />

            <div>
              <label htmlFor="sla-first" className="block text-sm font-medium text-slate-700">
                First response (minutes)
              </label>
              <input
                id="sla-first"
                type="number"
                min={1}
                max={86400}
                step={1}
                required
                value={firstResponse}
                onChange={(e) => setFirstResponse(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
              {Number(firstResponse) > 0 && Number.isInteger(Number(firstResponse)) && (
                <p className="mt-1 text-xs text-slate-500">
                  Preview: {formatDurationMinutes(Number(firstResponse))}
                </p>
              )}
            </div>

            <div>
              <label htmlFor="sla-resolution" className="block text-sm font-medium text-slate-700">
                Resolution (minutes)
              </label>
              <input
                id="sla-resolution"
                type="number"
                min={2}
                max={86400}
                step={1}
                required
                value={resolution}
                onChange={(e) => setResolution(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
              {Number(resolution) > 0 && Number.isInteger(Number(resolution)) && (
                <p className="mt-1 text-xs text-slate-500">
                  Preview: {formatDurationMinutes(Number(resolution))}
                </p>
              )}
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setEditing(null)}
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
                Save SLA
              </button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
}
