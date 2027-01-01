"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  AdminApplicationPageResponse,
  AdminDecisionRequest,
  ArtistApplicationHistoryEntry,
  ArtistApplicationResponse,
} from "@/types/api";
import { GlassCard, StatusBanner } from "@/components/ui";
import { ApplicationHistoryTimeline } from "../../apply/_components/ApplicationHistoryTimeline";

type StatusFilter = "PENDING" | "APPROVED" | "REJECTED" | "ALL";
const STATUS_FILTERS: StatusFilter[] = ["PENDING", "APPROVED", "REJECTED", "ALL"];

export function ArtistApplicationReviewPanel() {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<StatusFilter>("PENDING");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [decisionNote, setDecisionNote] = useState("");
  const [actionError, setActionError] = useState("");
  const [actionSuccess, setActionSuccess] = useState("");

  const { data, isLoading, error } = useQuery({
    queryKey: ["admin", "applications", statusFilter],
    queryFn: () =>
      apiFetch<AdminApplicationPageResponse>(
        `/api/v1/admin/applications?kind=ARTIST&status=${statusFilter}&page=0&size=25`,
      ),
    retry: false,
  });

  const selected =
    data?.items.find((app) => app.id === selectedId) ?? data?.items[0] ?? null;

  const { data: history = [], isLoading: historyLoading } = useQuery({
    queryKey: ["admin", "application-history", selected?.id, selected?.status],
    enabled: Boolean(selected?.id),
    queryFn: () =>
      apiFetch<ArtistApplicationHistoryEntry[]>(
        `/api/v1/onboarding/artist/${selected!.id}/history`,
      ),
  });

  const decisionMutation = useMutation({
    mutationFn: ({
      applicationId,
      payload,
    }: {
      applicationId: string;
      payload: AdminDecisionRequest;
    }) =>
      apiFetch<ArtistApplicationResponse>(
        `/api/v1/admin/applications/${applicationId}/decision`,
        {
          method: "POST",
          body: JSON.stringify(payload),
        },
      ),
    onSuccess: (updated) => {
      setDecisionNote("");
      setActionError("");
      setActionSuccess(
        `Application for ${updated.displayName} marked ${updated.status}.`,
      );
      void queryClient.invalidateQueries({ queryKey: ["admin", "applications"] });
      void queryClient.invalidateQueries({
        queryKey: ["admin", "application-history", updated.id],
      });
    },
    onError: (err) => {
      setActionSuccess("");
      setActionError(
        err instanceof ApiClientError
          ? err.message
          : "Unable to record decision. Please try again.",
      );
    },
  });

  function submitDecision(decision: "APPROVE" | "REJECT") {
    if (!selected) return;
    setActionError("");
    setActionSuccess("");
    const trimmed = decisionNote.trim();
    if (decision === "REJECT" && trimmed.length < 5) {
      setActionError("A rejection reason of at least 5 characters is required.");
      return;
    }
    decisionMutation.mutate({
      applicationId: selected.id,
      payload: { decision, reason: trimmed || undefined },
    });
  }

  const isForbidden = error instanceof ApiClientError && (error.status === 401 || error.status === 403);

  return (
    <section className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="label text-accent">ART-28 · Governance</p>
          <h2 className="font-display text-3xl mt-1">Artist application review queue</h2>
        </div>
        <div className="flex flex-wrap gap-2">
          {STATUS_FILTERS.map((s) => (
            <button
              key={s}
              type="button"
              onClick={() => {
                setStatusFilter(s);
                setSelectedId(null);
              }}
              className={`chip ${statusFilter === s ? "is-on" : ""}`}
            >
              {s}
            </button>
          ))}
        </div>
      </div>

      {isForbidden ? (
        <StatusBanner tone="info">
          Administrator sign-in is required to review and decide artist applications.
        </StatusBanner>
      ) : error ? (
        <StatusBanner tone="error">
          {error instanceof Error ? error.message : "Failed to load application queue."}
        </StatusBanner>
      ) : isLoading ? (
        <GlassCard>
          <div className="space-y-3 animate-pulse">
            <div className="h-5 w-48 rounded bg-ink/10" />
            <div className="h-24 w-full rounded-xl bg-ink/10" />
          </div>
        </GlassCard>
      ) : !data?.items.length ? (
        <GlassCard>
          <p className="text-sm opacity-70">No {statusFilter.toLowerCase()} artist applications found.</p>
        </GlassCard>
      ) : (
        <div className="grid lg:grid-cols-12 gap-6">
          <div className="lg:col-span-5 space-y-3">
            {data.items.map((app) => {
              const active = selected?.id === app.id;
              return (
                <button
                  key={app.id}
                  type="button"
                  onClick={() => {
                    setSelectedId(app.id);
                    setActionError("");
                    setActionSuccess("");
                  }}
                  className={`w-full text-left glass rounded-2xl p-4 transition border ${
                    active ? "border-accent glow-border" : "rule hover:border-accent/50"
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-display text-2xl truncate">{app.displayName}</span>
                    <span className={`chip ${app.status === "PENDING" ? "is-on" : ""}`}>
                      {app.status}
                    </span>
                  </div>
                  <p className="text-xs opacity-65 mt-1">
                    {app.primaryMedium} · {app.location || "No location"}
                  </p>
                </button>
              );
            })}
          </div>

          {selected && (
            <div className="lg:col-span-7">
              <GlassCard className="space-y-5">
                <div className="flex flex-wrap items-center justify-between gap-3 border-b rule pb-4">
                  <div>
                    <p className="label text-accent">Applicant Dossier</p>
                    <h3 className="font-display text-3xl mt-1">{selected.displayName}</h3>
                  </div>
                  <span className="chip is-on">{selected.status}</span>
                </div>

                <p className="text-sm leading-relaxed opacity-85">{selected.statement}</p>

                <div>
                  <p className="label opacity-60">Portfolio references</p>
                  <ul className="mt-2 space-y-1.5 text-sm">
                    {selected.portfolioUrls.map((url) => (
                      <li key={url} className="truncate">
                        <a href={url} target="_blank" rel="noreferrer" className="ulink">
                          {url}
                        </a>
                      </li>
                    ))}
                  </ul>
                </div>

                {actionSuccess && <StatusBanner tone="success">{actionSuccess}</StatusBanner>}
                {actionError && <StatusBanner tone="error">{actionError}</StatusBanner>}

                {selected.status === "PENDING" && (
                  <div className="space-y-3 pt-2 border-t rule">
                    <label htmlFor="review-reason" className="label opacity-70 block">
                      Decision note (required when rejecting, min 5 chars)
                    </label>
                    <textarea
                      id="review-reason"
                      rows={3}
                      value={decisionNote}
                      onChange={(e) => setDecisionNote(e.target.value)}
                      placeholder="Summarize your review note or reason for rejection..."
                      className="field"
                    />
                    <div className="flex flex-wrap gap-3">
                      <button
                        type="button"
                        onClick={() => submitDecision("APPROVE")}
                        disabled={decisionMutation.isPending}
                        className="btn btn-ink disabled:opacity-50"
                      >
                        Approve as Artist
                      </button>
                      <button
                        type="button"
                        onClick={() => submitDecision("REJECT")}
                        disabled={decisionMutation.isPending}
                        className="btn btn-line disabled:opacity-50"
                      >
                        Reject application
                      </button>
                    </div>
                  </div>
                )}

                <div className="pt-3 border-t rule space-y-3">
                  <p className="label opacity-60">Decision &amp; lifecycle history</p>
                  <ApplicationHistoryTimeline entries={history} isLoading={historyLoading} />
                </div>
              </GlassCard>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
