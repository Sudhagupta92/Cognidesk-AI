import { useRef, useState, type DragEvent, type FormEvent } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Eye,
  FileText,
  Loader2,
  Power,
  Search,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { KbDocumentDetailModal } from '../../components/KbDocumentDetailModal';
import { Modal } from '../../components/Modal';
import { ActiveBadge, SourceTypeBadge } from '../../components/StatusBadge';
import { api } from '../../lib/apiClient';
import { formatDateTime, formatFileSize } from '../../lib/formatters';
import type { KbDocumentResponse, KbSourceType } from '../../types/api';

const PAGE_SIZE = 10;
const MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024;
const ALLOWED_EXTENSIONS = ['.pdf', '.txt', '.md', '.markdown'];

function validateSelectedFile(file: File): string | null {
  if (file.size === 0) {
    return 'Selected file is empty.';
  }
  if (file.size > MAX_FILE_SIZE_BYTES) {
    return 'File exceeds the maximum allowed size of 5 MB.';
  }
  const lower = file.name.toLowerCase();
  const hasAllowedExtension = ALLOWED_EXTENSIONS.some((ext) => lower.endsWith(ext));
  if (!hasAllowedExtension) {
    return 'Unsupported file type. Please choose a .pdf, .txt, or .md file.';
  }
  return null;
}

