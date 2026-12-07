import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Clock, Headphones, Search, Sparkles, Ticket, UserCog } from 'lucide-react';
import { BackendStatusCard } from '../components/BackendStatusCard';
import { ErrorAlert } from '../components/ErrorAlert';
import { PriorityBadge, RoleBadge, TicketStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/apiClient';
import { formatDateTime, formatDurationMinutes, getPriorityRank } from '../lib/formatters';

export function AgentDashboardPage() {
  const { user } = useAuth();
  const [search, setSearch] = useState('');

  const categoriesQuery = useQuery({
    queryKey: ['categories', 'active'],
    queryFn: () => api.categories.list(false),
  });

  const slaQuery = useQuery({
    queryKey: ['sla-policies'],
    queryFn: api.slaPolicies.list,
  });

  const openTicketsQuery = useQuery({
    queryKey: ['tickets', 'agent-open-count'],
    queryFn: () => api.tickets.list({ status: 'OPEN', size: 1 }),
  });

  const myTicketsQuery = useQuery({
    queryKey: ['tickets', 'agent-mine-preview'],
    queryFn: () => api.tickets.list({ assignedToMe: true, size: 5, sort: 'resolutionDueAt,asc' }),
  });

  const sortedPolicies = useMemo(() => {
    return [...(slaQuery.data ?? [])].sort(
      (a, b) => getPriorityRank(a.priority) - getPriorityRank(b.priority),
    );
  }, [slaQuery.data]);

  const urgentPolicy = sortedPolicies.find((p) => p.priority === 'URGENT');

  const filteredCategories = useMemo(() => {
    const items = categoriesQuery.data ?? [];
    const term = search.trim().toLowerCase();
    if (!term) {
      return items;
    }
    return items.filter(
      (cat) => cat.name.toLowerCase().includes(term) || cat.description.toLowerCase().includes(term),
    );
  }, [categoriesQuery.data, search]);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Agent Workspace</h1>
          <p className="mt-1 text-sm text-slate-500">
            Operational SLA benchmarks and routing category definitions for support agents.
          </p>
        </div>
        <div className="flex flex-wrap gap-2 self-start">
          <Link
            to="/assistant"
            className="inline-flex items-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50 px-4 py-2 text-sm font-semibold text-indigo-700 shadow-xs hover:bg-indigo-100"
          >
            <Sparkles className="h-4 w-4" />
            Ask AI Assistant
          </Link>
          <Link
            to="/agent/tickets"
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700"
          >
            <Ticket className="h-4 w-4" />
            Open Ticket Queue
          </Link>
          <Link
            to="/account"
            className="inline-flex items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 shadow-xs hover:bg-slate-50"
          >
            <UserCog className="h-4 w-4 text-sky-600" />
            Account & Security
          </Link>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium uppercase tracking-wide text-slate-500">Agent Identity</span>
            {user && <RoleBadge role={user.role} />}
          </div>
          <p className="mt-2 truncate text-base font-semibold text-slate-900">{user?.fullName}</p>
          <p className="mt-1 truncate text-xs text-slate-500">{user?.email}</p>
        </div>

        <Link
          to="/agent/tickets"
          className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-300"
        >
          <div className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-slate-500">
            <Ticket className="h-4 w-4 text-indigo-600" />
            Open Tickets
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {openTicketsQuery.isLoading ? '...' : (openTicketsQuery.data?.totalElements ?? 0)}
          </p>
          <p className="mt-1 text-xs font-medium text-indigo-600">
            {myTicketsQuery.data?.totalElements ?? 0} assigned to you →
          </p>
        </Link>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <div className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-slate-500">
            <Headphones className="h-4 w-4 text-rose-600" />
            Urgent First Reply SLA
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {slaQuery.isLoading
              ? '...'
              : urgentPolicy
                ? formatDurationMinutes(urgentPolicy.firstResponseMinutes)
                : 'N/A'}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {categoriesQuery.data?.length ?? 0} active categories
          </p>
        </div>

        <BackendStatusCard />
      </div>

      {/* Assigned to me preview */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
        <div className="flex items-center justify-between gap-3">
          <div>
            <h2 className="text-lg font-semibold text-slate-900">My Assigned Queue</h2>
            <p className="text-xs text-slate-500">Tickets assigned to you, ordered by earliest SLA resolution due</p>
          </div>
          <Link to="/agent/tickets" className="text-xs font-semibold text-indigo-600 hover:text-indigo-500">
            Open full queue
          </Link>
        </div>

        {myTicketsQuery.error && <ErrorAlert error={myTicketsQuery.error} className="mt-4" />}

        <div className="mt-4 divide-y divide-slate-100">
          {myTicketsQuery.isLoading ? (
            <p className="py-4 text-sm text-slate-400">Loading assigned tickets...</p>
          ) : (myTicketsQuery.data?.content.length ?? 0) === 0 ? (
            <p className="py-4 text-sm text-slate-500">
              No tickets assigned to you yet. Open the full ticket queue to pick up open requests.
            </p>
          ) : (
            (myTicketsQuery.data?.content ?? []).map((ticket) => (
              <Link
                key={ticket.id}
                to={`/agent/tickets/${ticket.id}`}
                className="flex flex-col gap-2 py-3 transition hover:bg-slate-50/70 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-xs font-semibold text-slate-500">{ticket.ticketNumber}</span>
                    <span className="truncate text-sm font-semibold text-slate-900">{ticket.subject}</span>
                  </div>
                  <p className="mt-0.5 text-xs text-slate-500">
                    {ticket.customer.fullName} · {ticket.category.name} · Due {formatDateTime(ticket.resolutionDueAt)}
                  </p>
                </div>
                <div className="flex shrink-0 items-center gap-2">
                  <PriorityBadge priority={ticket.priority} />
                  <TicketStatusBadge status={ticket.status} />
                </div>
              </Link>
            ))
          )}
        </div>
      </section>

      {/* SLA Playbook Table */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
        <div className="flex items-center gap-2.5">
          <Clock className="h-5 w-5 text-sky-600" />
          <div>
            <h2 className="text-lg font-semibold text-slate-900">SLA Response & Resolution Benchmarks</h2>
            <p className="text-xs text-slate-500">Wall-clock targets enforced across ticket priorities</p>
          </div>
        </div>

        {slaQuery.error && <ErrorAlert error={slaQuery.error} className="mt-4" />}

        <div className="mt-4 overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
            <thead>
              <tr className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                <th className="py-3 pr-4">Priority</th>
                <th className="px-4 py-3">First Public Response</th>
                <th className="px-4 py-3">Resolution Target</th>
                <th className="pl-4 py-3">Last Updated</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {slaQuery.isLoading ? (
                <tr>
                  <td colSpan={4} className="py-6 text-center text-slate-400">
                    Loading SLA policies...
                  </td>
                </tr>
              ) : (
                sortedPolicies.map((policy) => (
                  <tr key={policy.priority} className="hover:bg-slate-50/70">
                    <td className="py-3.5 pr-4">
                      <PriorityBadge priority={policy.priority} />
                    </td>
                    <td className="px-4 py-3.5 font-medium text-slate-900">
                      {formatDurationMinutes(policy.firstResponseMinutes)}{' '}
                      <span className="text-xs font-normal text-slate-400">
                        ({policy.firstResponseMinutes} min)
                      </span>
                    </td>
                    <td className="px-4 py-3.5 font-medium text-slate-900">
                      {formatDurationMinutes(policy.resolutionMinutes)}{' '}
                      <span className="text-xs font-normal text-slate-400">({policy.resolutionMinutes} min)</span>
                    </td>
                    <td className="pl-4 py-3.5 text-xs text-slate-500">{formatDateTime(policy.updatedAt)}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      {/* Active Categories Reference */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-lg font-semibold text-slate-900">Active Category Scope Guide</h2>
            <p className="text-xs text-slate-500">
              Definitions maintained by administrators for classifying incoming requests
            </p>
          </div>
          <div className="relative w-full sm:w-72">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Filter categories..."
              aria-label="Filter categories"
              className="w-full rounded-xl border border-slate-300 py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
          </div>
        </div>

        {categoriesQuery.error && <ErrorAlert error={categoriesQuery.error} className="mt-4" />}

        <div className="mt-4 divide-y divide-slate-100">
          {categoriesQuery.isLoading ? (
            <p className="py-6 text-center text-sm text-slate-400">Loading categories...</p>
          ) : filteredCategories.length === 0 ? (
            <p className="py-6 text-center text-sm text-slate-500">No active categories match "{search}".</p>
          ) : (
            filteredCategories.map((category) => (
              <div key={category.id} className="flex flex-col gap-1 py-3.5 sm:flex-row sm:items-start sm:justify-between">
                <div>
                  <p className="text-sm font-semibold text-slate-900">{category.name}</p>
                  <p className="mt-0.5 text-xs text-slate-600">
                    {category.description || 'No description provided.'}
                  </p>
                </div>
                <span className="shrink-0 text-[11px] text-slate-400">ID #{category.id}</span>
              </div>
            ))
          )}
        </div>
      </section>
    </div>
  );
}
