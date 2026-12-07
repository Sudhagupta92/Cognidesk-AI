import { useState } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, Search, Ticket, UserCheck } from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { PriorityBadge, TicketStatusBadge } from '../../components/StatusBadge';
import { useAuth } from '../../context/AuthContext';
import { api } from '../../lib/apiClient';
import { formatDateTime } from '../../lib/formatters';
import type { Priority, TicketStatus } from '../../types/api';

const PAGE_SIZE = 15;

export function TicketsQueuePage({ basePath }: { basePath: '/agent/tickets' | '/admin/tickets' }) {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<TicketStatus | 'ALL'>('ALL');
  const [priorityFilter, setPriorityFilter] = useState<Priority | 'ALL'>('ALL');
  const [categoryFilter, setCategoryFilter] = useState<string>('ALL');
  const [scope, setScope] = useState<'ALL' | 'MINE' | 'UNASSIGNED'>('ALL');
  const [sort, setSort] = useState('createdAt,desc');
  const [page, setPage] = useState(0);

  const categoriesQuery = useQuery({
    queryKey: ['categories', 'active'],
    queryFn: () => api.categories.list(false),
  });

  const ticketsQuery = useQuery({
    queryKey: ['tickets', 'queue', { search: search.trim(), statusFilter, priorityFilter, categoryFilter, scope, sort, page }],
    queryFn: () =>
      api.tickets.list({
        q: search,
        status: statusFilter,
        priority: priorityFilter,
        categoryId: categoryFilter === 'ALL' ? 'ALL' : Number(categoryFilter),
        assignedToMe: scope === 'MINE',
        unassigned: scope === 'UNASSIGNED',
        sort,
        page,
        size: PAGE_SIZE,
      }),
    placeholderData: keepPreviousData,
  });

  const claimMutation = useMutation({
    mutationFn: (ticketId: number) =>
      api.tickets.update(ticketId, { assignedAgentId: user?.id, status: 'IN_PROGRESS' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['tickets'] });
    },
  });

  const pageData = ticketsQuery.data;
  const tickets = pageData?.content ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            {user?.role === 'ADMIN' ? 'All Organization Tickets' : 'Support Ticket Queue'}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Review, assign, and update ticket status and priority within SLA deadlines.
          </p>
        </div>

        <div className="inline-flex rounded-xl border border-slate-200 bg-white p-1 shadow-2xs">
          {(
            [
              { value: 'ALL', label: 'All Tickets' },
              { value: 'MINE', label: 'Assigned to Me' },
              { value: 'UNASSIGNED', label: 'Unassigned' },
            ] as const
          ).map((tab) => (
            <button
              key={tab.value}
              type="button"
              onClick={() => {
                setScope(tab.value);
                setPage(0);
              }}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                scope === tab.value ? 'bg-indigo-600 text-white' : 'text-slate-600 hover:bg-slate-50'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      {/* Filters */}
      <div className="grid gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:grid-cols-2 lg:grid-cols-5">
        <div className="relative lg:col-span-2">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            placeholder="Search ticket # or subject..."
            aria-label="Search tickets"
            className="w-full rounded-xl border border-slate-300 py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          />
        </div>

        <select
          aria-label="Filter by status"
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value as TicketStatus | 'ALL');
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="ALL">All statuses</option>
          <option value="OPEN">Open</option>
          <option value="IN_PROGRESS">In Progress</option>
          <option value="WAITING_FOR_CUSTOMER">Waiting for Customer</option>
          <option value="RESOLVED">Resolved</option>
          <option value="CLOSED">Closed</option>
        </select>

        <select
          aria-label="Filter by priority"
          value={priorityFilter}
          onChange={(e) => {
            setPriorityFilter(e.target.value as Priority | 'ALL');
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="ALL">All priorities</option>
          <option value="URGENT">Urgent</option>
          <option value="HIGH">High</option>
          <option value="MEDIUM">Medium</option>
          <option value="LOW">Low</option>
        </select>

        <div className="flex gap-2">
          <select
            aria-label="Filter by category"
            value={categoryFilter}
            onChange={(e) => {
              setCategoryFilter(e.target.value);
              setPage(0);
            }}
            className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          >
            <option value="ALL">All categories</option>
            {(categoriesQuery.data ?? []).map((cat) => (
              <option key={cat.id} value={cat.id}>
                {cat.name}
              </option>
            ))}
          </select>

          <select
            aria-label="Sort tickets"
            value={sort}
            onChange={(e) => {
              setSort(e.target.value);
              setPage(0);
            }}
            className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          >
            <option value="createdAt,desc">Newest</option>
            <option value="resolutionDueAt,asc">SLA due soonest</option>
            <option value="updatedAt,desc">Recently updated</option>
          </select>
        </div>
      </div>

      {ticketsQuery.error && <ErrorAlert error={ticketsQuery.error} />}
      {claimMutation.error && <ErrorAlert error={claimMutation.error} />}

      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs">
        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
            <thead className="bg-slate-50/70">
              <tr className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                <th className="px-5 py-3.5">Ticket</th>
                <th className="px-4 py-3.5">Customer</th>
                <th className="px-4 py-3.5">Category</th>
                <th className="px-4 py-3.5">Priority</th>
                <th className="px-4 py-3.5">Status</th>
                <th className="px-4 py-3.5">Assigned</th>
                <th className="px-4 py-3.5">Created</th>
                <th className="px-5 py-3.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {ticketsQuery.isLoading ? (
                <tr>
                  <td colSpan={8} className="px-5 py-10 text-center text-slate-400">
                    Loading ticket queue...
                  </td>
                </tr>
              ) : tickets.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-5 py-12 text-center text-slate-500">
                    <Ticket className="mx-auto h-8 w-8 text-slate-300" />
                    <p className="mt-2 text-sm font-medium text-slate-700">No tickets match these filters</p>
                  </td>
                </tr>
              ) : (
                tickets.map((ticket) => (
                  <tr key={ticket.id} className="hover:bg-slate-50/70">
                    <td className="px-5 py-3.5">
                      <Link
                        to={`${basePath}/${ticket.id}`}
                        className="font-semibold text-indigo-600 hover:text-indigo-500"
                      >
                        <span className="mr-2 font-mono text-xs text-slate-500">{ticket.ticketNumber}</span>
                        {ticket.subject}
                      </Link>
                    </td>
                    <td className="px-4 py-3.5">
                      <p className="text-xs font-medium text-slate-900">{ticket.customer.fullName}</p>
                      <p className="text-[11px] text-slate-500">{ticket.customer.email}</p>
                    </td>
                    <td className="px-4 py-3.5 text-xs text-slate-600">{ticket.category.name}</td>
                    <td className="px-4 py-3.5">
                      <PriorityBadge priority={ticket.priority} />
                    </td>
                    <td className="px-4 py-3.5">
                      <TicketStatusBadge status={ticket.status} />
                    </td>
                    <td className="px-4 py-3.5 text-xs text-slate-600">
                      {ticket.assignedAgent ? ticket.assignedAgent.fullName : 'Unassigned'}
                    </td>
                    <td className="px-4 py-3.5 text-xs text-slate-500">{formatDateTime(ticket.createdAt)}</td>
                    <td className="px-5 py-3.5 text-right">
                      <div className="inline-flex items-center gap-2">
                        {!ticket.assignedAgent && ticket.status !== 'CLOSED' && user && (
                          <button
                            type="button"
                            disabled={claimMutation.isPending}
                            onClick={() => claimMutation.mutate(ticket.id)}
                            className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1 text-xs font-semibold text-indigo-700 hover:bg-indigo-100 disabled:opacity-50"
                          >
                            <UserCheck className="h-3.5 w-3.5" />
                            Pick up
                          </button>
                        )}
                        <Link
                          to={`${basePath}/${ticket.id}`}
                          className="rounded-lg border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                        >
                          View
                        </Link>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {pageData && pageData.totalElements > 0 && (
          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-3 text-xs text-slate-600">
            <span>
              Page <strong>{pageData.page + 1}</strong> of <strong>{Math.max(1, pageData.totalPages)}</strong> (
              {pageData.totalElements} tickets)
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                Prev
              </button>
              <button
                type="button"
                disabled={pageData.page + 1 >= pageData.totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40"
              >
                Next
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
