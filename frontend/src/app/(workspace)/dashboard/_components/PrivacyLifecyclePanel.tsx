"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { GlassCard, StatusBanner } from "@/components/ui";

interface PrivacyReq {
  id: string;
  requestType: string;
  status: string;
  requestedAt?: string;
  completedAt?: string | null;
}

export function PrivacyLifecyclePanel() {
  const queryClient = useQueryClient();
  const [password, setPassword] = useState("");
  const [operation, setOperation] = useState<"DELETION" | "ANONYMIZATION">("DELETION");
  const [deactivateReason, setDeactivateReason] = useState("");
  const [notice, setNotice] = useState("");
  const [errorMsg, setErrorMsg] = useState("");

  const dataQuery = useQuery({
    queryKey: ["privacy", "me"],
    queryFn: () => apiFetch<Record<string, unknown>>("/api/v1/privacy/me"),
    retry: false,
  });

  const requestsQuery = useQuery({
    queryKey: ["privacy", "requests"],
    queryFn: () => apiFetch<PrivacyReq[]>("/api/v1/privacy/requests"),
    retry: false,
  });

  const exportMutation = useMutation({
    mutationFn: () =>
      apiFetch<PrivacyReq>("/api/v1/privacy/export", {
        method: "POST",
        body: JSON.stringify({ password }),
      }),
    onSuccess: () => {
      setErrorMsg("");
      setNotice("Personal data export request accepted.");
      setPassword("");
      void queryClient.invalidateQueries({ queryKey: ["privacy", "requests"] });
    },
    onError: (err) => {
      setNotice("");
      setErrorMsg(err instanceof ApiClientError ? err.message : "Export failed.");
    },
  });

  const deleteMutation = useMutation({
    mutationFn: () =>
      apiFetch<PrivacyReq>("/api/v1/privacy/delete", {
        method: "POST",
        body: JSON.stringify({ operation, password }),
      }),
    onSuccess: () => {
      setErrorMsg("");
      setNotice(`${operation} request processed and session cleared.`);
      setPassword("");
      void queryClient.invalidateQueries({ queryKey: ["privacy"] });
    },
    onError: (err) => {
      setNotice("");
      setErrorMsg(err instanceof ApiClientError ? err.message : "Request failed.");
    },
  });

  const deactivateMutation = useMutation({
    mutationFn: () =>
      apiFetch("/api/v1/users/me/deactivate", {
        method: "POST",
        body: JSON.stringify({ reason: deactivateReason.trim() || "Owner requested deactivation." }),
      }),
    onSuccess: () => {
      setErrorMsg("");
      setNotice("Account deactivated. You can reactivate later from the sign-in screen.");
    },
    onError: (err) => {
      setNotice("");
      setErrorMsg(err instanceof ApiClientError ? err.message : "Deactivation failed.");
    },
  });

  return (
    <section className="space-y-6">
      <div>
        <p className="label text-accent">ART-21 · ART-22 · ART-97</p>
        <h2 className="font-display text-3xl mt-1">Privacy, data export &amp; account lifecycle</h2>
      </div>

      {notice ? <StatusBanner tone="success">{notice}</StatusBanner> : null}
      {errorMsg ? <StatusBanner tone="error">{errorMsg}</StatusBanner> : null}

      <div className="grid gap-6 lg:grid-cols-2">
        <GlassCard className="p-6 space-y-4">
          <h3 className="font-display text-2xl">Export &amp; deletion requests</h3>
          <label className="block space-y-2">
            <span className="label">Confirm current password</span>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Required for export or deletion"
              className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
            />
          </label>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={exportMutation.isPending || !password}
              onClick={() => exportMutation.mutate()}
              className="btn btn-ink"
            >
              Export my data
            </button>
            <select
              value={operation}
              onChange={(e) => setOperation(e.target.value as "DELETION" | "ANONYMIZATION")}
              className="bg-transparent border rule rounded-xl px-3 py-2 text-sm"
            >
              <option value="DELETION">Delete account</option>
              <option value="ANONYMIZATION">Anonymize account</option>
            </select>
            <button
              type="button"
              disabled={deleteMutation.isPending || !password}
              onClick={() => deleteMutation.mutate()}
              className="btn btn-line"
            >
              Submit {operation.toLowerCase()}
            </button>
          </div>
          <div className="pt-3 border-t rule space-y-2">
            <p className="label opacity-70">Recent privacy requests</p>
            {requestsQuery.data?.length ? (
              requestsQuery.data.map((r) => (
                <div key={r.id} className="flex justify-between text-xs border-b rule pb-2 last:border-b-0">
                  <span>{r.requestType}</span>
                  <span className="text-accent">{r.status}</span>
                </div>
              ))
            ) : (
              <p className="text-xs opacity-60">No privacy requests submitted yet.</p>
            )}
          </div>
        </GlassCard>

        <GlassCard className="p-6 space-y-4">
          <h3 className="font-display text-2xl">Deactivate account</h3>
          <p className="text-sm opacity-75">
            Temporarily deactivate your account without losing history. Blocked if open auctions,
            bids, commissions, or reservations remain.
          </p>
          <input
            type="text"
            value={deactivateReason}
            onChange={(e) => setDeactivateReason(e.target.value)}
            placeholder="Optional reason"
            className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
          />
          <button
            type="button"
            disabled={deactivateMutation.isPending}
            onClick={() => deactivateMutation.mutate()}
            className="btn btn-line"
          >
            Deactivate account
          </button>
          {dataQuery.data ? (
            <details className="pt-3 border-t rule text-xs opacity-80">
              <summary className="cursor-pointer label text-accent">View personal data snapshot</summary>
              <pre className="mt-2 overflow-auto max-h-48 text-[11px] opacity-80">
                {JSON.stringify(dataQuery.data, null, 2)}
              </pre>
            </details>
          ) : null}
        </GlassCard>
      </div>
    </section>
  );
}
