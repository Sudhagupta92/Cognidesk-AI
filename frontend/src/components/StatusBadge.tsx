import type { KbSourceType, Priority, Role, TicketStatus } from '../types/api';
import { getTicketStatusLabel } from '../lib/formatters';

const ROLE_STYLES: Record<Role, string> = {
  ADMIN: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  AGENT: 'bg-sky-50 text-sky-700 ring-sky-600/20',
  CUSTOMER: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
};

const PRIORITY_STYLES: Record<Priority, string> = {
  URGENT: 'bg-rose-50 text-rose-700 ring-rose-600/20',
  HIGH: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  MEDIUM: 'bg-sky-50 text-sky-700 ring-sky-600/20',
  LOW: 'bg-slate-100 text-slate-700 ring-slate-500/20',
};

const TICKET_STATUS_STYLES: Record<TicketStatus, string> = {
  OPEN: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  IN_PROGRESS: 'bg-sky-50 text-sky-700 ring-sky-600/20',
  WAITING_FOR_CUSTOMER: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  RESOLVED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  CLOSED: 'bg-slate-100 text-slate-700 ring-slate-500/20',
};

export function RoleBadge({ role }: { role: Role }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${ROLE_STYLES[role]}`}
    >
      {role}
    </span>
  );
}

export function ActiveBadge({ active }: { active: boolean }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ring-inset ${
        active
          ? 'bg-emerald-50 text-emerald-700 ring-emerald-600/20'
          : 'bg-slate-100 text-slate-600 ring-slate-500/20'
      }`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${active ? 'bg-emerald-500' : 'bg-slate-400'}`} />
      {active ? 'Active' : 'Disabled'}
    </span>
  );
}

export function PriorityBadge({ priority }: { priority: Priority }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${PRIORITY_STYLES[priority]}`}
    >
      {priority}
    </span>
  );
}

export function TicketStatusBadge({ status }: { status: TicketStatus }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${TICKET_STATUS_STYLES[status]}`}
    >
      {getTicketStatusLabel(status)}
    </span>
  );
}

const SOURCE_TYPE_STYLES: Record<KbSourceType, string> = {
  PDF: 'bg-rose-50 text-rose-700 ring-rose-600/20',
  MD: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  TXT: 'bg-slate-100 text-slate-700 ring-slate-500/20',
  ARTICLE: 'bg-sky-50 text-sky-700 ring-sky-600/20',
};

export function SourceTypeBadge({ sourceType }: { sourceType: KbSourceType }) {
  return (
    <span
      className={`inline-flex items-center rounded-md px-2 py-0.5 font-mono text-[11px] font-semibold ring-1 ring-inset ${SOURCE_TYPE_STYLES[sourceType]}`}
    >
      {sourceType}
    </span>
  );
}
