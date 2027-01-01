"use client";

import { useCallback, useEffect, useState } from "react";
import {
  AlertCircle,
  Archive,
  ArchiveRestore,
  Bell,
  Check,
  RefreshCw,
  Trash2,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { NotificationCategory, NotificationItem, NotificationPageResponse } from "@/types/api";

type InboxView = "active" | "unread" | "archived";

const CATEGORY_OPTIONS: { value: "ALL" | NotificationCategory; label: string }[] = [
  { value: "ALL", label: "All categories" },
  { value: "MESSAGES", label: "Messages" },
  { value: "TRANSACTIONS", label: "Transactions" },
  { value: "AUCTIONS", label: "Auctions" },
  { value: "EXHIBITIONS", label: "Exhibitions" },
  { value: "FOLLOWED_ACCOUNTS", label: "Followed accounts" },
  { value: "MODERATION", label: "Moderation" },
  { value: "SECURITY", label: "Security" },
];

function categoryLabel(category: NotificationCategory): string {
  return CATEGORY_OPTIONS.find((item) => item.value === category)?.label ?? category;
}

function formatDateTime(iso: string): string {
  try {
    return new Intl.DateTimeFormat("en-US", {
      month: "short",
      day: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    }).format(new Date(iso));
  } catch {
    return iso;
  }
}

export function NotificationInboxPanel() {
  const [view, setView] = useState<InboxView>("active");
  const [categoryFilter, setCategoryFilter] = useState<"ALL" | NotificationCategory>("ALL");
  const [inbox, setInbox] = useState<NotificationPageResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [refreshCount, setRefreshCount] = useState(0);
  const [authRequired, setAuthRequired] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [busyNotificationId, setBusyNotificationId] = useState<string | null>(null);

  const triggerReload = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setActionError(null);
    setAuthRequired(false);
    setRefreshCount((prev) => prev + 1);
  }, []);

  const changeView = (nextView: InboxView) => {
    setView(nextView);
    setIsLoading(true);
    setLoadError(null);
    setActionError(null);
  };

  const changeCategory = (nextCategory: "ALL" | NotificationCategory) => {
    setCategoryFilter(nextCategory);
    setIsLoading(true);
    setLoadError(null);
    setActionError(null);
  };

  useEffect(() => {
    let active = true;
    const params = new URLSearchParams({
      archived: view === "archived" ? "true" : "false",
      page: "0",
      size: "25",
    });
    if (view === "unread") {
      params.set("read", "false");
    }
    if (categoryFilter !== "ALL") {
      params.set("category", categoryFilter);
    }

    apiFetch<NotificationPageResponse>(`/api/v1/notifications?${params.toString()}`)
      .then((data) => {
        if (!active) {
          return;
        }
        setInbox(data);
        setAuthRequired(false);
        setLoadError(null);
      })
      .catch((err: unknown) => {
        if (!active) {
          return;
        }
        setInbox(null);
        if (err instanceof ApiClientError && err.status === 401) {
          setAuthRequired(true);
          setLoadError("Sign in with your ArtCenter account to view your persistent notification inbox.");
        } else {
          setLoadError(
            err instanceof ApiClientError ? err.message : "Could not load your notification inbox."
          );
        }
      })
      .finally(() => {
        if (active) {
          setIsLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, [view, categoryFilter, refreshCount]);

  const onMarkRead = async (item: NotificationItem) => {
    setActionError(null);
    setBusyNotificationId(item.id);
    try {
      await apiFetch<NotificationItem>(`/api/v1/notifications/${item.id}/read`, {
        method: "PATCH",
      });
      triggerReload();
    } catch (err) {
      setActionError(err instanceof ApiClientError ? err.message : "Could not mark notification read.");
    } finally {
      setBusyNotificationId(null);
    }
  };

  const onToggleArchive = async (item: NotificationItem) => {
    setActionError(null);
    setBusyNotificationId(item.id);
    const endpoint = item.archived ? "unarchive" : "archive";
    try {
      await apiFetch<NotificationItem>(`/api/v1/notifications/${item.id}/${endpoint}`, {
        method: "PATCH",
      });
      triggerReload();
    } catch (err) {
      setActionError(err instanceof ApiClientError ? err.message : "Could not update archive status.");
    } finally {
      setBusyNotificationId(null);
    }
  };

  const onDelete = async (item: NotificationItem) => {
    setActionError(null);
    setBusyNotificationId(item.id);
    try {
      await apiFetch<void>(`/api/v1/notifications/${item.id}`, {
        method: "DELETE",
      });
      triggerReload();
    } catch (err) {
      setActionError(err instanceof ApiClientError ? err.message : "Could not remove notification.");
    } finally {
      setBusyNotificationId(null);
    }
  };

  if (isLoading) {
    return (
      <section className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-4 animate-pulse">
        <div className="h-4 w-44 rounded bg-white/10" />
        <div className="h-8 w-72 rounded bg-white/10" />
        <div className="h-24 rounded-2xl border rule bg-white/5" />
        <div className="h-24 rounded-2xl border rule bg-white/5" />
      </section>
    );
  }

  return (
    <section className="space-y-6">
      <div className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="pill bg-accent text-white border-accent">FR-NOT-004</span>
              {inbox && (
                <span className="pill inline-flex items-center gap-1.5">
                  <Bell className="w-3.5 h-3.5" />
                  {inbox.unreadCount} unread
                </span>
              )}
            </div>
            <h2 className="font-display text-3xl md:text-4xl mt-3">Notification Inbox</h2>
            <p className="mt-2 text-sm opacity-75 max-w-3xl leading-relaxed">
              Owner-scoped activity feed for messages, transactions, auctions, exhibitions,
              followed accounts, moderation, and security events. Inbox actions preserve underlying
              platform records.
            </p>
          </div>
          <button type="button" onClick={triggerReload} className="btn btn-line">
            <RefreshCw className="w-4 h-4 mr-2" />
            Refresh
          </button>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 border-t rule pt-4">
          <div className="flex flex-wrap gap-2">
            {(
              [
                { id: "active", label: "Inbox" },
                { id: "unread", label: "Unread" },
                { id: "archived", label: "Archived" },
              ] as const
            ).map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => changeView(tab.id)}
                className={view === tab.id ? "btn btn-ink" : "btn btn-line"}
              >
                {tab.label}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-2">
            <label htmlFor="notif-category" className="label">
              Category
            </label>
            <select
              id="notif-category"
              value={categoryFilter}
              onChange={(event) => changeCategory(event.target.value as "ALL" | NotificationCategory)}
              className="rounded-2xl border rule bg-transparent px-4 py-2 text-sm focus:outline-none focus:border-accent"
            >
              {CATEGORY_OPTIONS.map((option) => (
                <option key={option.value} value={option.value} className="bg-[#111111]">
                  {option.label}
                </option>
              ))}
            </select>
          </div>
        </div>
      </div>

      {actionError && (
        <div
          role="alert"
          className="rounded-2xl border border-red-400/40 bg-red-500/10 p-4 text-sm flex items-start gap-2.5"
        >
          <AlertCircle className="w-4 h-4 text-red-300 shrink-0 mt-0.5" />
          <span>{actionError}</span>
        </div>
      )}

      {authRequired || loadError || !inbox ? (
        <div className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-4">
          <div className="flex items-start gap-3">
            <AlertCircle className="w-5 h-5 text-accent shrink-0 mt-0.5" />
            <div>
              <p className="label text-accent">
                {authRequired ? "Authentication required" : "Unable to load inbox"}
              </p>
              <p className="mt-1 text-sm opacity-80">{loadError}</p>
            </div>
          </div>
          <button type="button" onClick={triggerReload} className="btn btn-line">
            <RefreshCw className="w-4 h-4 mr-2" />
            Retry
          </button>
        </div>
      ) : inbox.items.length === 0 ? (
        <div className="rounded-3xl border border-dashed rule bg-card p-8 text-sm opacity-75">
          No notifications match the current view and category filter.
        </div>
      ) : (
        <div className="space-y-3">
          {inbox.items.map((item) => {
            const busy = busyNotificationId === item.id;
            return (
              <article
                key={item.id}
                className={`rounded-2xl border p-5 flex flex-wrap items-start justify-between gap-4 ${
                  item.read ? "rule bg-card opacity-85" : "border-accent/50 bg-card"
                }`}
              >
                <div className="space-y-1.5 max-w-2xl">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="pill">{categoryLabel(item.category)}</span>
                    {!item.read && (
                      <span className="pill bg-accent text-white border-accent">UNREAD</span>
                    )}
                    {item.archived && <span className="pill">ARCHIVED</span>}
                    <span className="text-xs opacity-60">{formatDateTime(item.createdAt)}</span>
                  </div>
                  <h3 className="font-medium text-base">{item.title}</h3>
                  {item.body && <p className="text-sm opacity-75 leading-relaxed">{item.body}</p>}
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {!item.read && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void onMarkRead(item)}
                      className="btn btn-line"
                    >
                      <Check className="w-3.5 h-3.5 mr-1.5" />
                      Mark read
                    </button>
                  )}
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => void onToggleArchive(item)}
                    className="btn btn-line"
                  >
                    {item.archived ? (
                      <>
                        <ArchiveRestore className="w-3.5 h-3.5 mr-1.5" />
                        Restore
                      </>
                    ) : (
                      <>
                        <Archive className="w-3.5 h-3.5 mr-1.5" />
                        Archive
                      </>
                    )}
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => void onDelete(item)}
                    className="btn btn-line text-red-300 border-red-400/40"
                  >
                    <Trash2 className="w-3.5 h-3.5 mr-1.5" />
                    Delete
                  </button>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </section>
  );
}
