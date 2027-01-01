"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { ArtistApplicationHistoryEntry, ArtistApplicationResponse } from "@/types/api";
import { GlassCard, StatusBanner } from "@/components/ui";
import { ApplicationHistoryTimeline } from "./ApplicationHistoryTimeline";

export function ApplicationStatusCard({
  application,
  onResubmit,
}: {
  application: ArtistApplicationResponse;
  onResubmit?: () => void;
}) {
  const { data: history = [], isLoading: historyLoading } = useQuery({
    queryKey: ["onboarding", "artist", "history", application.id, application.status],
    queryFn: () =>
      apiFetch<ArtistApplicationHistoryEntry[]>(
        "/api/v1/onboarding/artist/application/history",
      ),
  });

  return (
    <GlassCard reveal className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b rule pb-5">
        <div>
          <p className="label text-accent">Application Status</p>
          <h2 className="font-display text-3xl mt-1">{application.displayName}</h2>
        </div>
        <span className="chip is-on font-semibold">{application.status}</span>
      </div>

      <dl className="grid sm:grid-cols-2 gap-4 text-sm">
        <div>
          <dt className="label opacity-60">Primary discipline</dt>
          <dd className="mt-1 font-medium">{application.primaryMedium}</dd>
        </div>
        <div>
          <dt className="label opacity-60">Location</dt>
          <dd className="mt-1 font-medium">{application.location || "Not specified"}</dd>
        </div>
        <div>
          <dt className="label opacity-60">Submitted</dt>
          <dd className="mt-1 num opacity-80">
            {new Date(application.submittedAt).toLocaleDateString()}
          </dd>
        </div>
        {application.websiteUrl && (
          <div>
            <dt className="label opacity-60">Website</dt>
            <dd className="mt-1 truncate">
              <a
                href={application.websiteUrl}
                target="_blank"
                rel="noreferrer"
                className="ulink"
              >
                {application.websiteUrl}
              </a>
            </dd>
          </div>
        )}
      </dl>

      <div>
        <p className="label opacity-60">Artist statement</p>
        <p className="mt-2 text-sm leading-relaxed opacity-85">{application.statement}</p>
      </div>

      <div>
        <p className="label opacity-60">Portfolio references</p>
        <ul className="mt-2 space-y-1.5 text-sm">
          {application.portfolioUrls.map((url) => (
            <li key={url} className="truncate">
              <a href={url} target="_blank" rel="noreferrer" className="ulink">
                {url}
              </a>
            </li>
          ))}
        </ul>
      </div>

      {application.reviewerNote && (
        <StatusBanner tone={application.status === "REJECTED" ? "error" : "info"}>
          <p className="label opacity-80 mb-1">Reviewer feedback</p>
          <p>{application.reviewerNote}</p>
        </StatusBanner>
      )}

      <div className="pt-2 border-t rule space-y-3">
        <p className="label opacity-60">Application history</p>
        <ApplicationHistoryTimeline entries={history} isLoading={historyLoading} />
      </div>

      <div className="flex flex-wrap gap-3 pt-2">
        {application.status === "REJECTED" && onResubmit && (
          <button type="button" onClick={onResubmit} className="btn btn-ink">
            Revise &amp; resubmit
          </button>
        )}
        <Link
          href="/dashboard"
          className={application.status === "REJECTED" ? "btn btn-line" : "btn btn-ink"}
        >
          {application.status === "PENDING" ? "Open pending workspace" : "Go to dashboard"}
        </Link>
        <Link href="/explore" className="btn btn-line">
          Explore artworks
        </Link>
      </div>
    </GlassCard>
  );
}
