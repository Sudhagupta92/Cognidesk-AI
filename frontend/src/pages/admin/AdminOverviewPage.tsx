import { useMemo } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowRight, BookOpen, Clock, FolderKanban, Settings, ShieldCheck, Sparkles, Ticket, Users } from 'lucide-react';
import { BackendStatusCard } from '../../components/BackendStatusCard';
import { ErrorAlert } from '../../components/ErrorAlert';
import { PriorityBadge } from '../../components/StatusBadge';
import { api } from '../../lib/apiClient';
import { formatDurationMinutes, getPriorityRank } from '../../lib/formatters';

export function AdminOverviewPage() {
  const allUsersQuery = useQuery({
    queryKey: ['users', 'count', 'all'],
    queryFn: () => api.users.list({ size: 1 }),
  });

  const activeUsersQuery = useQuery({
    queryKey: ['users', 'count', 'active'],
    queryFn: () => api.users.list({ active: 'true', size: 1 }),
  });

  const categoriesQuery = useQuery({
    queryKey: ['categories', 'all'],
    queryFn: () => api.categories.list(true),
  });

  const slaQuery = useQuery({
    queryKey: ['sla-policies'],
    queryFn: api.slaPolicies.list,
  });

  const settingsQuery = useQuery({
    queryKey: ['settings'],
    queryFn: api.settings.list,
  });

  const allTicketsQuery = useQuery({
    queryKey: ['tickets', 'admin-count-all'],
    queryFn: () => api.tickets.list({ size: 1 }),
  });

  const openTicketsQuery = useQuery({
    queryKey: ['tickets', 'admin-count-open'],
    queryFn: () => api.tickets.list({ status: 'OPEN', size: 1 }),
  });

  const activeCategoriesCount = (categoriesQuery.data ?? []).filter((c) => c.active).length;
  const totalCategoriesCount = categoriesQuery.data?.length ?? 0;

  const overriddenSettingsCount = (settingsQuery.data ?? []).filter((s) => s.overridden).length;
  const totalSettingsCount = settingsQuery.data?.length ?? 0;

  const sortedPolicies = useMemo(() => {
    return [...(slaQuery.data ?? [])].sort(
      (a, b) => getPriorityRank(a.priority) - getPriorityRank(b.priority),
    );
  }, [slaQuery.data]);

  const maxResolutionMinutes = Math.max(1, ...sortedPolicies.map((p) => p.resolutionMinutes));

  const firstError =
    allUsersQuery.error ??
    activeUsersQuery.error ??
    categoriesQuery.error ??
    slaQuery.error ??
    settingsQuery.error ??
    allTicketsQuery.error;

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Admin Dashboard</h1>
          <p className="mt-1 text-sm text-slate-500">
            Centralized overview of users, ticket categories, SLA commitments, and runtime configuration.
          </p>
        </div>
        <div className="flex flex-wrap gap-2 self-start">
          <Link
            to="/admin/knowledge-base"
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs hover:bg-indigo-700"
          >
            <BookOpen className="h-4 w-4" />
            Manage Knowledge Base
          </Link>
          <Link
            to="/assistant"
            className="inline-flex items-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50 px-4 py-2 text-sm font-semibold text-indigo-700 shadow-xs hover:bg-indigo-100"
          >
            <Sparkles className="h-4 w-4" />
            Test AI Assistant
          </Link>
        </div>
      </div>

      {firstError && <ErrorAlert error={firstError} />}

      {/* KPI cards */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <Link
          to="/admin/tickets"
          className="group rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-300"
        >
          <div className="flex items-center justify-between text-slate-500">
            <span className="text-xs font-medium uppercase tracking-wide">Tickets</span>
            <Ticket className="h-4 w-4 text-indigo-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {allTicketsQuery.isLoading ? '...' : (allTicketsQuery.data?.totalElements ?? 0)}
          </p>
          <p className="mt-1 flex items-center justify-between text-xs text-slate-500">
            <span>{openTicketsQuery.data?.totalElements ?? 0} open</span>
            <ArrowRight className="h-3.5 w-3.5 text-slate-400 transition group-hover:translate-x-0.5 group-hover:text-indigo-600" />
          </p>
        </Link>

        <Link
          to="/admin/users"
          className="group rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-300"
        >
          <div className="flex items-center justify-between text-slate-500">
            <span className="text-xs font-medium uppercase tracking-wide">Users</span>
            <Users className="h-4 w-4 text-indigo-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {allUsersQuery.isLoading ? '...' : (allUsersQuery.data?.totalElements ?? 0)}
          </p>
          <p className="mt-1 flex items-center justify-between text-xs text-slate-500">
            <span>{activeUsersQuery.data?.totalElements ?? 0} active accounts</span>
            <ArrowRight className="h-3.5 w-3.5 text-slate-400 transition group-hover:translate-x-0.5 group-hover:text-indigo-600" />
          </p>
        </Link>

        <Link
          to="/admin/categories"
          className="group rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-300"
        >
          <div className="flex items-center justify-between text-slate-500">
            <span className="text-xs font-medium uppercase tracking-wide">Categories</span>
            <FolderKanban className="h-4 w-4 text-indigo-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {categoriesQuery.isLoading ? '...' : totalCategoriesCount}
          </p>
          <p className="mt-1 flex items-center justify-between text-xs text-slate-500">
            <span>{activeCategoriesCount} active</span>
            <ArrowRight className="h-3.5 w-3.5 text-slate-400 transition group-hover:translate-x-0.5 group-hover:text-indigo-600" />
          </p>
        </Link>

        <Link
          to="/admin/sla-policies"
          className="group rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-300"
        >
          <div className="flex items-center justify-between text-slate-500">
            <span className="text-xs font-medium uppercase tracking-wide">SLA Policies</span>
            <Clock className="h-4 w-4 text-indigo-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {slaQuery.isLoading ? '...' : sortedPolicies.length}
          </p>
          <p className="mt-1 flex items-center justify-between text-xs text-slate-500">
            <span>Priorities configured</span>
            <ArrowRight className="h-3.5 w-3.5 text-slate-400 transition group-hover:translate-x-0.5 group-hover:text-indigo-600" />
          </p>
        </Link>

        <Link
          to="/admin/settings"
          className="group rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-300"
        >
          <div className="flex items-center justify-between text-slate-500">
            <span className="text-xs font-medium uppercase tracking-wide">App Settings</span>
            <Settings className="h-4 w-4 text-indigo-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">
            {settingsQuery.isLoading ? '...' : totalSettingsCount}
          </p>
          <p className="mt-1 flex items-center justify-between text-xs text-slate-500">
            <span>{overriddenSettingsCount} customized</span>
            <ArrowRight className="h-3.5 w-3.5 text-slate-400 transition group-hover:translate-x-0.5 group-hover:text-indigo-600" />
          </p>
        </Link>
      </div>

      {/* Main grid */}
      <div className="grid gap-6 lg:grid-cols-3">
        {/* Live SLA visualization */}
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs lg:col-span-2">
          <div className="flex items-center justify-between gap-4">
            <div>
              <h2 className="text-base font-semibold text-slate-900">SLA Targets by Priority</h2>
              <p className="text-xs text-slate-500">First response vs resolution targets from `/api/v1/sla-policies`</p>
            </div>
            <Link
              to="/admin/sla-policies"
              className="text-xs font-semibold text-indigo-600 hover:text-indigo-500"
            >
              Edit policies
            </Link>
          </div>

          <div className="mt-5 space-y-4">
            {sortedPolicies.map((policy) => {
              const firstPct = Math.max(3, Math.round((policy.firstResponseMinutes / maxResolutionMinutes) * 100));
              const resPct = Math.max(6, Math.round((policy.resolutionMinutes / maxResolutionMinutes) * 100));
              return (
                <div key={policy.priority} className="space-y-1.5">
                  <div className="flex items-center justify-between text-xs">
                    <PriorityBadge priority={policy.priority} />
                    <span className="text-slate-600">
                      First reply: <strong>{formatDurationMinutes(policy.firstResponseMinutes)}</strong> · Resolution:{' '}
                      <strong>{formatDurationMinutes(policy.resolutionMinutes)}</strong>
                    </span>
                  </div>
                  <div className="space-y-1">
                    <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
                      <div
                        className="h-full rounded-full bg-indigo-500 transition-all"
                        style={{ width: `${resPct}%` }}
                        title={`Resolution: ${policy.resolutionMinutes} min`}
                      />
                    </div>
                    <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
                      <div
                        className="h-full rounded-full bg-sky-400 transition-all"
                        style={{ width: `${firstPct}%` }}
                        title={`First response: ${policy.firstResponseMinutes} min`}
                      />
                    </div>
                  </div>
                </div>
              );
            })}
            <div className="flex items-center gap-4 pt-2 text-[11px] text-slate-500">
              <span className="inline-flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-sky-400" /> First Response
              </span>
              <span className="inline-flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-indigo-500" /> Resolution Window
              </span>
            </div>
          </div>
        </section>

        {/* System Health & Quick Actions */}
        <div className="space-y-4">
          <BackendStatusCard />

          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
            <div className="flex items-center gap-2 text-sm font-semibold text-slate-900">
              <ShieldCheck className="h-4 w-4 text-indigo-600" />
              <span>Active Settings Snapshot</span>
            </div>
            <div className="mt-3 space-y-2.5">
              {(settingsQuery.data ?? []).map((setting) => (
                <div key={setting.key} className="flex items-center justify-between gap-2 text-xs">
                  <span className="truncate font-mono text-slate-600">{setting.key}</span>
                  <span className="rounded-md bg-slate-100 px-2 py-0.5 font-semibold text-slate-900">
                    {String(setting.value)}
                  </span>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
