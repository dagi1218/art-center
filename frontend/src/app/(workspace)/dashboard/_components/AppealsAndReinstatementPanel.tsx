"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { GlassCard, StatusBanner } from "@/components/ui";

interface ReinstatementStatus {
  id: string;
  explanation: string;
  status: string;
  reviewerNote?: string | null;
  submittedAt: string;
}

interface AppealableEnforcement {
  id: string;
  action: string;
  reason?: string | null;
}

interface ModerationAppeal {
  id: string;
  enforcementId: string;
  status: string;
  explanation: string;
  decisionReason?: string | null;
}

export function AppealsAndReinstatementPanel() {
  const queryClient = useQueryClient();
  const [explanation, setExplanation] = useState("");
  const [appealText, setAppealText] = useState("");
  const [selectedEnforcement, setSelectedEnforcement] = useState("");
  const [notice, setNotice] = useState("");
  const [errorMsg, setErrorMsg] = useState("");

  const reinstatementQuery = useQuery({
    queryKey: ["onboarding", "reinstatement"],
    queryFn: () => apiFetch<ReinstatementStatus>("/api/v1/onboarding/artist/reinstatement"),
    retry: false,
  });

  const eligibleQuery = useQuery({
    queryKey: ["appeals", "eligible"],
    queryFn: () => apiFetch<AppealableEnforcement[]>("/api/v1/moderation/appeals/eligible"),
    retry: false,
  });

  const myAppealsQuery = useQuery({
    queryKey: ["appeals", "mine"],
    queryFn: () => apiFetch<ModerationAppeal[]>("/api/v1/moderation/appeals/mine"),
    retry: false,
  });

  const reinstatementMutation = useMutation({
    mutationFn: () =>
      apiFetch<ReinstatementStatus>("/api/v1/onboarding/artist/reinstatement", {
        method: "POST",
        body: JSON.stringify({ explanation: explanation.trim(), supportingUrls: [] }),
      }),
    onSuccess: () => {
      setErrorMsg("");
      setNotice("Artist reinstatement request submitted for admin review.");
      setExplanation("");
      void queryClient.invalidateQueries({ queryKey: ["onboarding", "reinstatement"] });
    },
    onError: (err) => {
      setNotice("");
      setErrorMsg(err instanceof ApiClientError ? err.message : "Could not submit request.");
    },
  });

  const appealMutation = useMutation({
    mutationFn: () =>
      apiFetch<ModerationAppeal>(
        `/api/v1/moderation/appeals/enforcements/${encodeURIComponent(selectedEnforcement)}`,
        {
          method: "POST",
          body: JSON.stringify({ explanation: appealText.trim() }),
        },
      ),
    onSuccess: () => {
      setErrorMsg("");
      setNotice("Moderation appeal submitted.");
      setAppealText("");
      void queryClient.invalidateQueries({ queryKey: ["appeals"] });
    },
    onError: (err) => {
      setNotice("");
      setErrorMsg(err instanceof ApiClientError ? err.message : "Could not submit appeal.");
    },
  });

  return (
    <section className="space-y-6">
      <div>
        <p className="label text-accent">ART-32 · ART-85</p>
        <h2 className="font-display text-3xl mt-1">Artist reinstatement &amp; moderation appeals</h2>
      </div>

      {notice ? <StatusBanner tone="success">{notice}</StatusBanner> : null}
      {errorMsg ? <StatusBanner tone="error">{errorMsg}</StatusBanner> : null}

      <div className="grid gap-6 lg:grid-cols-2">
        <GlassCard className="p-6 space-y-4">
          <h3 className="font-display text-2xl">Artist reinstatement</h3>
          {reinstatementQuery.data ? (
            <div className="border rule rounded-xl p-4 text-sm space-y-1">
              <p className="label text-accent">Latest status: {reinstatementQuery.data.status}</p>
              <p className="opacity-80">{reinstatementQuery.data.explanation}</p>
              {reinstatementQuery.data.reviewerNote ? (
                <p className="text-xs opacity-70">Note: {reinstatementQuery.data.reviewerNote}</p>
              ) : null}
            </div>
          ) : null}
          <textarea
            rows={3}
            value={explanation}
            onChange={(e) => setExplanation(e.target.value)}
            placeholder="Explain remediation steps taken (20+ chars)..."
            className="w-full bg-transparent border rule rounded-xl p-3 text-sm"
          />
          <button
            type="button"
            disabled={reinstatementMutation.isPending || explanation.trim().length < 20}
            onClick={() => reinstatementMutation.mutate()}
            className="btn btn-ink"
          >
            Request reinstatement
          </button>
        </GlassCard>

        <GlassCard className="p-6 space-y-4">
          <h3 className="font-display text-2xl">Moderation appeals</h3>
          {(eligibleQuery.data?.length ?? 0) > 0 ? (
            <div className="space-y-3">
              <select
                value={selectedEnforcement}
                onChange={(e) => setSelectedEnforcement(e.target.value)}
                className="w-full bg-transparent border rule rounded-xl px-3 py-2 text-sm"
              >
                <option value="">Select enforcement to appeal...</option>
                {eligibleQuery.data?.map((ef) => (
                  <option key={ef.id} value={ef.id}>
                    {ef.action} — {ef.reason ?? ef.id}
                  </option>
                ))}
              </select>
              <textarea
                rows={3}
                value={appealText}
                onChange={(e) => setAppealText(e.target.value)}
                placeholder="Provide appeal explanation..."
                className="w-full bg-transparent border rule rounded-xl p-3 text-sm"
              />
              <button
                type="button"
                disabled={appealMutation.isPending || !selectedEnforcement || !appealText.trim()}
                onClick={() => appealMutation.mutate()}
                className="btn btn-ink"
              >
                Submit appeal
              </button>
            </div>
          ) : (
            <p className="text-sm opacity-70">No eligible moderation actions to appeal right now.</p>
          )}
          {(myAppealsQuery.data?.length ?? 0) > 0 ? (
            <div className="pt-3 border-t rule space-y-2">
              <p className="label opacity-70">My appeals</p>
              {myAppealsQuery.data?.map((a) => (
                <div key={a.id} className="text-xs border-b rule pb-2 last:border-b-0">
                  <span className="text-accent font-medium">{a.status}</span> · {a.explanation}
                </div>
              ))}
            </div>
          ) : null}
        </GlassCard>
      </div>
    </section>
  );
}
