"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import {
  BadgeCheck,
  Clock,
  ExternalLink,
  Globe,
  Info,
  Lock,
  MapPin,
  MessageSquare,
  Palette,
  Sparkles,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { ArtistPublicProfile } from "@/types/api";
import { ArtistReviewsAndBadges } from "./ArtistReviewsAndBadges";

function formatEtb(value: number): string {
  return `ETB ${new Intl.NumberFormat("en-US", {
    maximumFractionDigits: 0,
  }).format(value)}`;
}

export function ArtistPublicProfileView({ artistId }: { artistId: string }) {
  const [profile, setProfile] = useState<ArtistPublicProfile | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    apiFetch<ArtistPublicProfile>(`/api/v1/artists/${encodeURIComponent(artistId)}`)
      .then((data) => {
        if (!active) return;
        setProfile(data);
        setErrorMessage(null);
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && err.status === 404) {
          setErrorMessage("This artist profile is unavailable or has not been published yet.");
        } else if (err instanceof ApiClientError) {
          setErrorMessage(err.message);
        } else {
          setErrorMessage("Unable to load this artist profile right now.");
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
    };
  }, [artistId]);

  if (isLoading) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[1280px] px-5 md:px-10 min-h-[70vh] space-y-8">
        <div className="h-6 w-36 rounded-full bg-current/10 animate-pulse" />
        <div className="h-14 w-96 max-w-full rounded-xl bg-current/10 animate-pulse" />
        <div className="grid gap-6 lg:grid-cols-3">
          <div className="lg:col-span-2 h-64 rounded-3xl bg-current/10 animate-pulse" />
          <div className="h-64 rounded-3xl bg-current/10 animate-pulse" />
        </div>
      </main>
    );
  }

  if (errorMessage || !profile) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10 min-h-[70vh]">
        <div className="glass rounded-3xl border rule p-8 md:p-12 space-y-5">
          <p className="label text-accent">Artist Portfolio</p>
          <h1 className="font-display text-4xl md:text-5xl tracking-tight">Profile unavailable</h1>
          <p className="opacity-75 text-lg max-w-xl leading-relaxed">
            {errorMessage ?? "This artist profile could not be found."}
          </p>
          <div className="flex flex-wrap gap-3 pt-2">
            <Link href="/explore" className="btn btn-ink">
              Explore artworks
            </Link>
            <Link href="/apply" className="btn btn-line">
              Apply as an artist
            </Link>
          </div>
        </div>
      </main>
    );
  }

  const hasCommissionRates =
    profile.openForCommissions ||
    profile.startingCommissionEtb != null ||
    profile.commissionRates.length > 0;

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1280px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <section className="glass glow-border rounded-3xl border rule p-7 md:p-12 space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-6">
          <div className="space-y-4 max-w-3xl">
            <div className="flex flex-wrap items-center gap-2.5">
              <span className="label text-accent">Artist Portfolio</span>
              {profile.verifiedArtist && (
                <span className="pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40 inline-flex items-center gap-1.5">
                  <BadgeCheck className="w-3.5 h-3.5" aria-hidden="true" />
                  Verified Artist
                </span>
              )}
              {profile.visibility === "PRIVATE" && (
                <span className="pill bg-accent/15 text-accent border-accent/40 inline-flex items-center gap-1.5">
                  <Lock className="w-3.5 h-3.5" aria-hidden="true" />
                  Private preview
                </span>
              )}
              {profile.openForCommissions && (
                <span className="pill bg-accent/15 text-accent border-accent/40 inline-flex items-center gap-1.5">
                  <Sparkles className="w-3.5 h-3.5" aria-hidden="true" />
                  Open for commissions
                </span>
              )}
            </div>

            <h1 className="font-display text-5xl md:text-7xl tracking-tight leading-[0.98]">
              {profile.displayName}
            </h1>

            {profile.headline && (
              <p className="text-xl opacity-85 leading-relaxed">{profile.headline}</p>
            )}

            <div className="flex flex-wrap gap-x-6 gap-y-2 text-sm opacity-75">
              {profile.primaryMedium && (
                <span className="inline-flex items-center gap-1.5">
                  <Palette className="w-4 h-4 text-accent" aria-hidden="true" />
                  {profile.primaryMedium}
                </span>
              )}
              {profile.location && (
                <span className="inline-flex items-center gap-1.5">
                  <MapPin className="w-4 h-4 text-accent" aria-hidden="true" />
                  {profile.location}
                </span>
              )}
              {profile.websiteUrl && (
                <a
                  href={profile.websiteUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1.5 hover:text-accent transition-colors"
                >
                  <Globe className="w-4 h-4 text-accent" aria-hidden="true" />
                  Website
                  <ExternalLink className="w-3.5 h-3.5" aria-hidden="true" />
                </a>
              )}
            </div>
          </div>

          <div className="flex flex-wrap gap-3">
            <Link href={`/explore?artistId=${encodeURIComponent(profile.artistId)}`} className="btn btn-ink">
              View published portfolio
            </Link>
            <Link href="/messages" className="btn btn-line inline-flex items-center gap-2">
              <MessageSquare className="w-4 h-4" aria-hidden="true" />
              Request a commission
            </Link>
          </div>
        </div>
      </section>

      <div className="grid gap-8 lg:grid-cols-3">
        <section className="lg:col-span-2 space-y-8">
          <div className="glass rounded-3xl border rule p-7 md:p-9 space-y-4">
            <h2 className="font-display text-3xl tracking-tight">About the artist</h2>
            <p className="opacity-80 leading-relaxed whitespace-pre-line">
              {profile.bio && profile.bio.trim().length > 0
                ? profile.bio
                : "This artist has not added a detailed biography yet."}
            </p>
            <p className="text-xs opacity-60 pt-2 border-t rule">
              For privacy and safety, personal email addresses and phone numbers are never shown on
              public profiles. Use ArtCenter messaging to connect directly.
            </p>
          </div>

          {hasCommissionRates && (
            <div className="glass rounded-3xl border rule p-7 md:p-9 space-y-6">
              <div className="flex flex-wrap items-end justify-between gap-4">
                <div>
                  <p className="label text-accent">Pricing Guidance</p>
                  <h2 className="font-display text-3xl tracking-tight mt-1">
                    Custom commission rates
                  </h2>
                </div>
                {profile.startingCommissionEtb != null && (
                  <div className="text-right">
                    <p className="label opacity-65">Starting from</p>
                    <p className="font-display text-2xl text-accent">
                      {formatEtb(profile.startingCommissionEtb)}
                    </p>
                  </div>
                )}
              </div>

              <div className="rounded-2xl border border-accent/30 bg-accent/10 p-4 flex gap-3 items-start text-sm">
                <Info className="w-4 h-4 text-accent shrink-0 mt-0.5" aria-hidden="true" />
                <p className="opacity-90 leading-relaxed">
                  {profile.commissionRatesDisclaimer ??
                    "Displayed commission rates are informational starting points only, not binding offers. Final price and terms are established through the commission proposal workflow."}
                </p>
              </div>

              {profile.commissionRatesNote && (
                <p className="opacity-80 leading-relaxed whitespace-pre-line">
                  {profile.commissionRatesNote}
                </p>
              )}

              {profile.commissionRates.length > 0 && (
                <div className="grid gap-4 sm:grid-cols-2">
                  {profile.commissionRates.map((rate, index) => (
                    <article
                      key={`${rate.category}-${index}`}
                      className="rounded-2xl border rule p-5 space-y-2.5 bg-current/[0.02]"
                    >
                      <div className="flex items-start justify-between gap-3">
                        <h3 className="font-medium text-lg leading-snug">{rate.category}</h3>
                        <span className="pill border-accent/40 text-accent whitespace-nowrap">
                          From {formatEtb(rate.startingPriceEtb)}
                        </span>
                      </div>
                      {rate.unit && <p className="text-xs opacity-65">{rate.unit}</p>}
                      {rate.turnaroundEstimate && (
                        <p className="text-xs opacity-75 inline-flex items-center gap-1.5">
                          <Clock className="w-3.5 h-3.5 text-accent" aria-hidden="true" />
                          Est. turnaround: {rate.turnaroundEstimate}
                        </p>
                      )}
                      {rate.notes && (
                        <p className="text-sm opacity-75 leading-relaxed pt-1">{rate.notes}</p>
                      )}
                    </article>
                  ))}
                </div>
              )}
            </div>
          )}
        </section>

        <aside className="space-y-6">
          {(profile.socialLinks.length > 0 || profile.portfolioUrls.length > 0) && (
            <div className="glass rounded-3xl border rule p-6 space-y-5">
              {profile.socialLinks.length > 0 && (
                <div className="space-y-2.5">
                  <h2 className="label text-accent">Social links</h2>
                  <ul className="space-y-2 text-sm">
                    {profile.socialLinks.map((url) => (
                      <li key={url}>
                        <a
                          href={url}
                          target="_blank"
                          rel="noreferrer"
                          className="inline-flex items-center gap-1.5 opacity-80 hover:text-accent hover:opacity-100 transition-colors break-all"
                        >
                          <ExternalLink className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                          {url}
                        </a>
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              {profile.portfolioUrls.length > 0 && (
                <div className="space-y-2.5 pt-2 border-t rule">
                  <h2 className="label text-accent">Featured references</h2>
                  <ul className="space-y-2 text-sm">
                    {profile.portfolioUrls.map((url) => (
                      <li key={url}>
                        <a
                          href={url}
                          target="_blank"
                          rel="noreferrer"
                          className="inline-flex items-center gap-1.5 opacity-80 hover:text-accent hover:opacity-100 transition-colors break-all"
                        >
                          <ExternalLink className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                          {url}
                        </a>
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          )}

          <div className="glass rounded-3xl border rule p-6 space-y-3 text-sm opacity-80">
            <h2 className="label text-accent">Next steps</h2>
            <p className="leading-relaxed">
              Browse {profile.displayName}&apos;s published pieces or open a conversation to discuss
              scope, dimensions, timeline, and a formal commission quote.
            </p>
            <div className="pt-2 flex flex-col gap-2">
              <Link href={`/explore?artistId=${encodeURIComponent(profile.artistId)}`} className="btn btn-line w-full justify-center">
                Browse artworks
              </Link>
              <Link href="/messages" className="btn btn-ink w-full justify-center">
                Start commission inquiry
              </Link>
            </div>
          </div>
        </aside>
      </div>
      <ArtistReviewsAndBadges artistId={profile.artistId} />
    </main>
  );
}
