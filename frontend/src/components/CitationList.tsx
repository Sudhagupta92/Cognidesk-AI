import { BookOpen, FileText } from 'lucide-react';
import type { Citation } from '../types/api';

interface CitationListProps {
  citations: Citation[];
}

export function CitationList({ citations }: CitationListProps) {
  if (citations.length === 0) {
    return null;
  }

  return (
    <div className="mt-3 space-y-2 border-t border-slate-100 pt-3">
      <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-slate-500">
        <BookOpen className="h-3.5 w-3.5 text-indigo-600" />
        <span>Sources ({citations.length})</span>
      </p>

      <ol className="space-y-2">
        {citations.map((citation, idx) => (
          <li
            key={`${citation.documentId}-${citation.chunkIndex}-${idx}`}
            className="rounded-xl border border-slate-200 bg-slate-50/80 p-3 text-xs"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex min-w-0 flex-wrap items-center gap-2">
                <span className="inline-flex h-5 min-w-5 items-center justify-center rounded bg-indigo-100 px-1.5 font-mono text-[11px] font-bold text-indigo-700">
                  [{idx + 1}]
                </span>
                <span className="inline-flex items-center gap-1 font-semibold text-slate-900">
                  <FileText className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                  <span>{citation.documentTitle}</span>
                </span>
                {citation.sectionTitle && (
                  <span className="rounded bg-white px-2 py-0.5 font-medium text-slate-700 ring-1 ring-slate-200">
                    {citation.sectionTitle}
                  </span>
                )}
              </div>

              <div className="flex items-center gap-2 text-[11px] text-slate-500">
                <span>Chunk #{citation.chunkIndex + 1}</span>
                {Number.isFinite(citation.similarityScore) && (
                  <span className="rounded-full bg-white px-2 py-0.5 font-mono font-medium text-slate-700 ring-1 ring-slate-200">
                    Score: {citation.similarityScore.toFixed(3)}
                  </span>
                )}
              </div>
            </div>

            <blockquote className="mt-2 border-l-2 border-indigo-200 pl-2.5 text-xs leading-relaxed text-slate-700">
              {citation.excerpt}
            </blockquote>
          </li>
        ))}
      </ol>
    </div>
  );
}
