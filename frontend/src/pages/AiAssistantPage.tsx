import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';
import { Link } from 'react-router-dom';
import { useMutation } from '@tanstack/react-query';
import {
  AlertTriangle,
  Bot,
  Loader2,
  MessageSquarePlus,
  RotateCcw,
  Send,
  Sparkles,
  User,
} from 'lucide-react';
import { CitationList } from '../components/CitationList';
import { ErrorAlert } from '../components/ErrorAlert';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/apiClient';
import { formatDateTime } from '../lib/formatters';
import type { AskQuestionResponse } from '../types/api';

type ChatMessage =
  | {
      id: string;
      sender: 'user';
      text: string;
      timestamp: string;
    }
  | {
      id: string;
      sender: 'assistant';
      response: AskQuestionResponse;
      timestamp: string;
    }
  | {
      id: string;
      sender: 'error';
      error: unknown;
      failedQuestion: string;
      timestamp: string;
    };

const SUGGESTED_QUESTIONS = [
  'How do I reset my password or unlock my account?',
  'How do I connect to VPN or campus Wi-Fi?',
  'What are the IT support hours and SLA response times?',
];

export function AiAssistantPage() {
  const { user } = useAuth();
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [validationError, setValidationError] = useState<string | null>(null);
  const bottomRef = useRef<HTMLDivElement | null>(null);
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);

  const askMutation = useMutation({
    mutationFn: (question: string) => api.ai.ask({ question }),
    onSuccess: (response) => {
      setMessages((prev) => [
        ...prev,
        {
          id: `assistant-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          sender: 'assistant',
          response,
          timestamp: new Date().toISOString(),
        },
      ]);
    },
    onError: (error, question) => {
      setMessages((prev) => [
        ...prev,
        {
          id: `error-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          sender: 'error',
          error,
          failedQuestion: question,
          timestamp: new Date().toISOString(),
        },
      ]);
    },
  });

  useEffect(() => {
    bottomRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'end' });
  }, [messages.length, askMutation.isPending]);

  const sendQuestion = (rawQuestion: string) => {
    if (askMutation.isPending) {
      return;
    }
    const trimmed = rawQuestion.trim();
    if (trimmed.length < 3) {
      setValidationError('Please enter a question of at least 3 characters.');
      return;
    }
    if (trimmed.length > 1000) {
      setValidationError('Questions must be 1000 characters or fewer.');
      return;
    }

    setValidationError(null);
    setMessages((prev) => [
      ...prev,
      {
        id: `user-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
        sender: 'user',
        text: trimmed,
        timestamp: new Date().toISOString(),
      },
    ]);
    setInput('');
    askMutation.mutate(trimmed);
  };

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    sendQuestion(input);
  };

  const handleKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault();
      sendQuestion(input);
    }
  };

  const handleClearChat = () => {
    if (askMutation.isPending) {
      return;
    }
    setMessages([]);
    setValidationError(null);
    askMutation.reset();
    textareaRef.current?.focus();
  };

  const latestAssistant = [...messages]
    .reverse()
    .find((msg): msg is Extract<ChatMessage, { sender: 'assistant' }> => msg.sender === 'assistant');

  const trimmedLength = input.trim().length;
  const fallbackTicketLink = user?.role === 'CUSTOMER' ? '/customer/tickets/new' : user?.role === 'ADMIN' ? '/admin/tickets' : '/agent/tickets';
  const fallbackTicketLabel = user?.role === 'CUSTOMER' ? 'Create a support ticket' : 'Open ticket queue';

  return (
    <div className="mx-auto flex max-w-4xl flex-col gap-5">
      {/* Header */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">AI Support Assistant</h1>
            {latestAssistant && !latestAssistant.response.semanticMode && (
              <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700 ring-1 ring-slate-300/60">
                <Sparkles className="h-3 w-3 text-indigo-600" />
                <span>Grounded extractive mode ({latestAssistant.response.provider})</span>
              </span>
            )}
          </div>
          <p className="mt-1 text-sm text-slate-500">
            Ask support questions and receive answers grounded strictly in active Knowledge Base documents with citations.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 self-start">
          {messages.length > 0 && (
            <button
              type="button"
              disabled={askMutation.isPending}
              onClick={handleClearChat}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 shadow-xs hover:bg-slate-50 disabled:opacity-50"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              <span>Clear chat</span>
            </button>
          )}
          {user?.role === 'CUSTOMER' && (
            <Link
              to="/customer/tickets/new"
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 shadow-xs hover:bg-slate-50"
            >
              <MessageSquarePlus className="h-3.5 w-3.5 text-indigo-600" />
              <span>Create Ticket</span>
            </Link>
          )}
        </div>
      </div>

      {/* Chat Workspace */}
      <section
        aria-label="AI Support Assistant conversation"
        className="flex min-h-[26rem] flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xs"
      >
        {/* Transcript area */}
        <div
          className="flex-1 space-y-4 overflow-y-auto p-4 sm:p-6"
          aria-live="polite"
        >
          {messages.length === 0 ? (
            <div className="flex flex-col items-center justify-center py-8 text-center">
              <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-indigo-50 text-indigo-600">
                <Bot className="h-6 w-6" />
              </div>
              <h2 className="mt-4 text-base font-semibold text-slate-900">
                Ask the Cognidesk AI Knowledge Base
              </h2>
              <p className="mt-1 max-w-md text-sm text-slate-500">
                Answers are pulled only from verified documents uploaded by administrators. If nothing matches, you will be advised cleanly rather than guessed.
              </p>

              <div className="mt-6 w-full max-w-lg space-y-2 text-left">
                <p className="text-xs font-semibold uppercase tracking-wide text-slate-400">
                  Try an example question
                </p>
                <div className="grid gap-2">
                  {SUGGESTED_QUESTIONS.map((sample) => (
                    <button
                      key={sample}
                      type="button"
                      disabled={askMutation.isPending}
                      onClick={() => sendQuestion(sample)}
                      className="rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-left text-xs font-medium text-slate-700 transition hover:border-indigo-300 hover:bg-indigo-50/50 hover:text-indigo-900 disabled:opacity-50"
                    >
                      {sample}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          ) : (
            messages.map((msg) => {
              if (msg.sender === 'user') {
                return (
                  <div key={msg.id} className="flex justify-end">
                    <div className="flex max-w-[85%] items-start gap-2.5 sm:max-w-2xl">
                      <div className="rounded-2xl rounded-tr-sm bg-indigo-600 px-4 py-3 text-sm text-white shadow-xs">
                        <p className="whitespace-pre-wrap leading-relaxed">{msg.text}</p>
                        <p className="mt-1.5 text-right text-[11px] text-indigo-100">
                          You · {formatDateTime(msg.timestamp)}
                        </p>
                      </div>
                      <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-indigo-100 text-indigo-700">
                        <User className="h-4 w-4" />
                      </div>
                    </div>
                  </div>
                );
              }

              if (msg.sender === 'error') {
                return (
                  <div key={msg.id} className="flex justify-start">
                    <div className="w-full max-w-2xl space-y-2">
                      <ErrorAlert error={msg.error} />
                      <button
                        type="button"
                        disabled={askMutation.isPending}
                        onClick={() => sendQuestion(msg.failedQuestion)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                        <span>Retry last question</span>
                      </button>
                    </div>
                  </div>
                );
              }

              const { response } = msg;
              const isInsufficient = !response.answered;

              return (
                <div key={msg.id} className="flex justify-start">
                  <div className="flex max-w-[92%] items-start gap-2.5 sm:max-w-2xl">
                    <div
                      className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full ${
                        isInsufficient
                          ? 'bg-amber-100 text-amber-700'
                          : 'bg-indigo-50 text-indigo-600'
                      }`}
                    >
                      {isInsufficient ? (
                        <AlertTriangle className="h-4 w-4" />
                      ) : (
                        <Bot className="h-4 w-4" />
                      )}
                    </div>

                    <div
                      className={`flex-1 rounded-2xl rounded-tl-sm border px-4 py-3.5 shadow-xs ${
                        isInsufficient
                          ? 'border-amber-200 bg-amber-50/70'
                          : 'border-slate-200 bg-white'
                      }`}
                    >
                      <div className="mb-1.5 flex flex-wrap items-center justify-between gap-2 text-xs">
                        <span className="font-semibold text-slate-900">
                          {isInsufficient ? 'Insufficient Knowledge Base Context' : 'AI Support Assistant'}
                        </span>
                        <span className="text-[11px] text-slate-500">
                          {formatDateTime(msg.timestamp)}
                        </span>
                      </div>

                      <p className="whitespace-pre-wrap text-sm leading-relaxed text-slate-800">
                        {response.answer}
                      </p>

                      {isInsufficient && (
                        <div className="mt-3">
                          <Link
                            to={fallbackTicketLink}
                            className="inline-flex items-center gap-1.5 rounded-lg bg-white px-3 py-1.5 text-xs font-semibold text-indigo-700 ring-1 ring-slate-200 hover:bg-slate-50"
                          >
                            {fallbackTicketLabel} →
                          </Link>
                        </div>
                      )}

                      <CitationList citations={response.citations} />
                    </div>
                  </div>
                </div>
              );
            })
          )}

          {askMutation.isPending && (
            <div className="flex justify-start" role="status">
              <div className="flex items-start gap-2.5">
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-indigo-50 text-indigo-600">
                  <Loader2 className="h-4 w-4 animate-spin" />
                </div>
                <div className="rounded-2xl rounded-tl-sm border border-slate-200 bg-slate-50 px-4 py-3 text-sm text-slate-600">
                  Searching knowledge base and verifying source citations...
                </div>
              </div>
            </div>
          )}

          <div ref={bottomRef} />
        </div>

        {/* Input Form */}
        <form onSubmit={handleSubmit} className="border-t border-slate-200 bg-slate-50/70 p-4">
          {validationError && <ErrorAlert error={new Error(validationError)} className="mb-3" />}

          <div className="space-y-2">
            <label htmlFor="ai-question-input" className="block text-xs font-semibold uppercase tracking-wide text-slate-600">
              Ask a support question
            </label>

            <div className="flex flex-col gap-2 sm:flex-row sm:items-end">
              <textarea
                ref={textareaRef}
                id="ai-question-input"
                rows={2}
                maxLength={1000}
                disabled={askMutation.isPending}
                value={input}
                onChange={(e) => {
                  setInput(e.target.value);
                  if (validationError) {
                    setValidationError(null);
                  }
                }}
                onKeyDown={handleKeyDown}
                placeholder="Type your support question here..."
                className="block w-full flex-1 resize-y rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20 disabled:bg-slate-100"
              />
              <button
                type="submit"
                disabled={askMutation.isPending || trimmedLength === 0}
                className="inline-flex shrink-0 items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {askMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Send className="h-4 w-4" />
                )}
                <span>{askMutation.isPending ? 'Thinking...' : 'Send'}</span>
              </button>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-500">
              <span>Press Enter to send · Shift+Enter for a new line</span>
              <span>{trimmedLength} / 1000 chars</span>
            </div>
          </div>
        </form>
      </section>
    </div>
  );
}
