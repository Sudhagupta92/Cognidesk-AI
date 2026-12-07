import { useQuery } from '@tanstack/react-query';
import { FileText, Loader2 } from 'lucide-react';
import { api } from '../lib/apiClient';
import { formatDateTime } from '../lib/formatters';
import { ErrorAlert } from './ErrorAlert';
import { Modal } from './Modal';
import { ActiveBadge, SourceTypeBadge } from './StatusBadge';

interface KbDocumentDetailModalProps {
  documentId: number | null;
  onClose: () => void;
}

export function KbDocumentDetailModal({ documentId, onClose }: KbDocumentDetailModalProps) {
  const detailQuery = useQuery({
    queryKey: ['kb-documents', 'detail', documentId],
    queryFn: () => api.kb.get(documentId!),
    enabled: documentId !== null,
  });

  const doc = detailQuery.data;

  return (
    <Modal
      open={documentId !== null}
      title={doc ? doc.title : 'Document Details'}
      description={doc?.fileName ?? 'Inspect indexed metadata and extracted chunks'}
      size="xl"
      onClose={onClose}
    >
      {detailQuery.isLoading ? (
        <div className="flex items-center justify-center gap-2 py-12 text-sm text-slate-500">
          <Loader2 className="h-5 w-5 animate-spin text-indigo-600" />
          <span>Loading document details and chunks...</span>
        </div>
      ) : detailQuery.error ? (
        <ErrorAlert error={detailQuery.error} />
      ) : doc ? (
        <div className="space-y-5">
          <div className="grid gap-3 rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-xs sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <p className="font-medium uppercase tracking-wide text-slate-500">Type & Status</p>
              <div className="mt-1.5 flex flex-wrap items-center gap-2">
                <SourceTypeBadge sourceType={doc.sourceType} />
                <ActiveBadge active={doc.active} />
              </div>
            </div>
            <div>
              <p className="font-medium uppercase tracking-wide text-slate-500">Category</p>
              <p className="mt-1.5 text-sm font-semibold text-slate-900">
                {doc.category?.name ?? 'Uncategorized'}
              </p>
            </div>
            <div>
              <p className="font-medium uppercase tracking-wide text-slate-500">Indexed Chunks</p>
              <p className="mt-1.5 text-sm font-semibold text-slate-900">{doc.chunkCount}</p>
            </div>
            <div>
              <p className="font-medium uppercase tracking-wide text-slate-500">Uploaded</p>
              <p className="mt-1.5 text-sm font-medium text-slate-700">{formatDateTime(doc.createdAt)}</p>
            </div>
          </div>

          <div>
            <div className="mb-3 flex items-center justify-between">
              <h3 className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                <FileText className="h-4 w-4 text-indigo-600" />
                <span>Extracted Chunks ({doc.chunks.length})</span>
              </h3>
              {doc.contentType && (
                <span className="font-mono text-xs text-slate-500">{doc.contentType}</span>
              )}
            </div>

            {doc.chunks.length === 0 ? (
              <p className="rounded-xl border border-dashed border-slate-200 py-6 text-center text-sm text-slate-500">
                No chunk previews returned for this document.
              </p>
            ) : (
              <div className="space-y-3">
                {doc.chunks.map((chunk) => (
                  <div
                    key={chunk.id}
                    className="rounded-xl border border-slate-200 bg-white p-4 shadow-xs"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-2 text-xs">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="rounded bg-indigo-50 px-2 py-0.5 font-mono font-semibold text-indigo-700">
                          Chunk #{chunk.chunkIndex + 1}
                        </span>
                        {chunk.sectionTitle && (
                          <span className="font-medium text-slate-700">{chunk.sectionTitle}</span>
                        )}
                      </div>
                      <span className="text-slate-500">{chunk.charCount} chars</span>
                    </div>
                    <p className="mt-2.5 whitespace-pre-wrap text-sm leading-relaxed text-slate-700">
                      {chunk.content}
                    </p>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      ) : null}
    </Modal>
  );
}
