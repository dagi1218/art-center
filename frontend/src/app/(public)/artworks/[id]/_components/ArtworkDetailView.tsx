"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import {
  ArrowLeft,
  Calendar,
  Maximize2,
  Palette,
  Ruler,
  ShieldAlert,
  Tag,
  UserRound,
  X,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { PublicArtworkDetail } from "@/types/api";
import { ArtworkActionPanels } from "./ArtworkActionPanels";

function formatEtb(value: number): string {
  return `ETB ${new Intl.NumberFormat("en-US", { maximumFractionDigits: 0 }).format(value)}`;
}

function statusPillClass(status: string): string {
  if (status === "Available") {
    return "pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40";
  }
  if (status === "Reserved" || status === "In auction") {
    return "pill bg-accent/15 text-accent border-accent/40";
  }
  return "pill bg-current/10 border-current/25";
}

export function ArtworkDetailView({ artworkId }: { artworkId: string }) {
  const [artwork, setArtwork] = useState<PublicArtworkDetail | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [lightboxOpen, setLightboxOpen] = useState(false);

  useEffect(() => {
    let active = true;
    apiFetch<PublicArtworkDetail>(`/api/v1/artworks/${encodeURIComponent(artworkId)}`)
      .then((data) => {
        if (!active) return;
        setArtwork(data);
        setErrorMessage(null);
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && err.status === 404) {
          setErrorMessage("This artwork is unavailable or has not been published publicly.");
        } else {
          setErrorMessage(
            err instanceof ApiClientError ? err.message : "Unable to load this artwork right now."
          );
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, [artworkId]);

  if (isLoading) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[1320px] px-5 md:px-10 min-h-[70vh] grid gap-10 lg:grid-cols-12">
        <div className="lg:col-span-7 h-[520px] rounded-3xl bg-current/10 animate-pulse" />
        <div className="lg:col-span-5 space-y-5">
          <div className="h-6 w-32 rounded bg-current/10 animate-pulse" />
          <div className="h-14 w-3/4 rounded bg-current/10 animate-pulse" />
          <div className="h-64 rounded-3xl bg-current/10 animate-pulse" />
        </div>
      </main>
    );
  }

  if (errorMessage || !artwork) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10 min-h-[70vh]">
        <div className="glass rounded-3xl border rule p-8 md:p-12 space-y-5">
          <p className="label text-accent">Artwork Detail</p>
          <h1 className="font-display text-4xl md:text-5xl">Artwork unavailable</h1>
          <p className="opacity-75 text-lg max-w-xl">
            {errorMessage ?? "This artwork could not be found."}
          </p>
          <Link href="/explore" className="btn btn-ink">
            Back to Explore
          </Link>
        </div>
      </main>
    );
  }

  const saleStatus = artwork.saleAvailabilityStatus ?? artwork.status;

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1320px] px-5 md:px-10 min-h-[75vh] space-y-8">
      <Link
        href="/explore"
        className="inline-flex items-center gap-2 text-sm opacity-70 hover:text-accent hover:opacity-100 transition-colors"
      >
        <ArrowLeft className="w-4 h-4" aria-hidden="true" />
        Back to Explore
      </Link>

      <div className="grid gap-10 lg:grid-cols-12 items-start">
        <div className="lg:col-span-7 space-y-6">
          <div className="glass glow-border rounded-3xl border rule p-3 md:p-5 relative group">
            <div className="rounded-2xl overflow-hidden bg-current/[0.04] min-h-[380px] grid place-items-center relative">
              {artwork.imageUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={artwork.imageUrl}
                  alt={artwork.title}
                  className="w-full max-h-[680px] object-contain"
                />
              ) : (
                <Palette className="w-16 h-16 opacity-25" aria-hidden="true" />
              )}
              {artwork.imageUrl && (
                <button
                  type="button"
                  onClick={() => setLightboxOpen(true)}
                  aria-label="Inspect artwork full screen"
                  className="btn btn-ink absolute bottom-4 right-4 inline-flex items-center gap-1.5 opacity-90 hover:opacity-100"
                >
                  <Maximize2 className="w-4 h-4" aria-hidden="true" />
                  Inspect
                </button>
              )}
            </div>
          </div>

          <section className="glass rounded-3xl border rule p-7 space-y-4">
            <h2 className="font-display text-3xl tracking-tight">Curatorial notes & description</h2>
            <p className="opacity-80 leading-relaxed whitespace-pre-line">
              {artwork.description && artwork.description.trim().length > 0
                ? artwork.description
                : "No additional description has been provided for this artwork yet."}
            </p>
            {artwork.tags.length > 0 && (
              <div className="flex flex-wrap gap-2 pt-2">
                {artwork.tags.map((tag) => (
                  <span key={tag} className="pill border rule text-xs inline-flex items-center gap-1">
                    <Tag className="w-3 h-3 opacity-60" aria-hidden="true" />
                    {tag}
                  </span>
                ))}
              </div>
            )}
          </section>

          {(artwork.authenticityDeclaration || artwork.authenticityConfirmed) && (
            <section className="glass rounded-3xl border rule p-7 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="font-display text-2xl tracking-tight">Authenticity declaration</h2>
                <span className="pill bg-accent/15 text-accent border-accent/40 inline-flex items-center gap-1.5 text-xs">
                  <ShieldAlert className="w-3.5 h-3.5" aria-hidden="true" />
                  Artist-provided · not independently verified
                </span>
              </div>
              <p className="text-sm opacity-80 leading-relaxed whitespace-pre-line">
                {artwork.authenticityDeclaration ??
                  "The artist confirmed this work is original when creating the listing."}
              </p>
              {artwork.authenticityEvidenceUrl && (
                <a
                  href={artwork.authenticityEvidenceUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="text-sm text-accent underline"
                >
                  View supporting reference
                </a>
              )}
            </section>
          )}
        </div>

        <aside className="lg:col-span-5 space-y-6">
          <div className="glass glow-border rounded-3xl border rule p-7 md:p-8 space-y-5">
            <div className="flex flex-wrap items-center gap-2">
              <span className={statusPillClass(saleStatus)}>{saleStatus}</span>
              {artwork.category && <span className="pill border rule">{artwork.category}</span>}
              {artwork.visibility !== "PUBLIC" && (
                <span className="pill bg-accent/15 text-accent border-accent/40">
                  {artwork.visibility}
                </span>
              )}
            </div>

            <div className="space-y-2">
              <h1 className="font-display text-4xl md:text-5xl tracking-tight leading-[1.02]">
                {artwork.title}
              </h1>
              <Link
                href={`/artists/${encodeURIComponent(artwork.artistId)}`}
                className="inline-flex items-center gap-2 text-lg text-accent hover:underline"
              >
                <UserRound className="w-4 h-4" aria-hidden="true" />
                {artwork.artistName}
              </Link>
            </div>

            <div className="pt-2 border-t rule">
              <p className="label opacity-65">Listing price</p>
              <p className="font-display text-4xl mt-1">{formatEtb(artwork.priceEtb)}</p>
            </div>

            <dl className="grid grid-cols-2 gap-4 pt-4 border-t rule text-sm">
              <div>
                <dt className="label opacity-60 flex items-center gap-1">
                  <Palette className="w-3.5 h-3.5" aria-hidden="true" />
                  Medium
                </dt>
                <dd className="mt-1">{artwork.medium}</dd>
              </div>
              <div>
                <dt className="label opacity-60 flex items-center gap-1">
                  <Ruler className="w-3.5 h-3.5" aria-hidden="true" />
                  Dimensions
                </dt>
                <dd className="mt-1">{artwork.dimensions}</dd>
              </div>
              <div>
                <dt className="label opacity-60 flex items-center gap-1">
                  <Calendar className="w-3.5 h-3.5" aria-hidden="true" />
                  Year
                </dt>
                <dd className="mt-1">{artwork.year}</dd>
              </div>
              <div>
                <dt className="label opacity-60">Auction status</dt>
                <dd className="mt-1">{artwork.auctionParticipationStatus.replaceAll("_", " ")}</dd>
              </div>
            </dl>
          </div>

          <ArtworkActionPanels artwork={artwork} />
        </aside>
      </div>

      {lightboxOpen && artwork.imageUrl && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label={`${artwork.title} full view`}
          className="fixed inset-0 z-50 bg-black/90 backdrop-blur-md grid place-items-center p-6"
          onClick={() => setLightboxOpen(false)}
        >
          <button
            type="button"
            aria-label="Close full view"
            onClick={() => setLightboxOpen(false)}
            className="btn btn-line text-white border-white/30 fixed top-6 right-6 inline-flex items-center gap-1.5"
          >
            <X className="w-4 h-4" aria-hidden="true" />
            Close
          </button>
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            src={artwork.imageUrl}
            alt={artwork.title}
            className="max-w-full max-h-[88vh] object-contain rounded-xl"
            onClick={(e) => e.stopPropagation()}
          />
        </div>
      )}
    </main>
  );
}
