"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { BadgeCheck, ExternalLink } from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { GlassCard } from "@/components/ui";

interface CuratorProfile {
  userId: string;
  curatorialBio: string;
  affiliatedInstitution?: string | null;
  portfolioUrls: string[];
  badges: Array<{ category: string; label: string; scope: string }>;
  authorizedAt: string;
}

export function CuratorPublicProfileView({ curatorId }: { curatorId: string }) {
  const { data, isLoading, error } = useQuery({
    queryKey: ["curators", curatorId],
    queryFn: () => apiFetch<CuratorProfile>(`/api/v1/curators/${encodeURIComponent(curatorId)}`),
    retry: false,
  });

  if (isLoading) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10">
        <div className="h-64 rounded-3xl bg-current/10 animate-pulse" />
      </main>
    );
  }

  if (error || !data) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10 min-h-[70vh]">
        <GlassCard className="p-10 space-y-4">
          <p className="label text-accent">Curator Profile · ART-66</p>
          <h1 className="font-display text-4xl">Profile unavailable</h1>
          <p className="opacity-75 text-sm">
            {error instanceof ApiClientError
              ? error.message
              : "This curator profile is not active or does not exist."}
          </p>
          <Link href="/exhibitions" className="btn btn-ink inline-flex">
            Browse exhibitions
          </Link>
        </GlassCard>
      </main>
    );
  }

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10 min-h-[70vh] space-y-6">
      <GlassCard className="p-8 md:p-12 space-y-6">
        <div className="flex flex-wrap items-center gap-2">
          <span className="label text-accent">Authorized Curator</span>
          {data.badges.map((b) => (
            <span
              key={b.label}
              title={b.scope}
              className="pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40 inline-flex items-center gap-1.5"
            >
              <BadgeCheck className="w-3.5 h-3.5" aria-hidden="true" />
              {b.label}
            </span>
          ))}
        </div>
        {data.badges.length > 0 ? (
          <p className="text-xs opacity-70">
            Professional credentials do not verify artwork authenticity or guarantee transaction reliability.
          </p>
        ) : null}
        <h1 className="font-display text-4xl md:text-6xl">
          {data.affiliatedInstitution ?? "Independent Curator"}
        </h1>
        <p className="text-lg opacity-80 leading-relaxed">{data.curatorialBio}</p>
        {data.portfolioUrls.length > 0 ? (
          <div className="space-y-2 pt-2 border-t rule">
            <p className="label opacity-70">References</p>
            <ul className="space-y-1.5 text-sm">
              {data.portfolioUrls.map((url) => (
                <li key={url}>
                  <a
                    href={url}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1.5 hover:text-accent"
                  >
                    <ExternalLink className="w-3.5 h-3.5" aria-hidden="true" />
                    {url}
                  </a>
                </li>
              ))}
            </ul>
          </div>
        ) : null}
        <p className="text-xs opacity-55">
          Authorized on {new Date(data.authorizedAt).toLocaleDateString()}
        </p>
      </GlassCard>
    </main>
  );
}
