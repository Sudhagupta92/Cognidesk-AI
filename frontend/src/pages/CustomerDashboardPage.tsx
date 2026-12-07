import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Clock, FolderKanban, Info, Plus, Search, Sparkles, Ticket, UserCheck } from 'lucide-react';
import { BackendStatusCard } from '../components/BackendStatusCard';
import { ErrorAlert } from '../components/ErrorAlert';
import { PriorityBadge, RoleBadge, TicketStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/apiClient';
import { formatDateTime, formatDurationMinutes, getPriorityRank } from '../lib/formatters';

export function CustomerDashboardPage() {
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

  const recentTicketsQuery = useQuery({
    queryKey: ['tickets', 'customer-recent'],
    queryFn: () => api.tickets.list({ size: 5, sort: 'createdAt,desc' }),
  });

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

  const sortedPolicies = useMemo(() => {
    return [...(slaQuery.data ?? [])].sort(
      (a, b) => getPriorityRank(a.priority) - getPriorityRank(b.priority),
    );
  }, [slaQuery.data]);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Welcome, {user?.fullName ?? 'Customer'}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Browse active support categories and service-level response targets for your organization.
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
            to="/customer/tickets/new"
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700"
          >
            <Plus className="h-4 w-4" />
            Create Ticket
          </Link>
          <Link
            to="/customer/tickets"
            className="inline-flex items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 shadow-xs hover:bg-slate-50"
          >
            <Ticket className="h-4 w-4 text-indigo-600" />
            My Tickets
          </Link>
          <Link
            to="/account"
            className="inline-flex items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 shadow-xs hover:bg-slate-50"
          >
            <UserCheck className="h-4 w-4 text-indigo-600" />
            Account & Security
          </Link>
        </div>
      </div>

      {/* Top info grid */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <div className="flex items-center justify-between">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Your Account</p>
            {user && <RoleBadge role={user.role} />}
          </div>
          <p className="mt-2 truncate text-base font-semibold text-slate-900">{user?.email}</p>
          <p className="mt-1 text-xs text-slate-500">Member since {formatDateTime(user?.createdAt)}</p>
        </div>

        <Link
          to="/customer/tickets"
          className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-300"
        >
          <div className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-slate-500">
            <Ticket className="h-4 w-4 text-indigo-600" />
            My Tickets
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {recentTicketsQuery.isLoading ? '...' : (recentTicketsQuery.data?.totalElements ?? 0)}
          </p>
          <p className="mt-1 text-xs text-indigo-600 font-medium">View & track tickets →</p>
        </Link>

        <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <div className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-slate-500">
            <FolderKanban className="h-4 w-4 text-indigo-600" />
            Active Categories
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {categoriesQuery.isLoading ? '...' : (categoriesQuery.data?.length ?? 0)}
          </p>
          <p className="mt-1 text-xs text-slate-500">Available support topic areas</p>
        </div>

        <BackendStatusCard />
      </div>

      {/* Recent tickets */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
        <div className="flex items-center justify-between gap-3">
          <div>
            <h2 className="text-lg font-semibold text-slate-900">My Recent Tickets</h2>
            <p className="text-xs text-slate-500">Latest requests submitted from your account</p>
          </div>
          <Link to="/customer/tickets" className="text-xs font-semibold text-indigo-600 hover:text-indigo-500">
            View all
          </Link>
        </div>

        {recentTicketsQuery.error && <ErrorAlert error={recentTicketsQuery.error} className="mt-4" />}

        <div className="mt-4 divide-y divide-slate-100">
          {recentTicketsQuery.isLoading ? (
            <p className="py-4 text-sm text-slate-400">Loading your tickets...</p>
          ) : (recentTicketsQuery.data?.content.length ?? 0) === 0 ? (
            <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-200 py-8 text-center">
              <p className="text-sm font-medium text-slate-700">You have not created any tickets yet.</p>
              <Link
                to="/customer/tickets/new"
                className="mt-3 inline-flex items-center gap-1.5 rounded-xl bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-700"
              >
                <Plus className="h-3.5 w-3.5" />
                Create your first ticket
              </Link>
            </div>
          ) : (
            (recentTicketsQuery.data?.content ?? []).map((ticket) => (
              <Link
                key={ticket.id}
                to={`/customer/tickets/${ticket.id}`}
                className="flex flex-col gap-2 py-3 transition hover:bg-slate-50/70 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-xs font-semibold text-slate-500">{ticket.ticketNumber}</span>
                    <span className="truncate text-sm font-semibold text-slate-900">{ticket.subject}</span>
                  </div>
                  <p className="mt-0.5 text-xs text-slate-500">
                    {ticket.category.name} · Created {formatDateTime(ticket.createdAt)}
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

      {/* Info banner */}
      <div className="flex items-start gap-3 rounded-2xl border border-sky-200 bg-sky-50 px-4 py-3.5 text-sm text-sky-900">
        <Info className="mt-0.5 h-5 w-5 shrink-0 text-sky-600" />
        <div>
          <p className="font-semibold">Live Ticket & SLA Portal</p>
          <p className="mt-0.5 text-xs text-sky-800">
            Create support tickets, track real-time workflow status changes, and review SLA targets backed directly by
            the Spring Boot API.
          </p>
        </div>
      </div>

      {/* SLA Targets */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
        <div className="flex items-center gap-2.5">
          <Clock className="h-5 w-5 text-indigo-600" />
          <div>
            <h2 className="text-lg font-semibold text-slate-900">Service Level Targets (SLA)</h2>
            <p className="text-xs text-slate-500">
              Expected first response and resolution timeframes by ticket priority
            </p>
          </div>
        </div>

        {slaQuery.error && <ErrorAlert error={slaQuery.error} className="mt-4" />}

        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {slaQuery.isLoading
            ? Array.from({ length: 4 }).map((_, idx) => (
                <div key={idx} className="h-28 animate-pulse rounded-xl bg-slate-100" />
              ))
            : sortedPolicies.map((policy) => (
                <div
                  key={policy.priority}
                  className="rounded-xl border border-slate-200 bg-slate-50/60 p-4 transition hover:border-slate-300"
                >
                  <div className="flex items-center justify-between">
                    <PriorityBadge priority={policy.priority} />
                    <span className="text-[11px] text-slate-400">SLA Policy</span>
                  </div>
                  <div className="mt-3 space-y-1.5 text-sm">
                    <div className="flex items-center justify-between">
                      <span className="text-slate-500">First reply</span>
                      <span className="font-semibold text-slate-900">
                        {formatDurationMinutes(policy.firstResponseMinutes)}
                      </span>
                    </div>
                    <div className="flex items-center justify-between">
                      <span className="text-slate-500">Resolution</span>
                      <span className="font-semibold text-slate-900">
                        {formatDurationMinutes(policy.resolutionMinutes)}
                      </span>
                    </div>
                  </div>
                </div>
              ))}
        </div>
      </section>

      {/* Support Categories Directory */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-lg font-semibold text-slate-900">Support Categories Directory</h2>
            <p className="text-xs text-slate-500">
              Active categories configured by your Cognidesk AI administrators
            </p>
          </div>
          <div className="relative w-full sm:w-72">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search categories..."
              aria-label="Search categories"
              className="w-full rounded-xl border border-slate-300 py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
          </div>
        </div>

        {categoriesQuery.error && <ErrorAlert error={categoriesQuery.error} className="mt-4" />}

        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {categoriesQuery.isLoading ? (
            Array.from({ length: 6 }).map((_, idx) => (
              <div key={idx} className="h-28 animate-pulse rounded-xl bg-slate-100" />
            ))
          ) : filteredCategories.length === 0 ? (
            <div className="col-span-full rounded-xl border border-dashed border-slate-200 p-8 text-center text-sm text-slate-500">
              No active categories match "{search}".
            </div>
          ) : (
            filteredCategories.map((category) => (
              <div
                key={category.id}
                className="flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-4 shadow-2xs transition hover:border-indigo-200"
              >
                <div>
                  <h3 className="text-sm font-semibold text-slate-900">{category.name}</h3>
                  <p className="mt-1.5 text-xs leading-relaxed text-slate-600">
                    {category.description || 'No description provided.'}
                  </p>
                </div>
                <p className="mt-3 text-[11px] text-slate-400">Updated {formatDateTime(category.updatedAt)}</p>
              </div>
            ))
          )}
        </div>
      </section>
    </div>
  );
}
