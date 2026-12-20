import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Loader2, MessageSquare, Send } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/apiClient';
import { formatDateTime } from '../lib/formatters';

export function TicketConversation({ ticketId }: { ticketId: number }) {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [draft, setDraft] = useState('');
  const conversation = useQuery({
    queryKey: ['tickets', ticketId, 'messages'],
    queryFn: () => api.tickets.messages(ticketId),
  });
  const send = useMutation({
    mutationFn: (body: string) => api.tickets.sendMessage(ticketId, body),
    onSuccess: async () => {
      setDraft('');
      await queryClient.invalidateQueries({ queryKey: ['tickets', ticketId, 'messages'] });
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const body = draft.trim();
    if (body && !send.isPending) send.mutate(body);
  };

  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs sm:p-6">
      <div className="flex items-center gap-2">
        <MessageSquare className="h-4 w-4 text-indigo-600" />
        <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-600">Conversation</h2>
      </div>
      {conversation.isLoading ? (
        <div className="flex justify-center py-8 text-slate-500"><Loader2 className="mr-2 h-4 w-4 animate-spin" />Loading messages...</div>
      ) : conversation.isError ? (
        <p role="alert" className="mt-4 rounded-xl bg-rose-50 p-3 text-sm text-rose-700">Could not load this conversation. Please try refreshing.</p>
      ) : conversation.data?.length === 0 ? (
        <p className="py-8 text-center text-sm text-slate-500">No replies yet. Send a message to start the conversation.</p>
      ) : (
        <div className="mt-4 max-h-[28rem] space-y-3 overflow-y-auto pr-1" aria-live="polite">
          {conversation.data?.map((message) => {
            const ownMessage = message.senderId === user?.id;
            return (
              <article key={message.id} className={`max-w-[90%] rounded-2xl px-4 py-3 ${ownMessage ? 'ml-auto bg-indigo-600 text-white' : 'bg-slate-100 text-slate-800'}`}>
                <div className={`flex flex-wrap items-center gap-x-2 text-xs ${ownMessage ? 'text-indigo-100' : 'text-slate-500'}`}>
                  <span className={`font-semibold ${ownMessage ? 'text-white' : 'text-slate-800'}`}>{message.senderName}</span>
                  <span>{message.senderRole}</span><time dateTime={message.createdAt}>{formatDateTime(message.createdAt)}</time>
                </div>
                <p className="mt-2 whitespace-pre-wrap break-words text-sm leading-relaxed">{message.body}</p>
              </article>
            );
          })}
        </div>
      )}
      {send.isError && <p role="alert" className="mt-3 text-sm text-rose-600">Message could not be sent. Please try again.</p>}
      {send.isSuccess && <p role="status" className="mt-3 text-sm text-emerald-700">Reply sent.</p>}
      <form onSubmit={submit} className="mt-4 border-t border-slate-100 pt-4">
        <label htmlFor="ticket-reply" className="mb-2 block text-sm font-medium text-slate-700">Your reply</label>
        <textarea id="ticket-reply" value={draft} onChange={(event) => setDraft(event.target.value)} maxLength={5000} rows={3} placeholder="Write a message..." className="w-full resize-y rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none placeholder:text-slate-400 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100" />
        <div className="mt-2 flex items-center justify-between gap-3">
          <span className="text-xs text-slate-500">Messages are visible to the customer and support team.</span>
          <button type="submit" disabled={!draft.trim() || send.isPending} className="inline-flex shrink-0 items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-50">
            {send.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Send className="h-4 w-4" />}{send.isPending ? 'Sending...' : 'Send'}
          </button>
        </div>
      </form>
    </section>
  );
}
