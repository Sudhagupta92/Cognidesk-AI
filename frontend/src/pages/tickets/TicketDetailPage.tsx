import { useEffect, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, CheckCircle2, Clock, Loader2, RotateCcw, Save, UserCheck, UserX } from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { TicketConversation } from '../../components/TicketConversation';
import { PriorityBadge, TicketStatusBadge } from '../../components/StatusBadge';
import { useAuth } from '../../context/AuthContext';
import { api } from '../../lib/apiClient';
import { formatDateTime, getAllowedNextStatuses, getTicketStatusLabel } from '../../lib/formatters';
import type { Priority, TicketStatus, UpdateTicketRequest } from '../../types/api';

export function TicketDetailPage({ backTo }: { backTo: string }) {
  const { id } = useParams<{ id: string }>();
  const ticketId = Number(id);
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const isStaff = user?.role === 'AGENT' || user?.role === 'ADMIN';
  const isAdmin = user?.role === 'ADMIN';

  const ticketQuery = useQuery({
    queryKey: ['tickets', 'detail', ticketId],
    queryFn: () => api.tickets.get(ticketId),
    enabled: Number.isFinite(ticketId) && ticketId > 0,
  });

  const categoriesQuery = useQuery({
    queryKey: ['categories', 'active'],
    queryFn: () => api.categories.list(false),
    enabled: isStaff,
  });

  const staffUsersQuery = useQuery({
    queryKey: ['users', 'staff-for-assignment'],
    queryFn: async () => {
      const [agents, admins] = await Promise.all([
        api.users.list({ role: 'AGENT', active: 'true', size: 100 }),
        api.users.list({ role: 'ADMIN', active: 'true', size: 100 }),
      ]);
      return [...agents.content, ...admins.content].sort((a, b) => a.fullName.localeCompare(b.fullName));
    },
    enabled: isAdmin,
  });

  const ticket = ticketQuery.data;

  const [statusDraft, setStatusDraft] = useState<TicketStatus>('OPEN');
  const [priorityDraft, setPriorityDraft] = useState<Priority>('MEDIUM');
  const [categoryDraft, setCategoryDraft] = useState<string>('');
  const [assigneeDraft, setAssigneeDraft] = useState<string>('');
  const [savedNotice, setSavedNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!ticket) {
      return;
    }
    setStatusDraft(ticket.status);
    setPriorityDraft(ticket.priority);
    setCategoryDraft(String(ticket.category.id));
    setAssigneeDraft(ticket.assignedAgent ? String(ticket.assignedAgent.id) : 'UNASSIGNED');
  }, [ticket]);

  const invalidateTickets = () => {
    void queryClient.invalidateQueries({ queryKey: ['tickets'] });
  };

  const updateMutation = useMutation({
    mutationFn: (payload: UpdateTicketRequest) => api.tickets.update(ticketId, payload),
    onSuccess: () => {
      invalidateTickets();
      setSavedNotice('Ticket updated.');
    },
  });

  const closeMutation = useMutation({
    mutationFn: () => api.tickets.close(ticketId),
    onSuccess: () => {
      invalidateTickets();
      setSavedNotice('Ticket closed.');
    },
  });

  const reopenMutation = useMutation({
    mutationFn: () => api.tickets.reopen(ticketId),
    onSuccess: () => {
      invalidateTickets();
      setSavedNotice('Ticket reopened.');
    },
  });

  if (ticketQuery.isLoading) {
    return (
      <div className="flex min-h-[40vh] items-center justify-center text-slate-500">
        <Loader2 className="mr-2 h-5 w-5 animate-spin text-indigo-600" />
        Loading ticket...
      </div>
    );
  }

  if (ticketQuery.error || !ticket) {
    return (
      <div className="space-y-4">
        <Link
          to={backTo}
          className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          <ArrowLeft className="h-4 w-4" />
          Back
        </Link>
        <ErrorAlert error={ticketQuery.error ?? new Error('Ticket not found.')} />
      </div>
    );
  }

  const allowedNext = getAllowedNextStatuses(ticket.status);
  const statusOptions = [ticket.status, ...allowedNext];

  const handleStaffSubmit = (event: FormEvent) => {
    event.preventDefault();
    setSavedNotice(null);
    updateMutation.reset();

    const payload: UpdateTicketRequest = {};
    if (statusDraft !== ticket.status) {
      payload.status = statusDraft;
    }
    if (priorityDraft !== ticket.priority) {
      payload.priority = priorityDraft;
    }
    if (categoryDraft && Number(categoryDraft) !== ticket.category.id) {
      payload.categoryId = Number(categoryDraft);
    }
    if (isAdmin) {
      const currentAssignee = ticket.assignedAgent ? String(ticket.assignedAgent.id) : 'UNASSIGNED';
      if (assigneeDraft !== currentAssignee) {
        if (assigneeDraft === 'UNASSIGNED') {
          payload.unassign = true;
        } else {
          payload.assignedAgentId = Number(assigneeDraft);
        }
      }
    }

    if (Object.keys(payload).length === 0) {
      return;
    }
    updateMutation.mutate(payload);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Link
            to={backTo}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            <ArrowLeft className="h-4 w-4" />
            Back
          </Link>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="rounded-lg bg-slate-100 px-2.5 py-0.5 font-mono text-xs font-semibold text-slate-700">
                {ticket.ticketNumber}
              </span>
              <TicketStatusBadge status={ticket.status} />
              <PriorityBadge priority={ticket.priority} />
            </div>
            <h1 className="mt-1.5 text-xl font-bold tracking-tight text-slate-900 sm:text-2xl">{ticket.subject}</h1>
          </div>
        </div>

        {/* Customer actions */}
        {user?.role === 'CUSTOMER' && (
          <div className="flex flex-wrap items-center gap-2">
            {ticket.status === 'RESOLVED' && (
              <button
                type="button"
                disabled={reopenMutation.isPending}
                onClick={() => {
                  setSavedNotice(null);
                  reopenMutation.mutate();
                }}
                className="inline-flex items-center gap-1.5 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2 text-sm font-semibold text-amber-800 hover:bg-amber-100 disabled:opacity-60"
              >
                <RotateCcw className="h-4 w-4" />
                Reopen Ticket
              </button>
            )}
            {ticket.status !== 'CLOSED' && (
              <button
                type="button"
                disabled={closeMutation.isPending}
                onClick={() => {
                  setSavedNotice(null);
                  closeMutation.mutate();
                }}
                className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-60"
              >
                <CheckCircle2 className="h-4 w-4" />
                {ticket.status === 'RESOLVED' ? 'Confirm & Close' : 'Close Ticket'}
              </button>
            )}
          </div>
        )}
      </div>

      {savedNotice && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900">
          <CheckCircle2 className="h-4 w-4 text-emerald-600" />
          <span>{savedNotice}</span>
        </div>
      )}

      <ErrorAlert error={updateMutation.error ?? closeMutation.error ?? reopenMutation.error} />

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Main ticket body */}
        <div className="space-y-6 lg:col-span-2">
          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
            <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500">Description</h2>
            <p className="mt-3 whitespace-pre-wrap text-sm leading-relaxed text-slate-800">{ticket.description}</p>
          </section>

          <TicketConversation ticketId={ticket.id} />

          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
            <div className="flex items-center gap-2">
              <Clock className="h-4 w-4 text-indigo-600" />
              <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500">SLA & Timeline</h2>
            </div>

            <dl className="mt-4 grid gap-4 text-sm sm:grid-cols-2">
              <div>
                <dt className="text-xs text-slate-400">Created At</dt>
                <dd className="mt-0.5 font-medium text-slate-900">{formatDateTime(ticket.createdAt)}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Last Updated</dt>
                <dd className="mt-0.5 font-medium text-slate-900">{formatDateTime(ticket.updatedAt)}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">First Response Due</dt>
                <dd className="mt-0.5 font-medium text-slate-900">{formatDateTime(ticket.firstResponseDueAt)}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Resolution Due</dt>
                <dd className="mt-0.5 font-medium text-slate-900">{formatDateTime(ticket.resolutionDueAt)}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">First Responded</dt>
                <dd className="mt-0.5 font-medium text-slate-900">
                  {ticket.firstRespondedAt ? formatDateTime(ticket.firstRespondedAt) : 'Pending'}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Resolved / Closed</dt>
                <dd className="mt-0.5 font-medium text-slate-900">
                  {ticket.closedAt
                    ? `Closed ${formatDateTime(ticket.closedAt)}`
                    : ticket.resolvedAt
                      ? `Resolved ${formatDateTime(ticket.resolvedAt)}`
                      : 'Active'}
                </dd>
              </div>
            </dl>
          </section>
        </div>

        {/* Metadata & Staff management sidebar */}
        <aside className="space-y-6">
          <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500">Ticket Details</h2>
            <dl className="mt-4 space-y-3 text-sm">
              <div>
                <dt className="text-xs text-slate-400">Category</dt>
                <dd className="mt-0.5 font-medium text-slate-900">{ticket.category.name}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Customer</dt>
                <dd className="mt-0.5 font-medium text-slate-900">{ticket.customer.fullName}</dd>
                <dd className="text-xs text-slate-500">{ticket.customer.email}</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Assigned Agent</dt>
                <dd className="mt-0.5 font-medium text-slate-900">
                  {ticket.assignedAgent ? ticket.assignedAgent.fullName : 'Unassigned'}
                </dd>
                {ticket.assignedAgent && <dd className="text-xs text-slate-500">{ticket.assignedAgent.email}</dd>}
              </div>
            </dl>
          </section>

          {isStaff && (
            <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
              <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500">Manage Ticket</h2>

              {user?.role === 'AGENT' && (
                <div className="mt-3 flex flex-wrap gap-2">
                  {ticket.assignedAgent?.id !== user.id && (
                    <button
                      type="button"
                      disabled={updateMutation.isPending}
                      onClick={() => {
                        setSavedNotice(null);
                        updateMutation.mutate({ assignedAgentId: user.id });
                      }}
                      className="inline-flex items-center gap-1.5 rounded-xl border border-indigo-200 bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100 disabled:opacity-50"
                    >
                      <UserCheck className="h-3.5 w-3.5" />
                      Assign to me
                    </button>
                  )}
                  {ticket.assignedAgent && (
                    <button
                      type="button"
                      disabled={updateMutation.isPending}
                      onClick={() => {
                        setSavedNotice(null);
                        updateMutation.mutate({ unassign: true });
                      }}
                      className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                    >
                      <UserX className="h-3.5 w-3.5" />
                      Unassign
                    </button>
                  )}
                </div>
              )}

              <form onSubmit={handleStaffSubmit} className="mt-4 space-y-4">
                <div>
                  <label htmlFor="manage-status" className="block text-xs font-medium text-slate-700">
                    Status
                  </label>
                  <select
                    id="manage-status"
                    value={statusDraft}
                    disabled={allowedNext.length === 0}
                    onChange={(e) => setStatusDraft(e.target.value as TicketStatus)}
                    className="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20 disabled:bg-slate-100"
                  >
                    {statusOptions.map((st) => (
                      <option key={st} value={st}>
                        {getTicketStatusLabel(st)}
                      </option>
                    ))}
                  </select>
                  {allowedNext.length === 0 && (
                    <p className="mt-1 text-[11px] text-slate-500">Closed tickets cannot transition further.</p>
                  )}
                </div>

                <div>
                  <label htmlFor="manage-priority" className="block text-xs font-medium text-slate-700">
                    Priority
                  </label>
                  <select
                    id="manage-priority"
                    value={priorityDraft}
                    onChange={(e) => setPriorityDraft(e.target.value as Priority)}
                    className="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                  >
                    <option value="LOW">LOW</option>
                    <option value="MEDIUM">MEDIUM</option>
                    <option value="HIGH">HIGH</option>
                    <option value="URGENT">URGENT</option>
                  </select>
                </div>

                <div>
                  <label htmlFor="manage-category" className="block text-xs font-medium text-slate-700">
                    Category
                  </label>
                  <select
                    id="manage-category"
                    value={categoryDraft}
                    onChange={(e) => setCategoryDraft(e.target.value)}
                    className="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                  >
                    {!(categoriesQuery.data ?? []).some((c) => c.id === ticket.category.id) && (
                      <option value={ticket.category.id}>{ticket.category.name} (inactive)</option>
                    )}
                    {(categoriesQuery.data ?? []).map((cat) => (
                      <option key={cat.id} value={cat.id}>
                        {cat.name}
                      </option>
                    ))}
                  </select>
                </div>

                {isAdmin && (
                  <div>
                    <label htmlFor="manage-assignee" className="block text-xs font-medium text-slate-700">
                      Assigned Agent
                    </label>
                    <select
                      id="manage-assignee"
                      value={assigneeDraft}
                      onChange={(e) => setAssigneeDraft(e.target.value)}
                      className="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                    >
                      <option value="UNASSIGNED">Unassigned</option>
                      {(staffUsersQuery.data ?? []).map((staff) => (
                        <option key={staff.id} value={staff.id}>
                          {staff.fullName} ({staff.role})
                        </option>
                      ))}
                    </select>
                  </div>
                )}

                <button
                  type="submit"
                  disabled={updateMutation.isPending}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-indigo-700 disabled:opacity-60"
                >
                  {updateMutation.isPending ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Save className="h-4 w-4" />
                  )}
                  Save changes
                </button>
              </form>
            </section>
          )}
        </aside>
      </div>
    </div>
  );
}
