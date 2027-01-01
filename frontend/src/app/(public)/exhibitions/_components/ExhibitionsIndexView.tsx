"use client";

import Link from "next/link";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { GlassCard, StatusBanner } from "@/components/ui";

export interface ExhibitionSummary {
  id: string;
  title: string;
  description: string;
  format: string;
  organizerType: string;
  organizerId: string;
  visibility: string;
  status: string;
  startsAt?: string | null;
  endsAt?: string | null;
  openCall: boolean;
}

interface ExhibitionPage {
  items: ExhibitionSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export function ExhibitionsIndexView() {
  const [statusFilter, setStatusFilter] = useState<string>("ALL");

  const { data, isLoading, error } = useQuery({
    queryKey: ["exhibitions", "public"],
    queryFn: () => apiFetch<ExhibitionPage>("/api/v1/exhibitions?page=0&size=40"),
    retry: false,
  });

  const filtered = (data?.items ?? []).filter(
    (ex) => statusFilter === "ALL" || ex.status === statusFilter,
  );

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <div className="flex flex-wrap items-end justify-between gap-6">
        <div>
          <p className="label text-accent">Exhibitions</p>
          <h1 className="font-display text-5xl md:text-7xl tracking-tight mt-2">
            Current &amp; upcoming shows
          </h1>
          <p className="mt-3 max-w-2xl opacity-75 text-lg leading-relaxed">
            Explore curated virtual and physical exhibitions, open calls for artists, and 3D gallery rooms.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {["ALL", "ACTIVE", "UPCOMING", "CLOSED"].map((st) => (
            <button
              key={st}
              type="button"
              onClick={() => setStatusFilter(st)}
              className={`chip ${statusFilter === st ? "is-on" : ""}`}
            >
              {st}
            </button>
          ))}
        </div>
      </div>

      {error ? (
        <StatusBanner tone="error">Unable to load exhibitions right now.</StatusBanner>
      ) : null}

      {isLoading ? (
        <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-3">
          {[0, 1, 2].map((i) => (
            <div key={i} className="h-64 rounded-3xl bg-current/10 animate-pulse" />
          ))}
        </div>
      ) : filtered.length === 0 ? (
        <GlassCard className="p-10 text-center space-y-4">
          <p className="font-display text-3xl">No exhibitions published yet</p>
          <p className="opacity-70 text-sm">
            Check back soon for curated group shows and open calls.
          </p>
          <Link href="/explore" className="btn btn-line inline-flex">
            Explore artworks
          </Link>
        </GlassCard>
      ) : (
        <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-3">
          {filtered.map((ex) => (
            <GlassCard key={ex.id} className="p-6 flex flex-col justify-between gap-5">
              <div className="space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="label text-accent">{ex.format}</span>
                  <span className="pill text-xs">{ex.status}</span>
                </div>
                <h2 className="font-display text-3xl leading-tight">{ex.title}</h2>
                <p className="text-sm opacity-75 line-clamp-3 leading-relaxed">
                  {ex.description}
                </p>
                {ex.openCall ? (
                  <p className="text-xs text-accent font-medium">Open call accepting submissions</p>
                ) : null}
              </div>
              <div className="flex flex-wrap gap-2 pt-2 border-t rule">
                <Link href={`/exhibitions/${encodeURIComponent(ex.id)}`} className="btn btn-ink">
                  View show
                </Link>
                <Link
                  href={`/exhibitions/${encodeURIComponent(ex.id)}/room`}
                  className="btn btn-line"
                >
                  {ex.format.toUpperCase().includes("3D") ? "3D room" : "2D exhibition"}
                </Link>
              </div>
            </GlassCard>
          ))}
        </div>
      )}
    </main>
  );
}
