import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Clock, Loader2, Send } from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { PriorityBadge } from '../../components/StatusBadge';
import { api, ApiError } from '../../lib/apiClient';
import { formatDurationMinutes } from '../../lib/formatters';
import type { Priority } from '../../types/api';

const PRIORITIES: { value: Priority; label: string; hint: string }[] = [
  { value: 'LOW', label: 'Low', hint: 'General question or minor inconvenience' },
  { value: 'MEDIUM', label: 'Medium', hint: 'Standard issue affecting normal work' },
  { value: 'HIGH', label: 'High', hint: 'Important workflow blocked' },
  { value: 'URGENT', label: 'Urgent', hint: 'Critical outage or immediate blocker' },
];

export function CreateTicketPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const categoriesQuery = useQuery({
    queryKey: ['categories', 'active'],
    queryFn: () => api.categories.list(false),
  });

  const slaQuery = useQuery({
    queryKey: ['sla-policies'],
    queryFn: api.slaPolicies.list,
  });

  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');
  const [categoryId, setCategoryId] = useState<string>('');
  const [priority, setPriority] = useState<Priority>('MEDIUM');
  const [clientError, setClientError] = useState<string | null>(null);

  useEffect(() => {
    if (!categoryId && categoriesQuery.data && categoriesQuery.data.length > 0) {
      setCategoryId(String(categoriesQuery.data[0].id));
    }
  }, [categoriesQuery.data, categoryId]);

  const selectedSla = useMemo(() => {
    return (slaQuery.data ?? []).find((p) => p.priority === priority);
  }, [slaQuery.data, priority]);

  const createMutation = useMutation({
    mutationFn: api.tickets.create,
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['tickets'] });
      navigate(`/customer/tickets/${created.id}`, { replace: true });
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    setClientError(null);
    createMutation.reset();

    if (!subject.trim()) {
      setClientError('Subject is required.');
      return;
    }
    if (!description.trim()) {
      setClientError('Description is required.');
      return;
    }
    if (!categoryId) {
      setClientError('Please select a category.');
      return;
    }

    createMutation.mutate({
      subject: subject.trim(),
      description: description.trim(),
      categoryId: Number(categoryId),
      priority,
    });
  };

  const apiError = createMutation.error instanceof ApiError ? createMutation.error : null;

  return (
    <div className="space-y-6">
      <div className="flex items-center gap-3">
        <Link
          to="/customer/tickets"
          className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          <ArrowLeft className="h-4 w-4" />
          My Tickets
        </Link>
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Create Support Ticket</h1>
          <p className="text-sm text-slate-500">Submit a new support request and receive an HD ticket number.</p>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <form
          onSubmit={handleSubmit}
          noValidate
          className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs lg:col-span-2"
        >
          {clientError && <ErrorAlert error={new Error(clientError)} />}
          <ErrorAlert error={createMutation.error} />

          <div>
            <label htmlFor="ticket-subject" className="block text-sm font-medium text-slate-700">
              Subject
            </label>
            <input
              id="ticket-subject"
              type="text"
              required
              maxLength={200}
              value={subject}
              onChange={(e) => setSubject(e.target.value)}
              placeholder="Short summary of your issue"
              className="mt-1.5 block w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
            {apiError?.fieldError('subject') && (
              <p className="mt-1 text-xs text-rose-600">{apiError.fieldError('subject')}</p>
            )}
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="ticket-category" className="block text-sm font-medium text-slate-700">
                Category
              </label>
              <select
                id="ticket-category"
                value={categoryId}
                onChange={(e) => setCategoryId(e.target.value)}
                disabled={categoriesQuery.isLoading}
                className="mt-1.5 block w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              >
                {(categoriesQuery.data ?? []).map((cat) => (
                  <option key={cat.id} value={cat.id}>
                    {cat.name}
                  </option>
                ))}
              </select>
              {apiError?.fieldError('categoryId') && (
                <p className="mt-1 text-xs text-rose-600">{apiError.fieldError('categoryId')}</p>
              )}
            </div>

            <div>
              <label htmlFor="ticket-priority" className="block text-sm font-medium text-slate-700">
                Priority
              </label>
              <select
                id="ticket-priority"
                value={priority}
                onChange={(e) => setPriority(e.target.value as Priority)}
                className="mt-1.5 block w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              >
                {PRIORITIES.map((p) => (
                  <option key={p.value} value={p.value}>
                    {p.label} — {p.hint}
                  </option>
                ))}
              </select>
              {apiError?.fieldError('priority') && (
                <p className="mt-1 text-xs text-rose-600">{apiError.fieldError('priority')}</p>
              )}
            </div>
          </div>

          <div>
            <label htmlFor="ticket-description" className="block text-sm font-medium text-slate-700">
              Description
            </label>
            <textarea
              id="ticket-description"
              required
              rows={6}
              maxLength={5000}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Include steps to reproduce, error messages, or relevant context..."
              className="mt-1.5 block w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
            <div className="mt-1 flex items-center justify-between text-xs text-slate-400">
              <span>{apiError?.fieldError('description') ?? ''}</span>
              <span>{description.length} / 5000</span>
            </div>
          </div>

          <div className="flex items-center justify-end gap-3 pt-2">
            <Link
              to="/customer/tickets"
              className="rounded-xl border border-slate-200 px-4 py-2.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </Link>
            <button
              type="submit"
              disabled={createMutation.isPending || categoriesQuery.isLoading}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 disabled:opacity-60"
            >
              {createMutation.isPending ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <Send className="h-4 w-4" />
              )}
              <span>{createMutation.isPending ? 'Submitting...' : 'Submit Ticket'}</span>
            </button>
          </div>
        </form>

        {/* Live SLA preview */}
        <aside className="space-y-4">
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                <Clock className="h-4 w-4 text-indigo-600" />
                <span>Expected SLA Target</span>
              </div>
              <PriorityBadge priority={priority} />
            </div>

            {selectedSla ? (
              <dl className="mt-4 space-y-2.5 text-sm">
                <div className="flex items-center justify-between">
                  <dt className="text-slate-500">First response</dt>
                  <dd className="font-semibold text-slate-900">
                    {formatDurationMinutes(selectedSla.firstResponseMinutes)}
                  </dd>
                </div>
                <div className="flex items-center justify-between">
                  <dt className="text-slate-500">Resolution target</dt>
                  <dd className="font-semibold text-slate-900">
                    {formatDurationMinutes(selectedSla.resolutionMinutes)}
                  </dd>
                </div>
              </dl>
            ) : (
              <p className="mt-3 text-xs text-slate-500">Loading SLA targets...</p>
            )}
          </div>
        </aside>
      </div>
    </div>
  );
}