export function AdminKnowledgeBasePage() {
  const queryClient = useQueryClient();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  // Upload state
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [title, setTitle] = useState('');
  const [categoryId, setCategoryId] = useState<string>('');
  const [uploadActive, setUploadActive] = useState(true);
  const [isDragging, setIsDragging] = useState(false);
  const [fileError, setFileError] = useState<string | null>(null);
  const [uploadSuccess, setUploadSuccess] = useState<KbDocumentResponse | null>(null);

  // Filters & pagination state
  const [searchInput, setSearchInput] = useState('');
  const [activeFilter, setActiveFilter] = useState<'ALL' | 'true' | 'false'>('ALL');
  const [sourceTypeFilter, setSourceTypeFilter] = useState<KbSourceType | 'ALL'>('ALL');
  const [categoryFilter, setCategoryFilter] = useState<number | 'ALL'>('ALL');
  const [sort, setSort] = useState('createdAt,desc');
  const [page, setPage] = useState(0);

  // Detail & delete modals + inline toggle state
  const [inspectingId, setInspectingId] = useState<number | null>(null);
  const [deletingDoc, setDeletingDoc] = useState<KbDocumentResponse | null>(null);
  const [togglingId, setTogglingId] = useState<number | null>(null);

  const categoriesQuery = useQuery({
    queryKey: ['categories', 'all'],
    queryFn: () => api.categories.list(true),
  });

  const documentsQuery = useQuery({
    queryKey: [
      'kb-documents',
      {
        activeFilter,
        sourceTypeFilter,
        categoryFilter,
        q: searchInput.trim(),
        page,
        sort,
      },
    ],
    queryFn: () =>
      api.kb.list({
        active: activeFilter,
        sourceType: sourceTypeFilter,
        categoryId: categoryFilter,
        q: searchInput,
        page,
        size: PAGE_SIZE,
        sort,
      }),
    placeholderData: keepPreviousData,
  });

  const uploadMutation = useMutation({
    mutationFn: api.kb.upload,
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['kb-documents'] });
      setUploadSuccess(created);
      setSelectedFile(null);
      setTitle('');
      setCategoryId('');
      setUploadActive(true);
      setFileError(null);
      if (fileInputRef.current) {
        fileInputRef.current.value = '';
      }
      setPage(0);
    },
  });

  const toggleMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => api.kb.update(id, { active }),
    onMutate: ({ id }) => {
      setTogglingId(id);
    },
    onSuccess: (_updated, variables) => {
      void queryClient.invalidateQueries({ queryKey: ['kb-documents'] });
      void queryClient.invalidateQueries({ queryKey: ['kb-documents', 'detail', variables.id] });
    },
    onSettled: () => {
      setTogglingId(null);
    },
  });

  const deleteMutation = useMutation({
    mutationFn: api.kb.delete,
    onSuccess: (_data, deletedId) => {
      void queryClient.invalidateQueries({ queryKey: ['kb-documents'] });
      if (inspectingId === deletedId) {
        setInspectingId(null);
      }
      if (uploadSuccess?.id === deletedId) {
        setUploadSuccess(null);
      }
      setDeletingDoc(null);
    },
  });

  const handleFileChosen = (file: File | null | undefined) => {
    uploadMutation.reset();
    setUploadSuccess(null);
    if (!file) {
      setSelectedFile(null);
      setFileError(null);
      return;
    }
    const validationError = validateSelectedFile(file);
    if (validationError) {
      setSelectedFile(null);
      setFileError(validationError);
      if (fileInputRef.current) {
        fileInputRef.current.value = '';
      }
      return;
    }
    setFileError(null);
    setSelectedFile(file);
  };

  const clearSelectedFile = () => {
    setSelectedFile(null);
    setFileError(null);
    uploadMutation.reset();
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  const handleDrop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    event.stopPropagation();
    setIsDragging(false);
    if (uploadMutation.isPending) {
      return;
    }
    const dropped = event.dataTransfer.files?.[0];
    handleFileChosen(dropped);
  };

  const handleUploadSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (uploadMutation.isPending) {
      return;
    }
    setUploadSuccess(null);
    if (!selectedFile) {
      setFileError('Please choose a PDF, TXT, or Markdown file to upload.');
      return;
    }
    const validationError = validateSelectedFile(selectedFile);
    if (validationError) {
      setFileError(validationError);
      return;
    }
    setFileError(null);
    uploadMutation.mutate({
      file: selectedFile,
      title: title.trim() || undefined,
      categoryId: categoryId ? Number(categoryId) : undefined,
      active: uploadActive,
    });
  };

  const categories = categoriesQuery.data ?? [];
  const pageData = documentsQuery.data;
  const documents = pageData?.content ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Knowledge Base</h1>
          <p className="mt-1 text-sm text-slate-500">
            Upload PDF, TXT, or Markdown support documents to index chunks for the AI Support Assistant.
          </p>
        </div>
      </div>

      {/* Upload Section */}
      <section
        aria-label="Upload knowledge base document"
        className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs"
      >
        <h2 className="text-base font-semibold text-slate-900">Upload Document</h2>
        <p className="mt-0.5 text-xs text-slate-500">
          Accepted formats: <span className="font-mono">.pdf</span>, <span className="font-mono">.txt</span>,{' '}
          <span className="font-mono">.md</span> (max 5 MB). Duplicate file content is detected automatically.
        </p>

        <form onSubmit={handleUploadSubmit} className="mt-4 space-y-4">
          {uploadSuccess && (
            <div
              role="status"
              className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900"
            >
              <div className="flex items-center gap-2.5">
                <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
                <span>
                  Uploaded <strong>{uploadSuccess.title}</strong> ({uploadSuccess.chunkCount} chunk
                  {uploadSuccess.chunkCount === 1 ? '' : 's'} indexed).
                </span>
              </div>
              <div className="flex items-center gap-3">
                <button
                  type="button"
                  onClick={() => setInspectingId(uploadSuccess.id)}
                  className="text-xs font-semibold text-emerald-800 underline hover:text-emerald-950"
                >
                  View chunks
                </button>
                <button
                  type="button"
                  onClick={() => setUploadSuccess(null)}
                  aria-label="Dismiss upload success message"
                  className="rounded p-1 text-emerald-700 hover:bg-emerald-100"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>
            </div>
          )}

          {fileError && <ErrorAlert error={new Error(fileError)} />}
          {uploadMutation.error && <ErrorAlert error={uploadMutation.error} />}

          {/* Drag-and-drop zone */}
          <div
            onDragOver={(e) => {
              e.preventDefault();
              e.stopPropagation();
              if (!uploadMutation.isPending) {
                setIsDragging(true);
              }
            }}
            onDragLeave={(e) => {
              e.preventDefault();
              e.stopPropagation();
              setIsDragging(false);
            }}
            onDrop={handleDrop}
            className={`rounded-xl border-2 border-dashed p-5 text-center transition ${
              isDragging
                ? 'border-indigo-500 bg-indigo-50/60'
                : 'border-slate-300 bg-slate-50/70 hover:border-slate-400'
            }`}
          >
            <input
              ref={fileInputRef}
              id="kb-file-input"
              type="file"
              accept=".pdf,.txt,.md,.markdown"
              disabled={uploadMutation.isPending}
              onChange={(e) => handleFileChosen(e.target.files?.[0])}
              className="sr-only"
            />

            {selectedFile ? (
              <div className="flex flex-col items-center justify-between gap-3 sm:flex-row sm:text-left">
                <div className="flex min-w-0 items-center gap-3">
                  <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600">
                    <FileText className="h-5 w-5" />
                  </div>
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-slate-900">{selectedFile.name}</p>
                    <p className="text-xs text-slate-500">{formatFileSize(selectedFile.size)}</p>
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={uploadMutation.isPending}
                    onClick={() => fileInputRef.current?.click()}
                    className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    Change file
                  </button>
                  <button
                    type="button"
                    disabled={uploadMutation.isPending}
                    onClick={clearSelectedFile}
                    aria-label="Clear selected file"
                    className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-600 hover:bg-slate-50 disabled:opacity-50"
                  >
                    Clear
                  </button>
                </div>
              </div>
            ) : (
              <div className="flex flex-col items-center gap-2">
                <Upload className="h-6 w-6 text-indigo-600" />
                <p className="text-sm font-medium text-slate-700">
                  Drag and drop a file here, or{' '}
                  <label
                    htmlFor="kb-file-input"
                    className="cursor-pointer font-semibold text-indigo-600 hover:text-indigo-500"
                  >
                    browse from your computer
                  </label>
                </p>
                <p className="text-xs text-slate-500">PDF, TXT, or Markdown up to 5 MB</p>
              </div>
            )}
          </div>

          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <div>
              <label htmlFor="kb-upload-title" className="block text-sm font-medium text-slate-700">
                Document Title (optional)
              </label>
              <input
                id="kb-upload-title"
                type="text"
                maxLength={200}
                disabled={uploadMutation.isPending}
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="Defaults to filename if blank"
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20 disabled:bg-slate-50"
              />
            </div>

            <div>
              <label htmlFor="kb-upload-category" className="block text-sm font-medium text-slate-700">
                Category (optional)
              </label>
              <select
                id="kb-upload-category"
                disabled={uploadMutation.isPending}
                value={categoryId}
                onChange={(e) => setCategoryId(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20 disabled:bg-slate-50"
              >
                <option value="">Uncategorized</option>
                {categories.map((cat) => (
                  <option key={cat.id} value={cat.id}>
                    {cat.name}
                    {!cat.active ? ' (Inactive)' : ''}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex items-end">
              <label className="flex w-full items-center gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-sm text-slate-700">
                <input
                  type="checkbox"
                  checked={uploadActive}
                  disabled={uploadMutation.isPending}
                  onChange={(e) => setUploadActive(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                />
                <span>Active immediately</span>
              </label>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
            {uploadMutation.isPending ? (
              <p className="inline-flex items-center gap-2 text-xs font-medium text-indigo-700" role="status">
                <Loader2 className="h-4 w-4 animate-spin" />
                <span>Uploading file, extracting text, and generating embeddings...</span>
              </p>
            ) : (
              <span className="text-xs text-slate-500">
                Files are split into indexed chunks so answers cite exact sections.
              </span>
            )}

            <button
              type="submit"
              disabled={!selectedFile || uploadMutation.isPending}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {uploadMutation.isPending ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <Upload className="h-4 w-4" />
              )}
              <span>{uploadMutation.isPending ? 'Uploading & Indexing...' : 'Upload Document'}</span>
            </button>
          </div>
        </form>
      </section>

      {/* Filters Bar */}
      <div className="grid gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:grid-cols-2 lg:grid-cols-5">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            maxLength={100}
            value={searchInput}
            onChange={(e) => {
              setSearchInput(e.target.value);
              setPage(0);
            }}
            placeholder="Search title or filename..."
            aria-label="Search knowledge base documents"
            className="w-full rounded-xl border border-slate-300 py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
          />
        </div>

        <select
          aria-label="Filter by status"
          value={activeFilter}
          onChange={(e) => {
            setActiveFilter(e.target.value as 'ALL' | 'true' | 'false');
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="ALL">All statuses</option>
          <option value="true">Active only</option>
          <option value="false">Disabled only</option>
        </select>

        <select
          aria-label="Filter by file type"
          value={sourceTypeFilter}
          onChange={(e) => {
            setSourceTypeFilter(e.target.value as KbSourceType | 'ALL');
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="ALL">All file types</option>
          <option value="PDF">PDF</option>
          <option value="MD">Markdown (MD)</option>
          <option value="TXT">Text (TXT)</option>
          <option value="ARTICLE">Article</option>
        </select>

        <select
          aria-label="Filter by category"
          value={categoryFilter}
          onChange={(e) => {
            const val = e.target.value;
            setCategoryFilter(val === 'ALL' ? 'ALL' : Number(val));
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="ALL">All categories</option>
          {categories.map((cat) => (
            <option key={cat.id} value={cat.id}>
              {cat.name}
            </option>
          ))}
        </select>

        <select
          aria-label="Sort documents"
          value={sort}
          onChange={(e) => {
            setSort(e.target.value);
            setPage(0);
          }}
          className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
        >
          <option value="createdAt,desc">Newest uploaded</option>
          <option value="createdAt,asc">Oldest uploaded</option>
          <option value="updatedAt,desc">Recently updated</option>
          <option value="title,asc">Title (A-Z)</option>
          <option value="chunkCount,desc">Most chunks</option>
          <option value="sourceType,asc">Type (A-Z)</option>
        </select>
      </div>

      {documentsQuery.error && <ErrorAlert error={documentsQuery.error} />}
      {toggleMutation.error && <ErrorAlert error={toggleMutation.error} />}

      {/* Documents List */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs">
        {documentsQuery.isLoading ? (
          <div className="flex items-center justify-center gap-2 px-5 py-12 text-sm text-slate-500">
            <Loader2 className="h-5 w-5 animate-spin text-indigo-600" />
            <span>Loading knowledge base documents...</span>
          </div>
        ) : documents.length === 0 ? (
          <div className="px-5 py-12 text-center">
            <FileText className="mx-auto h-8 w-8 text-slate-300" />
            <p className="mt-2 text-sm font-medium text-slate-700">No knowledge base documents found.</p>
            <p className="mt-1 text-xs text-slate-500">
              Upload a PDF, TXT, or Markdown file above or adjust your active filters.
            </p>
          </div>
        ) : (
          <>
            {/* Desktop / Tablet Table */}
            <div className="hidden overflow-x-auto md:block">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50/70">
                  <tr className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <th className="px-5 py-3.5">Document</th>
                    <th className="px-4 py-3.5">Type</th>
                    <th className="px-4 py-3.5">Category</th>
                    <th className="px-4 py-3.5">Chunks</th>
                    <th className="px-4 py-3.5">Uploaded</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {documents.map((doc) => {
                    const isRowToggling = toggleMutation.isPending && togglingId === doc.id;
                    return (
                      <tr key={doc.id} className="hover:bg-slate-50/60">
                        <td className="px-5 py-3.5">
                          <p className="font-semibold text-slate-900">{doc.title}</p>
                          <p className="mt-0.5 text-xs text-slate-500">
                            {doc.fileName ?? 'No filename'}
                          </p>
                        </td>
                        <td className="px-4 py-3.5">
                          <SourceTypeBadge sourceType={doc.sourceType} />
                        </td>
                        <td className="px-4 py-3.5 text-xs font-medium text-slate-700">
                          {doc.category?.name ?? 'Uncategorized'}
                        </td>
                        <td className="px-4 py-3.5 text-xs font-semibold text-slate-800">
                          {doc.chunkCount}
                        </td>
                        <td className="px-4 py-3.5 text-xs text-slate-500">
                          {formatDateTime(doc.createdAt)}
                        </td>
                        <td className="px-4 py-3.5">
                          <ActiveBadge active={doc.active} />
                        </td>
                        <td className="px-5 py-3.5 text-right">
                          <div className="inline-flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() => setInspectingId(doc.id)}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                            >
                              <Eye className="h-3.5 w-3.5" />
                              <span>View</span>
                            </button>
                            <button
                              type="button"
                              disabled={isRowToggling}
                              onClick={() => {
                                toggleMutation.reset();
                                toggleMutation.mutate({ id: doc.id, active: !doc.active });
                              }}
                              className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                            >
                              {isRowToggling ? (
                                <Loader2 className="h-3.5 w-3.5 animate-spin" />
                              ) : (
                                <Power className="h-3.5 w-3.5" />
                              )}
                              <span>{doc.active ? 'Deactivate' : 'Activate'}</span>
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                deleteMutation.reset();
                                setDeletingDoc(doc);
                              }}
                              className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                              <span>Delete</span>
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>

            {/* Mobile Cards */}
            <div className="divide-y divide-slate-100 md:hidden">
              {documents.map((doc) => {
                const isRowToggling = toggleMutation.isPending && togglingId === doc.id;
                return (
                  <div key={doc.id} className="space-y-3 p-4">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="truncate font-semibold text-slate-900">{doc.title}</p>
                        <p className="truncate text-xs text-slate-500">{doc.fileName ?? 'No filename'}</p>
                      </div>
                      <ActiveBadge active={doc.active} />
                    </div>
                    <div className="flex flex-wrap items-center gap-2 text-xs text-slate-600">
                      <SourceTypeBadge sourceType={doc.sourceType} />
                      <span>• {doc.category?.name ?? 'Uncategorized'}</span>
                      <span>• {doc.chunkCount} chunks</span>
                      <span>• {formatDateTime(doc.createdAt)}</span>
                    </div>
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        onClick={() => setInspectingId(doc.id)}
                        className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        <Eye className="h-3.5 w-3.5" />
                        <span>View</span>
                      </button>
                      <button
                        type="button"
                        disabled={isRowToggling}
                        onClick={() => {
                          toggleMutation.reset();
                          toggleMutation.mutate({ id: doc.id, active: !doc.active });
                        }}
                        className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                      >
                        {isRowToggling ? (
                          <Loader2 className="h-3.5 w-3.5 animate-spin" />
                        ) : (
                          <Power className="h-3.5 w-3.5" />
                        )}
                        <span>{doc.active ? 'Deactivate' : 'Activate'}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          deleteMutation.reset();
                          setDeletingDoc(doc);
                        }}
                        className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-3 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        <span>Delete</span>
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          </>
        )}

        {/* Pagination */}
        {pageData && (
          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-3 text-xs text-slate-600">
            <span>
              Page <strong>{pageData.page + 1}</strong> of <strong>{Math.max(1, pageData.totalPages)}</strong> (
              {pageData.totalElements} total document{pageData.totalElements === 1 ? '' : 's'})
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                Prev
              </button>
              <button
                type="button"
                disabled={page + 1 >= pageData.totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1 font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
              >
                Next
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Document Detail & Chunk Preview Modal */}
      <KbDocumentDetailModal documentId={inspectingId} onClose={() => setInspectingId(null)} />

      {/* Delete Confirmation Modal */}
      <Modal
        open={Boolean(deletingDoc)}
        title="Delete knowledge base document"
        description="This permanently removes the document and its indexed chunks from retrieval."
        onClose={() => setDeletingDoc(null)}
      >
        {deletingDoc && (
          <div className="space-y-4">
            <ErrorAlert error={deleteMutation.error} />
            <p className="text-sm text-slate-600">
              Are you sure you want to delete <strong className="text-slate-900">{deletingDoc.title}</strong>? All{' '}
              <strong>{deletingDoc.chunkCount}</strong> indexed chunk
              {deletingDoc.chunkCount === 1 ? '' : 's'} will be removed permanently.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDeletingDoc(null)}
                className="rounded-xl border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deleteMutation.isPending}
                onClick={() => deleteMutation.mutate(deletingDoc.id)}
                className="inline-flex items-center gap-2 rounded-xl bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-60"
              >
                {deleteMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
                Delete document
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
