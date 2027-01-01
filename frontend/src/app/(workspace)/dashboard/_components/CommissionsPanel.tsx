"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, Lock, RefreshCw } from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  CommissionAction,
  CommissionDetailResponse,
  CommissionResponse,
  UserProfile,
} from "@/types/api";

function formatEtb(value: number): string {
  return `ETB ${new Intl.NumberFormat("en-US", { maximumFractionDigits: 0 }).format(value)}`;
}

export function CommissionsPanel() {
  const [me, setMe] = useState<UserProfile | null>(null);
  const [items, setItems] = useState<CommissionResponse[]>([]);
  const [selectedDetail, setSelectedDetail] = useState<CommissionDetailResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [authNeeded, setAuthNeeded] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const [proposedPrice, setProposedPrice] = useState("");
  const [progressNote, setProgressNote] = useState("");
  const [cancelReason, setCancelReason] = useState("");

  const loadList = useCallback(async () => {
    const rows = await apiFetch<CommissionResponse[]>("/api/v1/commissions");
    setItems(rows);
    return rows;
  }, []);

  const loadDetail = useCallback(async (id: string) => {
    const detail = await apiFetch<CommissionDetailResponse>(
      `/api/v1/commissions/${encodeURIComponent(id)}`
    );
    setSelectedDetail(detail);
  }, []);

  useEffect(() => {
    let active = true;
    Promise.all([
      apiFetch<UserProfile>("/api/v1/auth/me"),
      apiFetch<CommissionResponse[]>("/api/v1/commissions"),
    ])
      .then(([profile, rows]) => {
        if (!active) return;
        setMe(profile);
        setItems(rows);
        if (rows.length > 0) {
          apiFetch<CommissionDetailResponse>(
            `/api/v1/commissions/${encodeURIComponent(rows[0].id)}`
          )
            .then((detail) => {
              if (active) setSelectedDetail(detail);
            })
            .catch(() => {});
        }
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && err.status === 401) {
          setAuthNeeded(true);
        } else {
          setError(err instanceof ApiClientError ? err.message : "Unable to load commissions.");
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  async function runAction(
    commissionId: string,
    action: CommissionAction,
    extra: Record<string, unknown> = {}
  ) {
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      await apiFetch<CommissionResponse>(
        `/api/v1/commissions/${encodeURIComponent(commissionId)}`,
        {
          method: "PATCH",
          body: JSON.stringify({ action, ...extra }),
        }
      );
      await Promise.all([loadList(), loadDetail(commissionId)]);
      setProposedPrice("");
      setProgressNote("");
      setCancelReason("");
      setNotice(`Action "${action.replaceAll("_", " ")}" applied.`);
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to update commission.");
    } finally {
      setBusy(false);
    }
  }

  if (isLoading) {
    return <div className="glass rounded-3xl border rule p-8 h-60 animate-pulse" />;
  }

  if (authNeeded) {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-4">
        <div className="inline-flex items-center gap-2 text-accent label">
          <Lock className="w-4 h-4" aria-hidden="true" />
          Authentication required
        </div>
        <p className="opacity-75">Sign in to track your commission requests and progress.</p>
        <Link href="/login" className="btn btn-ink">
          Sign in
        </Link>
      </div>
    );
  }

  const c = selectedDetail?.commission ?? null;
  const isArtist = c != null && me != null && c.artistId === me.id;
  const isBuyer = c != null && me != null && c.buyerId === me.id;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="label text-accent">ART-43 · ART-44 · ART-45</p>
          <h2 className="font-display text-3xl md:text-4xl tracking-tight mt-1">Commissions</h2>
        </div>
        <button
          type="button"
          onClick={() => {
            loadList().catch(() => {});
          }}
          className="btn btn-line inline-flex items-center gap-1.5 text-sm"
        >
          <RefreshCw className="w-4 h-4" aria-hidden="true" />
          Refresh
        </button>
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

      {items.length === 0 ? (
        <div className="glass rounded-3xl border rule p-8 space-y-3 text-center">
          <p className="font-display text-2xl">No commissions yet</p>
          <p className="text-sm opacity-70">
            Browse artworks to request a custom piece from an approved artist.
          </p>
          <Link href="/explore" className="btn btn-ink">
            Explore artworks
          </Link>
        </div>
      ) : (
        <div className="grid gap-6 lg:grid-cols-12">
          <aside className="lg:col-span-4 space-y-3">
            {items.map((row) => (
              <button
                key={row.id}
                type="button"
                onClick={() => loadDetail(row.id).catch(() => {})}
                className={`w-full text-left glass rounded-2xl border p-4 space-y-1.5 transition-colors ${
                  c?.id === row.id ? "border-accent bg-accent/10" : "rule hover:border-accent/50"
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="pill border-accent/40 text-accent text-xs">{row.status}</span>
                  <span className="text-xs font-medium">{formatEtb(row.budgetEtb)}</span>
                </div>
                <p className="text-sm line-clamp-2 opacity-85">{row.brief}</p>
                <p className="text-[11px] opacity-55">
                  {row.artistId === me?.id ? "Role: Artist" : "Role: Buyer"}
                </p>
              </button>
            ))}
          </aside>

          <section className="lg:col-span-8 glass rounded-3xl border rule p-6 md:p-8 space-y-6">
            {!c ? (
              <p className="text-sm opacity-70">Select a commission to view history and actions.</p>
            ) : (
              <>
                <div className="space-y-2 pb-4 border-b rule">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="pill border-accent/40 text-accent">{c.status}</span>
                    <span className="pill border rule">Budget: {formatEtb(c.budgetEtb)}</span>
                    {c.proposedPriceEtb != null && (
                      <span className="pill border-emerald-400/40 text-emerald-300">
                        Proposed: {formatEtb(c.proposedPriceEtb)}
                      </span>
                    )}
                  </div>
                  <p className="opacity-85 leading-relaxed pt-2">{c.brief}</p>
                </div>

                <div className="space-y-4">
                  {isArtist && c.status === "REQUESTED" && (
                    <div className="flex flex-wrap gap-2 items-center">
                      <input
                        type="number"
                        min="100"
                        step="100"
                        value={proposedPrice}
                        onChange={(e) => setProposedPrice(e.target.value)}
                        placeholder="Proposed price (ETB)"
                        className="rounded-xl border rule bg-transparent px-3.5 py-2 text-sm outline-none focus:border-accent"
                      />
                      <button
                        type="button"
                        disabled={busy || !proposedPrice}
                        onClick={() =>
                          runAction(c.id, "PROPOSE_TERMS", {
                            proposedPriceEtb: Number(proposedPrice),
                          })
                        }
                        className="btn btn-ink text-sm"
                      >
                        Propose terms
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => runAction(c.id, "DECLINE")}
                        className="btn btn-line text-sm text-red-300 border-red-400/40"
                      >
                        Decline request
                      </button>
                    </div>
                  )}

                  {isBuyer && c.status === "PROPOSED" && (
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => runAction(c.id, "ACCEPT")}
                        className="btn btn-ink text-sm"
                      >
                        Accept proposed terms
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => runAction(c.id, "DECLINE")}
                        className="btn btn-line text-sm text-red-300 border-red-400/40"
                      >
                        Decline proposal
                      </button>
                    </div>
                  )}

                  {isArtist && (c.status === "AGREED" || c.status === "IN_PROGRESS") && (
                    <div className="flex flex-wrap gap-2 items-center">
                      <input
                        type="text"
                        value={progressNote}
                        onChange={(e) => setProgressNote(e.target.value)}
                        placeholder="Progress update note"
                        className="flex-1 min-w-[200px] rounded-xl border rule bg-transparent px-3.5 py-2 text-sm outline-none focus:border-accent"
                      />
                      <button
                        type="button"
                        disabled={busy || !progressNote.trim()}
                        onClick={() =>
                          runAction(c.id, "UPDATE_PROGRESS", { progressNote: progressNote.trim() })
                        }
                        className="btn btn-line text-sm"
                      >
                        Post progress
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => runAction(c.id, "MARK_COMPLETED")}
                        className="btn btn-ink text-sm"
                      >
                        Mark completed
                      </button>
                    </div>
                  )}

                  {isBuyer && c.status === "AWAITING_BUYER_CONFIRMATION" && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => runAction(c.id, "CONFIRM_COMPLETION")}
                      className="btn btn-ink text-sm"
                    >
                      Confirm completion
                    </button>
                  )}

                  {(c.status === "AGREED" || c.status === "IN_PROGRESS") && (
                    <div className="flex flex-wrap gap-2 items-center pt-2 border-t rule">
                      <input
                        type="text"
                        value={cancelReason}
                        onChange={(e) => setCancelReason(e.target.value)}
                        placeholder="Cancellation reason"
                        className="flex-1 min-w-[200px] rounded-xl border rule bg-transparent px-3.5 py-2 text-sm outline-none focus:border-accent"
                      />
                      <button
                        type="button"
                        disabled={busy || !cancelReason.trim()}
                        onClick={() =>
                          runAction(c.id, "REQUEST_CANCELLATION", {
                            cancellationReason: cancelReason.trim(),
                          })
                        }
                        className="btn btn-line text-sm text-red-300 border-red-400/40"
                      >
                        Request cancellation
                      </button>
                    </div>
                  )}

                  {c.status === "CANCELLATION_REQUESTED" && (
                    <div className="flex flex-wrap gap-2 pt-2 border-t rule">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => runAction(c.id, "ACCEPT_CANCELLATION")}
                        className="btn btn-ink text-sm"
                      >
                        Accept cancellation
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => runAction(c.id, "REJECT_CANCELLATION")}
                        className="btn btn-line text-sm"
                      >
                        Reject cancellation
                      </button>
                    </div>
                  )}
                </div>

                <div className="space-y-3 pt-4 border-t rule">
                  <h3 className="label text-accent">History timeline</h3>
                  <ul className="space-y-2.5 text-sm">
                    {selectedDetail?.history.map((entry) => (
                      <li key={entry.id} className="rounded-xl border rule p-3.5 space-y-1">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="font-medium">{entry.eventType.replaceAll("_", " ")}</span>
                          <span className="text-xs opacity-60">
                            {new Date(entry.createdAt).toLocaleString()}
                          </span>
                        </div>
                        {entry.note && <p className="text-xs opacity-75">{entry.note}</p>}
                      </li>
                    ))}
                  </ul>
                </div>
              </>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
