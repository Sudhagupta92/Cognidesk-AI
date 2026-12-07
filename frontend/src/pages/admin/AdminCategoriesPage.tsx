import { useMemo, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Edit3, Loader2, Plus, Search, Trash2 } from 'lucide-react';
import { ErrorAlert } from '../../components/ErrorAlert';
import { Modal } from '../../components/Modal';
import { ActiveBadge } from '../../components/StatusBadge';
import { api } from '../../lib/apiClient';
import { formatDateTime } from '../../lib/formatters';
import type { CategoryResponse } from '../../types/api';

export function AdminCategoriesPage() {
  const queryClient = useQueryClient();

  const [showInactive, setShowInactive] = useState(true);
  const [search, setSearch] = useState('');

  // Create modal
  const [createOpen, setCreateOpen] = useState(false);
  const [newName, setNewName] = useState('');
  const [newDescription, setNewDescription] = useState('');

  // Edit modal
  const [editing, setEditing] = useState<CategoryResponse | null>(null);
  const [editName, setEditName] = useState('');
  const [editDescription, setEditDescription] = useState('');
  const [editActive, setEditActive] = useState(true);

  // Delete confirmation modal
  const [deleting, setDeleting] = useState<CategoryResponse | null>(null);

  const categoriesQuery = useQuery({
    queryKey: ['categories', showInactive ? 'all' : 'active'],
    queryFn: () => api.categories.list(showInactive),
  });

  const createMutation = useMutation({
    mutationFn: api.categories.create,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['categories'] });
      setCreateOpen(false);
      setNewName('');
      setNewDescription('');
    },
  });

  const updateMutation = useMutation({
    mutationFn: ({
      id,
      payload,
    }: {
      id: number;
      payload: { name?: string; description?: string; active?: boolean };
    }) => api.categories.update(id, payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['categories'] });
      setEditing(null);
    },
  });

  const deleteMutation = useMutation({
    mutationFn: api.categories.delete,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['categories'] });
      setDeleting(null);
    },
  });

  const filtered = useMemo(() => {
    const items = categoriesQuery.data ?? [];
    const term = search.trim().toLowerCase();
    if (!term) {
      return items;
    }
    return items.filter(
      (c) => c.name.toLowerCase().includes(term) || c.description.toLowerCase().includes(term),
    );
  }, [categoriesQuery.data, search]);

  const openEdit = (category: CategoryResponse) => {
    updateMutation.reset();
    setEditing(category);
    setEditName(category.name);
    setEditDescription(category.description);
    setEditActive(category.active);
  };

  const handleCreateSubmit = (event: FormEvent) => {
    event.preventDefault();
    createMutation.mutate({
      name: newName.trim(),
      description: newDescription.trim(),
    });
  };

  const handleEditSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!editing) {
      return;
    }
    const payload: { name?: string; description?: string; active?: boolean } = {};
    if (editName.trim() !== editing.name) {
      payload.name = editName.trim();
    }
    if (editDescription.trim() !== editing.description) {
      payload.description = editDescription.trim();
    }
    if (editActive !== editing.active) {
      payload.active = editActive;
    }
    if (Object.keys(payload).length === 0) {
      setEditing(null);
      return;
    }
    updateMutation.mutate({ id: editing.id, payload });
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Ticket Categories</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage categories and descriptions (used by customers, agents, and future AI classification).
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            createMutation.reset();
            setCreateOpen(true);
          }}
          className="inline-flex items-center gap-2 self-start rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700"
        >
          <Plus className="h-4 w-4" />
          New category
        </button>
      </div>

      {/* Controls */}
      <div className="flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:flex-row sm:items-center sm:justify-between">
        <div className="relative w-full sm:w-80">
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

        <label className="inline-flex items-center gap-2 text-sm text-slate-700">
          <input
            type="checkbox"
            checked={showInactive}
            onChange={(e) => setShowInactive(e.target.checked)}
            className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
          />
          <span>Include inactive categories</span>
        </label>
      </div>

      {categoriesQuery.error && <ErrorAlert error={categoriesQuery.error} />}

      {/* Table */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs">
        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
            <thead className="bg-slate-50/70">
              <tr className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                <th className="px-5 py-3.5">Category</th>
                <th className="px-4 py-3.5">Status</th>
                <th className="px-4 py-3.5">Updated</th>
                <th className="px-5 py-3.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {categoriesQuery.isLoading ? (
                <tr>
                  <td colSpan={4} className="px-5 py-10 text-center text-slate-400">
                    Loading categories...
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={4} className="px-5 py-10 text-center text-slate-500">
                    No categories found.
                  </td>
                </tr>
              ) : (
                filtered.map((category) => (
                  <tr key={category.id} className="hover:bg-slate-50/60">
                    <td className="px-5 py-3.5">
                      <p className="font-semibold text-slate-900">{category.name}</p>
                      <p className="mt-0.5 max-w-xl text-xs text-slate-500">
                        {category.description || 'No description'}
                      </p>
                    </td>
                    <td className="px-4 py-3.5">
                      <ActiveBadge active={category.active} />
                    </td>
                    <td className="px-4 py-3.5 text-xs text-slate-500">{formatDateTime(category.updatedAt)}</td>
                    <td className="px-5 py-3.5 text-right">
                      <div className="inline-flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => openEdit(category)}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                        >
                          <Edit3 className="h-3.5 w-3.5" />
                          Edit
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            deleteMutation.reset();
                            setDeleting(category);
                          }}
                          className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-2.5 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                          Delete
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Create Modal */}
      <Modal
        open={createOpen}
        title="Create category"
        description="Names must be 1 to 60 characters and unique ignoring case."
        onClose={() => setCreateOpen(false)}
      >
        <form onSubmit={handleCreateSubmit} className="space-y-4">
          <ErrorAlert error={createMutation.error} />

          <div>
            <label htmlFor="cat-name" className="block text-sm font-medium text-slate-700">
              Name
            </label>
            <input
              id="cat-name"
              type="text"
              required
              maxLength={60}
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="Hostel"
              className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
          </div>

          <div>
            <label htmlFor="cat-desc" className="block text-sm font-medium text-slate-700">
              Description (optional, max 500 chars)
            </label>
            <textarea
              id="cat-desc"
              rows={3}
              maxLength={500}
              value={newDescription}
              onChange={(e) => setNewDescription(e.target.value)}
              placeholder="Rooms, mess food, hostel fees and wardens."
              className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
            />
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="rounded-xl border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={createMutation.isPending}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
            >
              {createMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
              Create category
            </button>
          </div>
        </form>
      </Modal>

      {/* Edit Modal */}
      <Modal
        open={Boolean(editing)}
        title={editing ? `Edit "${editing.name}"` : 'Edit category'}
        onClose={() => setEditing(null)}
      >
        {editing && (
          <form onSubmit={handleEditSubmit} className="space-y-4">
            <ErrorAlert error={updateMutation.error} />

            <div>
              <label htmlFor="edit-cat-name" className="block text-sm font-medium text-slate-700">
                Name
              </label>
              <input
                id="edit-cat-name"
                type="text"
                required
                maxLength={60}
                value={editName}
                onChange={(e) => setEditName(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
            </div>

            <div>
              <label htmlFor="edit-cat-desc" className="block text-sm font-medium text-slate-700">
                Description
              </label>
              <textarea
                id="edit-cat-desc"
                rows={3}
                maxLength={500}
                value={editDescription}
                onChange={(e) => setEditDescription(e.target.value)}
                className="mt-1 block w-full rounded-xl border border-slate-300 px-3.5 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
            </div>

            <label className="flex items-center gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-700">
              <input
                type="checkbox"
                checked={editActive}
                onChange={(e) => setEditActive(e.target.checked)}
                className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
              />
              <span>Active (visible for new tickets)</span>
            </label>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setEditing(null)}
                className="rounded-xl border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={updateMutation.isPending}
                className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
              >
                {updateMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
                Save changes
              </button>
            </div>
          </form>
        )}
      </Modal>

      {/* Delete Confirmation Modal */}
      <Modal
        open={Boolean(deleting)}
        title="Delete category"
        description="This permanently removes the category if unused."
        onClose={() => setDeleting(null)}
      >
        {deleting && (
          <div className="space-y-4">
            <ErrorAlert error={deleteMutation.error} />
            <p className="text-sm text-slate-600">
              Are you sure you want to delete <strong className="text-slate-900">{deleting.name}</strong>?
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDeleting(null)}
                className="rounded-xl border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deleteMutation.isPending}
                onClick={() => deleteMutation.mutate(deleting.id)}
                className="inline-flex items-center gap-2 rounded-xl bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-60"
              >
                {deleteMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
                Delete
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
