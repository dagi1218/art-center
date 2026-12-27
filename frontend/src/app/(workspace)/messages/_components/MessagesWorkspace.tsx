"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import {
  AlertCircle,
  Archive,
  ArchiveRestore,
  Ban,
  Lock,
  MessageSquare,
  Plus,
  RefreshCw,
  Send,
  ShieldCheck,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  BlockedUserResponse,
  ConversationSummary,
  MessageResponse,
  UserProfile,
} from "@/types/api";

export function MessagesWorkspace() {
  const [me, setMe] = useState<UserProfile | null>(null);
  const [authNeeded, setAuthNeeded] = useState(false);
  const [isLoading, setIsLoading] = useState(true);
  const [showArchived, setShowArchived] = useState(false);

  const [conversations, setConversations] = useState<ConversationSummary[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [messages, setMessages] = useState<MessageResponse[]>([]);
  const [blockedUsers, setBlockedUsers] = useState<BlockedUserResponse[]>([]);

  const [draftMessage, setDraftMessage] = useState("");
  const [newRecipientId, setNewRecipientId] = useState("");
  const [newArtworkId, setNewArtworkId] = useState("");
  const [showNewConversation, setShowNewConversation] = useState(false);
  const [blockUserId, setBlockUserId] = useState("");
  const [showBlocks, setShowBlocks] = useState(false);

  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const loadConversations = useCallback(async (archived: boolean) => {
    const endpoint = archived ? "/api/v1/conversations/archived" : "/api/v1/conversations";
    const rows = await apiFetch<ConversationSummary[]>(endpoint);
    setConversations(rows);
    return rows;
  }, []);

  const loadMessages = useCallback(async (conversationId: string) => {
    const rows = await apiFetch<MessageResponse[]>(
      `/api/v1/conversations/${encodeURIComponent(conversationId)}/messages`
    );
    setMessages(rows);
  }, []);

  const loadBlocked = useCallback(async () => {
    const rows = await apiFetch<BlockedUserResponse[]>("/api/v1/users/blocks");
    setBlockedUsers(rows);
  }, []);

  useEffect(() => {
    let active = true;
    Promise.all([
      apiFetch<UserProfile>("/api/v1/auth/me"),
      apiFetch<ConversationSummary[]>("/api/v1/conversations"),
      apiFetch<BlockedUserResponse[]>("/api/v1/users/blocks"),
    ])
      .then(([profile, rows, blocks]) => {
        if (!active) return;
        setMe(profile);
        setConversations(rows);
        setBlockedUsers(blocks);
        if (rows.length > 0) {
          setSelectedId(rows[0].id);
        }
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && err.status === 401) {
          setAuthNeeded(true);
        } else {
          setError(err instanceof ApiClientError ? err.message : "Unable to load messages.");
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (!selectedId || authNeeded) return;
    let active = true;
    apiFetch<MessageResponse[]>(`/api/v1/conversations/${encodeURIComponent(selectedId)}/messages`)
      .then((rows) => {
        if (active) setMessages(rows);
      })
      .catch((err: unknown) => {
        if (active) {
          setError(err instanceof ApiClientError ? err.message : "Unable to load thread.");
        }
      });
    return () => {
      active = false;
    };
  }, [authNeeded, selectedId]);

  async function switchArchived(nextArchived: boolean) {
    setShowArchived(nextArchived);
    setError(null);
    setNotice(null);
    setSelectedId(null);
    setMessages([]);
    try {
      const rows = await loadConversations(nextArchived);
      if (rows.length > 0) {
        setSelectedId(rows[0].id);
      }
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to load conversations.");
    }
  }

  async function handleStartConversation(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      const created = await apiFetch<ConversationSummary>("/api/v1/conversations", {
        method: "POST",
        body: JSON.stringify({
          recipientUserId: newRecipientId.trim(),
          artworkId: newArtworkId.trim() || undefined,
        }),
      });
      setNewRecipientId("");
      setNewArtworkId("");
      setShowNewConversation(false);
      setShowArchived(false);
      await loadConversations(false);
      setSelectedId(created.id);
      setNotice("Conversation ready.");
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to start conversation.");
    } finally {
      setBusy(false);
    }
  }

  async function handleSendMessage(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!selectedId || !draftMessage.trim()) return;
    setError(null);
    setBusy(true);
    try {
      await apiFetch<MessageResponse>(
        `/api/v1/conversations/${encodeURIComponent(selectedId)}/messages`,
        {
          method: "POST",
          body: JSON.stringify({ content: draftMessage.trim() }),
        }
      );
      setDraftMessage("");
      await Promise.all([loadMessages(selectedId), loadConversations(showArchived)]);
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to send message.");
    } finally {
      setBusy(false);
    }
  }

  async function handleToggleArchive(conversationId: string) {
    setError(null);
    setNotice(null);
    try {
      const action = showArchived ? "unarchive" : "archive";
      await apiFetch(`/api/v1/conversations/${encodeURIComponent(conversationId)}/${action}`, {
        method: "PATCH",
      });
      const rows = await loadConversations(showArchived);
      setSelectedId(rows[0]?.id ?? null);
      if (!rows[0]) setMessages([]);
      setNotice(showArchived ? "Conversation restored to inbox." : "Conversation archived.");
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to update conversation.");
    }
  }

  async function handleBlockUser(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!blockUserId.trim()) return;
    setError(null);
    setNotice(null);
    try {
      await apiFetch("/api/v1/users/blocks", {
        method: "POST",
        body: JSON.stringify({ userId: blockUserId.trim() }),
      });
      setBlockUserId("");
      await loadBlocked();
      setNotice("User blocked.");
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to block user.");
    }
  }

  async function handleUnblockUser(userId: string) {
    setError(null);
    setNotice(null);
    try {
      await apiFetch(`/api/v1/users/blocks/${encodeURIComponent(userId)}`, { method: "DELETE" });
      await loadBlocked();
      setNotice("User unblocked.");
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to unblock user.");
    }
  }

  if (isLoading) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[1400px] px-5 md:px-10 min-h-[70vh]">
        <div className="h-[520px] rounded-3xl bg-current/10 animate-pulse" />
      </main>
    );
  }

  if (authNeeded) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[820px] px-5 md:px-10 min-h-[70vh]">
        <div className="glass rounded-3xl border rule p-8 md:p-12 space-y-4">
          <div className="inline-flex items-center gap-2 text-accent label">
            <Lock className="w-4 h-4" aria-hidden="true" />
            Authentication required
          </div>
          <h1 className="font-display text-4xl md:text-5xl">Sign in to open Messages</h1>
          <p className="opacity-75 text-lg">
            Keep inquiries, commission discussions, and collector conversations private to your
            account.
          </p>
          <Link href="/login" className="btn btn-ink">
            Sign in
          </Link>
        </div>
      </main>
    );
  }

  const selectedConversation = conversations.find((c) => c.id === selectedId) ?? null;

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-6">
        <div>
          <p className="label text-accent">Communication</p>
          <h1 className="font-display text-5xl md:text-6xl tracking-tight mt-1">Messages</h1>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => setShowNewConversation((prev) => !prev)}
            className="btn btn-ink inline-flex items-center gap-1.5"
          >
            <Plus className="w-4 h-4" aria-hidden="true" />
            New conversation
          </button>
          <button
            type="button"
            onClick={() => setShowBlocks((prev) => !prev)}
            className="btn btn-line inline-flex items-center gap-1.5"
          >
            <Ban className="w-4 h-4" aria-hidden="true" />
            Blocked ({blockedUsers.length})
          </button>
        </div>
      </div>

      {error && (
        <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-4 py-3 text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
          {error}
        </div>
      )}
      {notice && (
        <div className="rounded-2xl border border-emerald-400/40 bg-emerald-500/15 text-emerald-200 px-4 py-3 text-sm">
          {notice}
        </div>
      )}

      {showNewConversation && (
        <form
          onSubmit={handleStartConversation}
          className="glass rounded-3xl border rule p-6 grid gap-4 md:grid-cols-3 items-end"
        >
          <label className="space-y-1.5 text-sm">
            <span className="label opacity-70">Recipient User ID (UUID) *</span>
            <input
              type="text"
              required
              value={newRecipientId}
              onChange={(e) => setNewRecipientId(e.target.value)}
              placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
              className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-1.5 text-sm">
            <span className="label opacity-70">Artwork ID (optional UUID)</span>
            <input
              type="text"
              value={newArtworkId}
              onChange={(e) => setNewArtworkId(e.target.value)}
              placeholder="Link a specific artwork"
              className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
            />
          </label>
          <button type="submit" disabled={busy} className="btn btn-ink justify-center">
            Start thread
          </button>
        </form>
      )}

      {showBlocks && (
        <section className="glass rounded-3xl border rule p-6 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <h2 className="font-display text-2xl">Blocked accounts</h2>
            <form onSubmit={handleBlockUser} className="flex gap-2">
              <input
                type="text"
                required
                value={blockUserId}
                onChange={(e) => setBlockUserId(e.target.value)}
                placeholder="User UUID to block"
                className="rounded-full border rule bg-transparent px-4 py-2 text-sm outline-none focus:border-accent"
              />
              <button type="submit" className="btn btn-line text-sm">
                Block
              </button>
            </form>
          </div>
          {blockedUsers.length === 0 ? (
            <p className="text-sm opacity-70">You haven&apos;t blocked any accounts.</p>
          ) : (
            <ul className="divide-y rule text-sm">
              {blockedUsers.map((entry) => (
                <li key={entry.userId} className="py-2.5 flex items-center justify-between gap-3">
                  <span className="font-mono text-xs opacity-80">{entry.userId}</span>
                  <button
                    type="button"
                    onClick={() => handleUnblockUser(entry.userId)}
                    className="btn btn-line text-xs inline-flex items-center gap-1"
                  >
                    <ShieldCheck className="w-3.5 h-3.5" aria-hidden="true" />
                    Unblock
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      <div className="grid gap-6 lg:grid-cols-12 min-h-[540px]">
        <aside className="lg:col-span-4 glass rounded-3xl border rule p-4 flex flex-col gap-4">
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => switchArchived(false)}
              className={!showArchived ? "btn btn-ink flex-1 justify-center text-sm" : "btn btn-line flex-1 justify-center text-sm"}
            >
              Inbox
            </button>
            <button
              type="button"
              onClick={() => switchArchived(true)}
              className={showArchived ? "btn btn-ink flex-1 justify-center text-sm" : "btn btn-line flex-1 justify-center text-sm"}
            >
              Archived
            </button>
          </div>

          {conversations.length === 0 ? (
            <div className="flex-1 grid place-items-center text-center p-6 opacity-65 text-sm space-y-2">
              <MessageSquare className="w-8 h-8 mx-auto opacity-40" aria-hidden="true" />
              <p>No {showArchived ? "archived " : ""}conversations yet.</p>
            </div>
          ) : (
            <ul className="space-y-2 overflow-y-auto">
              {conversations.map((conv) => {
                const otherParticipant =
                  conv.participantIds.find((id) => id !== me?.id) ?? conv.participantIds[0];
                const active = conv.id === selectedId;
                return (
                  <li key={conv.id}>
                    <button
                      type="button"
                      onClick={() => setSelectedId(conv.id)}
                      className={`w-full text-left rounded-2xl border p-3.5 transition-colors ${
                        active
                          ? "border-accent bg-accent/10"
                          : "rule hover:border-accent/50 bg-current/[0.02]"
                      }`}
                    >
                      <p className="font-mono text-xs opacity-70 truncate">
                        {otherParticipant ?? conv.id}
                      </p>
                      <p className="text-sm mt-1 truncate">
                        {conv.lastMessagePreview ?? "No messages yet"}
                      </p>
                      {conv.lastMessageAt && (
                        <p className="text-[11px] opacity-55 mt-1">
                          {new Date(conv.lastMessageAt).toLocaleString()}
                        </p>
                      )}
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </aside>

        <section className="lg:col-span-8 glass rounded-3xl border rule p-5 md:p-6 flex flex-col gap-4">
          {!selectedConversation ? (
            <div className="flex-1 grid place-items-center text-center opacity-65 text-sm">
              Select a conversation or start a new thread.
            </div>
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-3 pb-4 border-b rule">
                <div className="space-y-0.5">
                  <p className="label text-accent">Thread</p>
                  <p className="font-mono text-xs opacity-75">{selectedConversation.id}</p>
                  {selectedConversation.artworkId && (
                    <Link
                      href={`/artworks/${encodeURIComponent(selectedConversation.artworkId)}`}
                      className="text-xs text-accent hover:underline"
                    >
                      View linked artwork →
                    </Link>
                  )}
                </div>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => loadMessages(selectedConversation.id).catch(() => {})}
                    className="btn btn-line text-xs inline-flex items-center gap-1"
                  >
                    <RefreshCw className="w-3.5 h-3.5" aria-hidden="true" />
                    Refresh
                  </button>
                  <button
                    type="button"
                    onClick={() => handleToggleArchive(selectedConversation.id)}
                    className="btn btn-line text-xs inline-flex items-center gap-1"
                  >
                    {showArchived ? (
                      <ArchiveRestore className="w-3.5 h-3.5" aria-hidden="true" />
                    ) : (
                      <Archive className="w-3.5 h-3.5" aria-hidden="true" />
                    )}
                    {showArchived ? "Restore" : "Archive"}
                  </button>
                </div>
              </div>

              <div className="flex-1 space-y-3 overflow-y-auto max-h-[420px] pr-1">
                {messages.length === 0 ? (
                  <p className="text-sm opacity-65 py-6 text-center">
                    No messages in this thread yet. Say hello below!
                  </p>
                ) : (
                  messages.map((msg) => {
                    const isMine = msg.senderId === me?.id;
                    return (
                      <div
                        key={msg.id}
                        className={`flex ${isMine ? "justify-end" : "justify-start"}`}
                      >
                        <div
                          className={`max-w-[78%] rounded-2xl px-4 py-3 text-sm space-y-1 ${
                            isMine
                              ? "bg-accent text-black"
                              : "border rule bg-current/[0.04]"
                          }`}
                        >
                          <p className="whitespace-pre-line leading-relaxed">{msg.content}</p>
                          <p className="text-[11px] opacity-65">
                            {new Date(msg.createdAt).toLocaleTimeString()}
                          </p>
                        </div>
                      </div>
                    );
                  })
                )}
              </div>

              <form onSubmit={handleSendMessage} className="flex gap-3 pt-3 border-t rule">
                <input
                  type="text"
                  required
                  maxLength={2000}
                  value={draftMessage}
                  onChange={(e) => setDraftMessage(e.target.value)}
                  placeholder="Write a message…"
                  className="flex-1 rounded-full border rule bg-transparent px-5 py-3 text-sm outline-none focus:border-accent"
                />
                <button
                  type="submit"
                  disabled={busy}
                  className="btn btn-ink inline-flex items-center gap-1.5"
                >
                  <Send className="w-4 h-4" aria-hidden="true" />
                  Send
                </button>
              </form>
            </>
          )}
        </section>
      </div>
    </main>
  );
}
