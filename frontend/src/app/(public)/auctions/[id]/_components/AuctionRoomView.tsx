"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Gavel,
  Palette,
  RefreshCw,
  Undo2,
  Zap,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  AuctionResponse,
  BidResponse,
  BuyNowResponse,
  PublicArtworkDetail,
  PublicBidResponse,
} from "@/types/api";

function formatEtb(value: number): string {
  return `ETB ${new Intl.NumberFormat("en-US", { maximumFractionDigits: 2 }).format(value)}`;
}

function formatCountdown(targetIso: string, nowMs: number): string {
  const diff = new Date(targetIso).getTime() - nowMs;
  if (diff <= 0) return "Ended";
  const totalSeconds = Math.floor(diff / 1000);
  const days = Math.floor(totalSeconds / 86400);
  const hours = Math.floor((totalSeconds % 86400) / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  if (days > 0) return `${days}d ${hours}h ${minutes}m`;
  return `${hours}h ${minutes}m ${seconds}s`;
}

export function AuctionRoomView({ auctionId }: { auctionId: string }) {
  const [auction, setAuction] = useState<AuctionResponse | null>(null);
  const [artwork, setArtwork] = useState<PublicArtworkDetail | null>(null);
  const [bids, setBids] = useState<PublicBidResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [bidAmount, setBidAmount] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isBuyingNow, setIsBuyingNow] = useState(false);
  const [withdrawingBidId, setWithdrawingBidId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [authNeeded, setAuthNeeded] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());

  const loadRoom = useCallback(async () => {
    const [auctionData, bidRows] = await Promise.all([
      apiFetch<AuctionResponse>(`/api/v1/auctions/${encodeURIComponent(auctionId)}`),
      apiFetch<PublicBidResponse[]>(`/api/v1/auctions/${encodeURIComponent(auctionId)}/bids`),
    ]);
    setAuction(auctionData);
    setBids(bidRows);
    return auctionData;
  }, [auctionId]);

  useEffect(() => {
    let active = true;
    Promise.all([
      apiFetch<AuctionResponse>(`/api/v1/auctions/${encodeURIComponent(auctionId)}`),
      apiFetch<PublicBidResponse[]>(`/api/v1/auctions/${encodeURIComponent(auctionId)}/bids`),
    ])
      .then(([auctionData, bidRows]) => {
        if (!active) return;
        setAuction(auctionData);
        setBids(bidRows);
        setLoadError(null);
        const activeBids = bidRows.filter((b) => b.status === "ACTIVE");
        const highest = activeBids.reduce((max, b) => (b.amount > max ? b.amount : max), 0);
        const minNext =
          highest > 0 ? highest + auctionData.bidIncrement : auctionData.startingPrice;
        setBidAmount(String(minNext));

        apiFetch<PublicArtworkDetail>(
          `/api/v1/artworks/${encodeURIComponent(auctionData.artworkId)}`
        )
          .then((art) => {
            if (active) setArtwork(art);
          })
          .catch(() => {
            // Leave artwork metadata optional.
          });
      })
      .catch((err: unknown) => {
        if (!active) return;
        setLoadError(
          err instanceof ApiClientError && err.status === 404
            ? "This auction lot could not be found."
            : err instanceof ApiClientError
              ? err.message
              : "Unable to load auction room."
        );
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
    };
  }, [auctionId]);

  useEffect(() => {
    const timer = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  useEffect(() => {
    if (!auction || auction.status !== "ACTIVE") return;
    const poller = window.setInterval(() => {
      loadRoom().catch(() => {
        // Ignore transient poll errors.
      });
    }, 10000);
    return () => window.clearInterval(poller);
  }, [auction, loadRoom]);

  function handleActionError(err: unknown, fallback: string) {
    if (err instanceof ApiClientError && err.status === 401) {
      setAuthNeeded(true);
      setActionError("Please sign in to participate in this auction.");
      return;
    }
    setActionError(err instanceof ApiClientError ? err.message : fallback);
  }

  async function handlePlaceBid(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!auction) return;
    setNotice(null);
    setActionError(null);
    setAuthNeeded(false);
    const parsed = Number(bidAmount);
    if (Number.isNaN(parsed) || parsed <= 0) {
      setActionError("Enter a valid positive bid amount.");
      return;
    }
    setIsSubmitting(true);
    try {
      const response = await apiFetch<BidResponse>(
        `/api/v1/auctions/${encodeURIComponent(auction.id)}/bids`,
        {
          method: "POST",
          headers: { "Idempotency-Key": crypto.randomUUID() },
          body: JSON.stringify({ amount: parsed }),
        }
      );
      await loadRoom();
      setNotice(
        `Bid placed for ${formatEtb(response.amount)}${response.replayed ? " (replayed safely)" : ""}.`
      );
    } catch (err: unknown) {
      handleActionError(err, "Unable to place bid.");
    } finally {
      setIsSubmitting(false);
    }
  }

  async function handleBuyNow() {
    if (!auction || auction.buyNowPrice == null) return;
    if (!window.confirm(`Purchase this lot immediately for ${formatEtb(auction.buyNowPrice)}?`)) {
      return;
    }
    setNotice(null);
    setActionError(null);
    setAuthNeeded(false);
    setIsBuyingNow(true);
    try {
      const response = await apiFetch<BuyNowResponse>(
        `/api/v1/auctions/${encodeURIComponent(auction.id)}/buy-now`,
        {
          method: "POST",
          headers: { "Idempotency-Key": crypto.randomUUID() },
        }
      );
      await loadRoom();
      setNotice(`Congratulations — Buy-Now completed for ${formatEtb(response.amount)}.`);
    } catch (err: unknown) {
      handleActionError(err, "Unable to complete Buy-Now purchase.");
    } finally {
      setIsBuyingNow(false);
    }
  }

  async function handleWithdrawBid(bidId: string) {
    if (!auction) return;
    if (!window.confirm("Withdraw this active bid?")) return;
    setNotice(null);
    setActionError(null);
    setAuthNeeded(false);
    setWithdrawingBidId(bidId);
    try {
      await apiFetch(
        `/api/v1/auctions/${encodeURIComponent(auction.id)}/bids/${encodeURIComponent(bidId)}`,
        { method: "DELETE" }
      );
      await loadRoom();
      setNotice("Bid withdrawn.");
    } catch (err: unknown) {
      handleActionError(err, "Only the bidder can withdraw their own active bid.");
    } finally {
      setWithdrawingBidId(null);
    }
  }

  if (isLoading) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[1320px] px-5 md:px-10 min-h-[70vh] grid gap-8 lg:grid-cols-12">
        <div className="lg:col-span-7 h-[460px] rounded-3xl bg-current/10 animate-pulse" />
        <div className="lg:col-span-5 h-[460px] rounded-3xl bg-current/10 animate-pulse" />
      </main>
    );
  }

  if (loadError || !auction) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10 min-h-[70vh]">
        <div className="glass rounded-3xl border rule p-8 md:p-12 space-y-5">
          <p className="label text-accent">Auction Room</p>
          <h1 className="font-display text-4xl md:text-5xl">Lot unavailable</h1>
          <p className="opacity-75 text-lg">{loadError ?? "Auction could not be loaded."}</p>
          <Link href="/auctions" className="btn btn-ink">
            Back to auctions
          </Link>
        </div>
      </main>
    );
  }

  const activeBids = bids.filter((b) => b.status === "ACTIVE");
  const highestActiveBid = activeBids.reduce((max, b) => (b.amount > max ? b.amount : max), 0);
  const minimumNextBid =
    highestActiveBid > 0 ? highestActiveBid + auction.bidIncrement : auction.startingPrice;
  const countdownTarget = auction.status === "SCHEDULED" ? auction.startsAt : auction.endsAt;

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1320px] px-5 md:px-10 min-h-[75vh] space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <Link
          href="/auctions"
          className="inline-flex items-center gap-2 text-sm opacity-70 hover:text-accent hover:opacity-100"
        >
          <ArrowLeft className="w-4 h-4" aria-hidden="true" />
          All auctions
        </Link>
        <button
          type="button"
          onClick={() => {
            loadRoom().catch(() => {});
          }}
          className="btn btn-line inline-flex items-center gap-1.5 text-sm"
        >
          <RefreshCw className="w-4 h-4" aria-hidden="true" />
          Refresh bids
        </button>
      </div>

      <div className="grid gap-10 lg:grid-cols-12 items-start">
        <section className="lg:col-span-7 space-y-6">
          <div className="glass glow-border rounded-3xl border rule p-3 md:p-5">
            <div className="rounded-2xl overflow-hidden bg-current/[0.04] min-h-[340px] grid place-items-center">
              {artwork?.imageUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={artwork.imageUrl}
                  alt={artwork.title}
                  className="w-full max-h-[540px] object-contain"
                />
              ) : (
                <Palette className="w-16 h-16 opacity-25" aria-hidden="true" />
              )}
            </div>
          </div>

          <div className="glass rounded-3xl border rule p-7 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h2 className="font-display text-3xl tracking-tight">Anonymized bid history</h2>
              <span className="text-xs opacity-65">{bids.length} total bid(s)</span>
            </div>
            {bids.length === 0 ? (
              <p className="text-sm opacity-70 py-4">
                No bids yet. Be the first to open bidding at {formatEtb(auction.startingPrice)}.
              </p>
            ) : (
              <ul className="divide-y rule">
                {bids.map((bid, idx) => (
                  <li key={bid.id} className="py-3.5 flex flex-wrap items-center justify-between gap-3 text-sm">
                    <div className="space-y-0.5">
                      <p className="font-medium text-base">
                        {formatEtb(bid.amount)}{" "}
                        {bid.status === "WITHDRAWN" ? (
                          <span className="pill bg-current/10 border-current/25 text-xs ml-2">
                            WITHDRAWN
                          </span>
                        ) : idx === 0 && highestActiveBid === bid.amount ? (
                          <span className="pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40 text-xs ml-2">
                            Leading
                          </span>
                        ) : null}
                      </p>
                      <p className="text-xs opacity-60">
                        {new Date(bid.createdAt).toLocaleString()}
                      </p>
                    </div>
                    {auction.status === "ACTIVE" && bid.status === "ACTIVE" && (
                      <button
                        type="button"
                        disabled={withdrawingBidId === bid.id}
                        onClick={() => handleWithdrawBid(bid.id)}
                        className="btn btn-line text-xs inline-flex items-center gap-1"
                      >
                        <Undo2 className="w-3.5 h-3.5" aria-hidden="true" />
                        {withdrawingBidId === bid.id ? "Withdrawing…" : "Withdraw"}
                      </button>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </div>
        </section>

        <aside className="lg:col-span-5 space-y-6">
          <div className="glass glow-border rounded-3xl border rule p-7 md:p-8 space-y-6">
            <div className="flex flex-wrap items-center gap-2">
              <span
                className={
                  auction.status === "ACTIVE"
                    ? "pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40"
                    : "pill bg-accent/15 text-accent border-accent/40"
                }
              >
                {auction.status}
              </span>
              <span className="pill border rule inline-flex items-center gap-1.5 text-xs">
                <Clock className="w-3.5 h-3.5 text-accent" aria-hidden="true" />
                {auction.status === "SCHEDULED"
                  ? `Opens in ${formatCountdown(countdownTarget, nowMs)}`
                  : auction.status === "ACTIVE"
                    ? `Closes in ${formatCountdown(countdownTarget, nowMs)}`
                    : "Closed"}
              </span>
            </div>

            <div className="space-y-1.5">
              <h1 className="font-display text-4xl md:text-5xl tracking-tight leading-[1.02]">
                {artwork?.title ?? `Lot ${auction.id.slice(0, 8)}`}
              </h1>
              {artwork && (
                <div className="flex flex-wrap gap-4 text-sm pt-1">
                  <Link
                    href={`/artists/${encodeURIComponent(artwork.artistId)}`}
                    className="text-accent hover:underline"
                  >
                    {artwork.artistName}
                  </Link>
                  <Link
                    href={`/artworks/${encodeURIComponent(artwork.id)}`}
                    className="opacity-70 hover:text-accent hover:opacity-100"
                  >
                    View artwork details
                  </Link>
                </div>
              )}
            </div>

            <div className="grid grid-cols-2 gap-4 pt-4 border-t rule">
              <div>
                <p className="label opacity-60">
                  {highestActiveBid > 0 ? "Current bid" : "Starting price"}
                </p>
                <p className="font-display text-3xl mt-1">
                  {formatEtb(highestActiveBid > 0 ? highestActiveBid : auction.startingPrice)}
                </p>
              </div>
              <div>
                <p className="label opacity-60">Min. next bid</p>
                <p className="font-display text-3xl text-accent mt-1">
                  {formatEtb(minimumNextBid)}
                </p>
              </div>
            </div>

            {notice && (
              <div className="rounded-2xl border border-emerald-400/40 bg-emerald-500/15 text-emerald-200 px-4 py-3 text-sm flex items-start gap-2">
                <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" aria-hidden="true" />
                <span>{notice}</span>
              </div>
            )}

            {actionError && (
              <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-4 py-3 text-sm flex items-start gap-2">
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" aria-hidden="true" />
                <div className="space-y-1">
                  <p>{actionError}</p>
                  {authNeeded && (
                    <Link href="/login" className="underline hover:text-white">
                      Sign in
                    </Link>
                  )}
                </div>
              </div>
            )}

            {auction.status === "ACTIVE" ? (
              <div className="space-y-5 pt-2 border-t rule">
                <form onSubmit={handlePlaceBid} className="space-y-4">
                  <div className="flex flex-wrap gap-2">
                    {[0, 1, 2].map((steps) => {
                      const suggested = minimumNextBid + steps * auction.bidIncrement;
                      return (
                        <button
                          key={steps}
                          type="button"
                          onClick={() => setBidAmount(String(suggested))}
                          className="btn btn-line text-xs"
                        >
                          {formatEtb(suggested)}
                        </button>
                      );
                    })}
                  </div>
                  <label className="block space-y-1.5 text-sm">
                    <span className="label opacity-70">Your bid (ETB)</span>
                    <input
                      type="number"
                      required
                      min="0.01"
                      step="0.01"
                      value={bidAmount}
                      onChange={(e) => setBidAmount(e.target.value)}
                      className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
                    />
                  </label>
                  <button
                    type="submit"
                    disabled={isSubmitting}
                    className="btn btn-ink w-full justify-center inline-flex items-center gap-2"
                  >
                    <Gavel className="w-4 h-4" aria-hidden="true" />
                    {isSubmitting ? "Submitting bid…" : "Place atomic bid"}
                  </button>
                </form>

                {auction.buyNowPrice != null && (
                  <button
                    type="button"
                    disabled={isBuyingNow}
                    onClick={handleBuyNow}
                    className="btn btn-line w-full justify-center inline-flex items-center gap-2 border-accent/50 text-accent"
                  >
                    <Zap className="w-4 h-4" aria-hidden="true" />
                    {isBuyingNow
                      ? "Processing…"
                      : `Buy now for ${formatEtb(auction.buyNowPrice)}`}
                  </button>
                )}

                <p className="text-xs opacity-60 leading-relaxed">
                  Every bid and buy-now submission sends a unique <code>Idempotency-Key</code> so
                  retries never duplicate charges or bids.
                </p>
              </div>
            ) : (
              <p className="text-sm opacity-75 pt-2 border-t rule">
                {auction.status === "SCHEDULED"
                  ? `Bidding opens ${new Date(auction.startsAt).toLocaleString()}.`
                  : "This auction is no longer accepting bids."}
              </p>
            )}
          </div>
        </aside>
      </div>
    </main>
  );
}
