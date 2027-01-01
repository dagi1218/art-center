"use client";

import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { GlassCard, StatusBanner } from "@/components/ui";

interface CommercialTransaction {
  id: string;
  sourceType: string;
  commissionId?: string | null;
  artworkId?: string | null;
  status: string;
  paymentAmountEtb?: number | null;
  buyerConfirmedAt?: string | null;
  artistConfirmedAt?: string | null;
  completedAt?: string | null;
}

export function TransactionsAndReviewsPanel() {
  const [txId, setTxId] = useState("");
  const [tx, setTx] = useState<CommercialTransaction | null>(null);
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState("");
  const [notice, setNotice] = useState("");
  const [errorMsg, setErrorMsg] = useState("");

  const loadMutation = useMutation({
    mutationFn: (id: string) =>
      apiFetch<CommercialTransaction>(`/api/v1/transactions/${encodeURIComponent(id)}`),
    onSuccess: (data) => {
      setTx(data);
      setErrorMsg("");
      setNotice("");
    },
    onError: (err) => {
      setTx(null);
      setErrorMsg(err instanceof ApiClientError ? err.message : "Transaction not found.");
    },
  });

  const confirmMutation = useMutation({
    mutationFn: (id: string) =>
      apiFetch<CommercialTransaction>(
        `/api/v1/transactions/${encodeURIComponent(id)}/confirm-completion`,
        { method: "POST" },
      ),
    onSuccess: (data) => {
      setTx(data);
      setErrorMsg("");
      setNotice(`Completion confirmed. Status: ${data.status}.`);
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiClientError ? err.message : "Could not confirm completion.");
    },
  });

  const reviewMutation = useMutation({
    mutationFn: () =>
      apiFetch("/api/v1/reviews", {
        method: "POST",
        body: JSON.stringify({
          transactionId: tx?.id,
          rating,
          comment: comment.trim() || undefined,
        }),
      }),
    onSuccess: () => {
      setErrorMsg("");
      setNotice("Review published.");
      setComment("");
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiClientError ? err.message : "Could not submit review.");
    },
  });

  return (
    <section className="space-y-6">
      <div>
        <p className="label text-accent">ART-47 · ART-80 · ART-81</p>
        <h2 className="font-display text-3xl mt-1">Transactions &amp; participant reviews</h2>
      </div>

      {notice ? <StatusBanner tone="success">{notice}</StatusBanner> : null}
      {errorMsg ? <StatusBanner tone="error">{errorMsg}</StatusBanner> : null}

      <GlassCard className="p-6 space-y-4 max-w-2xl">
        <div className="flex flex-wrap gap-2">
          <label htmlFor="transaction-lookup" className="sr-only">Commercial transaction ID</label>
          <input
            id="transaction-lookup"
            type="text"
            value={txId}
            onChange={(e) => setTxId(e.target.value)}
            placeholder="Enter commercial transaction UUID"
            aria-describedby="transaction-lookup-help"
            className="flex-1 min-w-[220px] bg-transparent border rule rounded-xl px-4 py-3 text-sm"
          />
          <button
            type="button"
            disabled={loadMutation.isPending || !txId.trim()}
            onClick={() => loadMutation.mutate(txId.trim())}
            className="btn btn-ink"
          >
            Lookup
          </button>
        </div>
        <p id="transaction-lookup-help" className="text-xs opacity-70">
          Enter the transaction ID shared by the buyer or artist. Both participants must confirm completion before either can review.
        </p>

        {tx ? (
          <div className="border rule rounded-2xl p-5 space-y-4">
            <div className="flex flex-wrap justify-between gap-2">
              <span className="label text-accent">{tx.sourceType}</span>
              <span className="pill text-xs">{tx.status}</span>
            </div>
            <p className="text-xs opacity-70">
              Buyer confirmed: {tx.buyerConfirmedAt ? "Yes" : "Pending"} · Artist confirmed:{" "}
              {tx.artistConfirmedAt ? "Yes" : "Pending"}
            </p>
            {tx.sourceType === "COMMISSION" && (
              <p className="text-xs opacity-70">Custom commission · {tx.commissionId}</p>
            )}
            {tx.status !== "COMPLETED" ? (
              <>
                <p className="text-sm opacity-80">
                  Waiting for both buyer and artist to confirm completion. Your confirmation is recorded once submitted.
                </p>
                <button
                  type="button"
                  disabled={confirmMutation.isPending}
                  onClick={() => confirmMutation.mutate(tx.id)}
                  className="btn btn-ink"
                >
                  {confirmMutation.isPending ? "Confirming…" : "Confirm completion"}
                </button>
              </>
            ) : (
              <div className="pt-3 border-t rule space-y-3">
                <p className="label text-accent">
                  {tx.sourceType === "COMMISSION" ? "Review this completed custom commission" : "Submit transaction review"}
                </p>
                {tx.sourceType === "COMMISSION" && (
                  <p className="text-xs opacity-70">
                    This review describes the commission transaction and does not authenticate the artwork.
                  </p>
                )}
                <div className="flex items-center gap-3 text-sm">
                  <label htmlFor="tx-rating">Rating</label>
                  <select
                    id="tx-rating"
                    value={rating}
                    onChange={(e) => setRating(Number(e.target.value))}
                    className="bg-transparent border rule rounded-xl px-3 py-1.5"
                  >
                    {[5, 4, 3, 2, 1].map((n) => (
                      <option key={n} value={n}>
                        {n} / 5
                      </option>
                    ))}
                  </select>
                </div>
                <label htmlFor="transaction-review-comment" className="label block">
                  Feedback <span className="opacity-60">(optional, up to 1,000 characters)</span>
                </label>
                <textarea
                  id="transaction-review-comment"
                  rows={2}
                  maxLength={1000}
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  placeholder="Share feedback on this completed transaction..."
                  className="w-full bg-transparent border rule rounded-xl p-3 text-sm"
                />
                <button
                  type="button"
                  disabled={reviewMutation.isPending}
                  onClick={() => reviewMutation.mutate()}
                  className="btn btn-ink"
                >
                  Publish review
                </button>
              </div>
            )}
          </div>
        ) : null}
      </GlassCard>
    </section>
  );
}
