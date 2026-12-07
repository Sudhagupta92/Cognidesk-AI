import { useQuery } from '@tanstack/react-query';
import { Activity, CheckCircle2, ServerCrash } from 'lucide-react';
import { api } from '../lib/apiClient';

export function BackendStatusCard() {
  const healthQuery = useQuery({
    queryKey: ['actuator', 'health'],
    queryFn: api.actuator.health,
    refetchInterval: 30_000,
  });

  const infoQuery = useQuery({
    queryKey: ['actuator', 'info'],
    queryFn: api.actuator.info,
    staleTime: 5 * 60_000,
  });

  const isUp = healthQuery.data?.status === 'UP';

  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div
            className={`flex h-9 w-9 items-center justify-center rounded-xl ${
              healthQuery.isError
                ? 'bg-rose-50 text-rose-600'
                : isUp
                  ? 'bg-emerald-50 text-emerald-600'
                  : 'bg-slate-100 text-slate-500'
            }`}
          >
            {healthQuery.isError ? (
              <ServerCrash className="h-5 w-5" />
            ) : isUp ? (
              <CheckCircle2 className="h-5 w-5" />
            ) : (
              <Activity className="h-5 w-5" />
            )}
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Backend Service</p>
            <p className="text-sm font-semibold text-slate-900">
              {healthQuery.isLoading
                ? 'Checking...'
                : healthQuery.isError
                  ? 'Unreachable'
                  : `Status: ${healthQuery.data?.status ?? 'UNKNOWN'}`}
            </p>
          </div>
        </div>
        {infoQuery.data?.build?.version && (
          <span className="rounded-full bg-slate-100 px-2.5 py-1 font-mono text-xs text-slate-700">
            v{infoQuery.data.build.version}
          </span>
        )}
      </div>
      {healthQuery.data?.groups && healthQuery.data.groups.length > 0 && (
        <p className="mt-3 text-xs text-slate-500">
          Health probes: <span className="font-medium text-slate-700">{healthQuery.data.groups.join(', ')}</span>
        </p>
      )}
    </div>
  );
}
