"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Clock, Gavel, Palette, Zap } from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { AuctionResponse, AuctionStatus, PublicArtworkDetail } from "@/types/api";

type StatusTab = "ALL" | "ACTIVE" | "SCHEDULED" | "CLOSED";

function formatEtb(value: number): string {
  return `ETB ${new Intl.NumberFormat("en-US", { maximumFractionDigits: 0 }).format(value)}`;
}

function statusPillClass(status: AuctionStatus): string {
  if (status === "ACTIVE") {
    return "pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40";
  }
  if (status === "SCHEDULED" || status === "APPROVED") {
    return "pill bg-accent/15 text-accent border-accent/40";
  }
  return "pill bg-current/10 border-current/25";
}

function formatShortTime(iso: string): string {
  return new Date(iso).toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function AuctionsListView() {
  const [tab, setTab] = useState<StatusTab>("ALL");
  const [auctions, setAuctions] = useState<AuctionResponse[]>([]);
  const [artworkMap, setArtworkMap] = useState<Record<string, PublicArtworkDetail>>({});
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const query = tab === "ALL" ? "" : `?status=${tab}`;
    apiFetch<AuctionResponse[]>(`/api/v1/auctions${query}`)
      .then((rows) => {
        if (!active) return;
        setAuctions(rows);
        setErrorMessage(null);
        const uniqueArtworkIds = Array.from(new Set(rows.map((r) => r.artworkId)));
        uniqueArtworkIds.forEach((artworkId) => {
          apiFetch<PublicArtworkDetail>(`/api/v1/artworks/${encodeURIComponent(artworkId)}`)
            .then((art) => {
              if (!active) return;
              setArtworkMap((prev) => ({ ...prev, [artworkId]: art }));
            })
            .catch(() => {
              // Card falls back cleanly when artwork metadata is unavailable.
            });
        });
      })
      .catch((err: unknown) => {
        if (!active) return;
        setErrorMessage(
          err instanceof ApiClientError ? err.message : "Unable to load auctions right now."
        );
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
    };
  }, [tab]);

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-8">
      <section className="space-y-4">
        <p className="label text-accent">Timed Auctions</p>
        <div className="flex flex-wrap items-end justify-between gap-6">
          <div className="max-w-3xl">
            <h1 className="font-display text-5xl md:text-7xl tracking-tight leading-[0.98]">
              Live &amp; upcoming lots
            </h1>
            <p className="mt-3 opacity-75 text-lg leading-relaxed">
              Atomic bidding with idempotency protection, instant buy-now lots, and transparent
              anonymized bid histories.
            </p>
          </div>
          <Link href="/explore" className="btn btn-line">
            Explore catalog
          </Link>
        </div>
      </section>

      <div className="flex flex-wrap gap-2 border-b rule pb-4" role="tablist" aria-label="Auction status">
        {(["ALL", "ACTIVE", "SCHEDULED", "CLOSED"] as StatusTab[]).map((option) => (
          <button
            key={option}
            type="button"
            role="tab"
            aria-selected={tab === option}
            onClick={() => {
              setIsLoading(true);
              setTab(option);
            }}
            className={tab === option ? "btn btn-ink" : "btn btn-line"}
          >
            {option === "ALL" ? "All lots" : option.charAt(0) + option.slice(1).toLowerCase()}
          </button>
        ))}
      </div>

      {errorMessage && (
        <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-5 py-4 text-sm">
          {errorMessage}
        </div>
      )}

      {isLoading ? (
        <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {Array.from({ length: 6 }).map((_, idx) => (
            <div key={idx} className="glass rounded-3xl border rule overflow-hidden animate-pulse">
              <div className="h-52 bg-current/10" />
              <div className="p-5 space-y-3">
                <div className="h-4 w-24 rounded bg-current/10" />
                <div className="h-6 w-2/3 rounded bg-current/10" />
                <div className="h-10 w-full rounded-full bg-current/10" />
              </div>
            </div>
          ))}
        </div>
      ) : auctions.length === 0 ? (
        <div className="glass rounded-3xl border rule p-10 text-center space-y-4">
          <Gavel className="w-10 h-10 opacity-40 mx-auto" aria-hidden="true" />
          <h2 className="font-display text-3xl">No auctions in this category yet</h2>
          <p className="opacity-70 max-w-md mx-auto">
            Switch status tabs or explore published artworks available for direct inquiry and
            commission.
          </p>
          <Link href="/explore" className="btn btn-ink">
            Browse artworks
          </Link>
        </div>
      ) : (
        <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {auctions.map((auction) => {
            const art = artworkMap[auction.artworkId];
            return (
              <Link
                key={auction.id}
                href={`/auctions/${encodeURIComponent(auction.id)}`}
                className="group glass glow-border rounded-3xl border rule overflow-hidden flex flex-col transition-transform duration-300 hover:-translate-y-1"
              >
                <div className="h-52 bg-current/[0.04] relative overflow-hidden grid place-items-center">
                  {art?.imageUrl ? (
                    // eslint-disable-next-line @next/next/no-img-element
                    <img
                      src={art.imageUrl}
                      alt={art.title}
                      className="w-full h-full object-cover transition-transform duration-500 group-hover:scale-105"
                    />
                  ) : (
                    <Palette className="w-12 h-12 opacity-25" aria-hidden="true" />
                  )}
                  <span className={`${statusPillClass(auction.status)} absolute top-3 left-3 backdrop-blur-sm`}>
                    {auction.status}
                  </span>
                  {auction.buyNowPrice != null && auction.status === "ACTIVE" && (
                    <span className="pill bg-black/65 text-accent border-accent/40 backdrop-blur-sm absolute top-3 right-3 inline-flex items-center gap-1">
                      <Zap className="w-3 h-3" aria-hidden="true" />
                      Buy now
                    </span>
                  )}
                </div>

                <div className="p-5 flex-1 flex flex-col gap-3">
                  <div>
                    <h2 className="font-display text-2xl leading-tight group-hover:text-accent transition-colors">
                      {art?.title ?? `Lot ${auction.id.slice(0, 8)}`}
                    </h2>
                    {art?.artistName && <p className="text-sm opacity-70 mt-0.5">{art.artistName}</p>}
                  </div>

                  <div className="grid grid-cols-2 gap-3 text-sm pt-2 border-t rule">
                    <div>
                      <p className="label opacity-60">Starting bid</p>
                      <p className="font-medium mt-0.5">{formatEtb(auction.startingPrice)}</p>
                    </div>
                    <div>
                      <p className="label opacity-60">Increment</p>
                      <p className="font-medium mt-0.5">+{formatEtb(auction.bidIncrement)}</p>
                    </div>
                  </div>

                  <div className="mt-auto pt-3 border-t rule flex items-center justify-between text-xs opacity-70">
                    <span className="inline-flex items-center gap-1.5">
                      <Clock className="w-3.5 h-3.5 text-accent" aria-hidden="true" />
                      {auction.status === "SCHEDULED"
                        ? `Starts ${formatShortTime(auction.startsAt)}`
                        : `Ends ${formatShortTime(auction.endsAt)}`}
                    </span>
                    <span className="text-accent font-medium">Enter room →</span>
                  </div>
                </div>
              </Link>
            );
          })}
        </div>
      )}
    </main>
  );
}
