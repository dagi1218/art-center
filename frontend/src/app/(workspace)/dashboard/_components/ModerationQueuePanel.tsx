"use client";

import { useCallback, useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, Lock, RefreshCw, ShieldAlert } from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { ModerationAction, ModeratorReportResponse } from "@/types/api";

const STATUS_FILTERS = ["ALL", "OPEN", "UNDER_REVIEW", "RESOLVED", "DISMISSED"];
const ACTIONS: ModerationAction[] = [
  "NO_ACTION",
  "RESTRICT_ARTWORK",
  "HIDE_MESSAGE",
  "SUSPEND_ACCOUNT",
  "CANCEL_AUCTION",
];

export function ModerationQueuePanel() {
  const [reports, setReports] = useState<ModeratorReportResponse[]>([]);
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [isLoading, setIsLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [reasonByReport, setReasonByReport] = useState<Record<string, string>>({});
  const [actionByReport, setActionByReport] = useState<Record<string, ModerationAction>>({});
  const [busyId, setBusyId] = useState<string | null>(null);

  const loadQueue = useCallback(async (filter: string) => {
    const query = filter === "ALL" ? "" : `?status=${filter}`;
    const rows = await apiFetch<ModeratorReportResponse[]>(`/api/v1/reports/moderation${query}`);
    setReports(rows);
  }, []);

  useEffect(() => {
    let active = true;
    const query = statusFilter === "ALL" ? "" : `?status=${statusFilter}`;
    apiFetch<ModeratorReportResponse[]>(`/api/v1/reports/moderation${query}`)
      .then((rows) => {
        if (!active) return;
        setReports(rows);
        setForbidden(false);
        setError(null);
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && (err.status === 401 || err.status === 403)) {
          setForbidden(true);
        } else {
          setError(
            err instanceof ApiClientError ? err.message : "Unable to load moderation queue."
          );
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, [statusFilter]);

  async function moderate(
    reportId: string,
    mode: "review" | "resolve" | "dismiss"
  ) {
    const reason = (reasonByReport[reportId] ?? "").trim();
    if (!reason) {
      setError("Enter a moderation reason before applying this decision.");
      return;
    }
    setError(null);
    setNotice(null);
    setBusyId(reportId);
    try {
      const payload =
        mode === "resolve"
          ? { action: actionByReport[reportId] ?? "NO_ACTION", reason }
          : { reason };
      await apiFetch<ModeratorReportResponse>(
        `/api/v1/reports/moderation/${encodeURIComponent(reportId)}/${mode}`,
        {
          method: "PATCH",
          body: JSON.stringify(payload),
        }
      );
      await loadQueue(statusFilter);
      setNotice(`Report ${mode} completed.`);
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Moderation action failed.");
    } finally {
      setBusyId(null);
    }
  }

  if (isLoading) {
    return <div className="glass rounded-3xl border rule p-8 h-56 animate-pulse" />;
  }

  if (forbidden) {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-3">
        <div className="inline-flex items-center gap-2 text-accent label">
          <Lock className="w-4 h-4" aria-hidden="true" />
          Administrator authorization required
        </div>
        <p className="opacity-75">
          Only administrators can review trust reports and apply moderation enforcement actions.
        </p>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="label text-accent">ART-84 · Trust &amp; Safety</p>
          <h2 className="font-display text-3xl md:text-4xl tracking-tight mt-1">
            Moderation queue
          </h2>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <select
            value={statusFilter}
            onChange={(e) => {
              setIsLoading(true);
              setStatusFilter(e.target.value);
            }}
            className="rounded-full border rule bg-transparent px-4 py-2 text-sm outline-none focus:border-accent"
          >
            {STATUS_FILTERS.map((s) => (
              <option key={s} value={s}>
                {s.replaceAll("_", " ")}
              </option>
            ))}
          </select>
          <button
            type="button"
            onClick={() => {
              loadQueue(statusFilter).catch(() => {});
            }}
            className="btn btn-line text-sm inline-flex items-center gap-1.5"
          >
            <RefreshCw className="w-4 h-4" aria-hidden="true" />
            Refresh
          </button>
        </div>
      </div>

      {notice && (
        <div className="rounded-2xl border border-emerald-400/40 bg-emerald-500/15 text-emerald-200 px-4 py-3 text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" aria-hidden="true" />
          {notice}
        </div>
      )}
      {error && (
        <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-4 py-3 text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
          {error}
        </div>
      )}

      {reports.length === 0 ? (
        <div className="glass rounded-3xl border rule p-10 text-center space-y-2 opacity-75">
          <ShieldAlert className="w-9 h-9 mx-auto opacity-45" aria-hidden="true" />
          <p>No reports matching this status filter.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {reports.map((report) => {
            const actionable = report.status === "OPEN" || report.status === "UNDER_REVIEW";
            return (
              <article key={report.id} className="glass rounded-3xl border rule p-6 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="pill border-accent/40 text-accent text-xs">
                      {report.status}
                    </span>
                    <span className="pill border rule text-xs">{report.targetType}</span>
                    <span className="pill border rule text-xs">
                      {report.category.replaceAll("_", " ")}
                    </span>
                  </div>
                  <span className="text-xs opacity-60">
                    {new Date(report.createdAt).toLocaleString()}
                  </span>
                </div>

                <p className="text-sm opacity-85 leading-relaxed">{report.explanation}</p>
                <p className="text-xs font-mono opacity-60">Target ID: {report.targetId}</p>

                {report.decisionAction && (
                  <p className="text-xs text-emerald-300">
                    Decision: {report.decisionAction} — {report.decisionReason}
                  </p>
                )}

                {actionable && (
                  <div className="flex flex-wrap gap-2 items-center pt-3 border-t rule">
                    <select
                      value={actionByReport[report.id] ?? "NO_ACTION"}
                      onChange={(e) =>
                        setActionByReport((prev) => ({
                          ...prev,
                          [report.id]: e.target.value as ModerationAction,
                        }))
                      }
                      className="rounded-xl border rule bg-transparent px-3 py-2 text-xs outline-none focus:border-accent"
                    >
                      {ACTIONS.map((a) => (
                        <option key={a} value={a}>
                          {a.replaceAll("_", " ")}
                        </option>
                      ))}
                    </select>
                    <input
                      type="text"
                      value={reasonByReport[report.id] ?? ""}
                      onChange={(e) =>
                        setReasonByReport((prev) => ({ ...prev, [report.id]: e.target.value }))
                      }
                      placeholder="Moderation reason"
                      className="flex-1 min-w-[200px] rounded-xl border rule bg-transparent px-3.5 py-2 text-xs outline-none focus:border-accent"
                    />
                    <button
                      type="button"
                      disabled={busyId === report.id}
                      onClick={() => moderate(report.id, "review")}
                      className="btn btn-line text-xs"
                    >
                      Mark reviewing
                    </button>
                    <button
                      type="button"
                      disabled={busyId === report.id}
                      onClick={() => moderate(report.id, "resolve")}
                      className="btn btn-ink text-xs"
                    >
                      Resolve
                    </button>
                    <button
                      type="button"
                      disabled={busyId === report.id}
                      onClick={() => moderate(report.id, "dismiss")}
                      className="btn btn-line text-xs"
                    >
                      Dismiss
                    </button>
                  </div>
                )}
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
