import Link from "next/link";
import type { CuratorApplicationResponse } from "@/types/api";
import { GlassCard, StatusBanner } from "@/components/ui";

export function CuratorStatusCard({
  application,
}: {
  application: CuratorApplicationResponse;
}) {
  return (
    <GlassCard reveal className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b rule pb-5">
        <div>
          <p className="label text-accent">Curator Application Status</p>
          <h2 className="font-display text-3xl mt-1">
            {application.affiliatedInstitution || "Independent Curator"}
          </h2>
        </div>
        <span className="chip is-on font-semibold">{application.status}</span>
      </div>

      <p className="text-sm leading-relaxed opacity-85">{application.curatorialBio}</p>

      {application.portfolioUrls.length > 0 && (
        <div>
          <p className="label opacity-60">Reference links</p>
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
      )}

      {application.invitationToken && (
        <StatusBanner tone="info">
          Linked to administrator invitation token. Curator privileges are still granted only
          after formal review approval (ART-66).
        </StatusBanner>
      )}

      {application.reviewerNote && (
        <StatusBanner tone={application.status === "REJECTED" ? "error" : "info"}>
          <p className="label opacity-80 mb-1">Reviewer feedback</p>
          <p>{application.reviewerNote}</p>
        </StatusBanner>
      )}

      <div className="flex flex-wrap gap-3 pt-2">
        <Link href="/dashboard" className="btn btn-ink">
          Go to dashboard
        </Link>
        <Link href="/exhibitions" className="btn btn-line">
          Browse exhibitions
        </Link>
      </div>
    </GlassCard>
  );
}
