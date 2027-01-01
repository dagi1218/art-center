"use client";

import Link from "next/link";
import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { GlassCard, StatusBanner } from "@/components/ui";
import type { ExhibitionSummary } from "../../_components/ExhibitionsIndexView";
import { useQueryClient } from "@tanstack/react-query";

interface ExhibitionArtwork {
  id: string;
  title: string;
  artistName: string;
  imageUrl: string;
  medium: string;
  description?: string | null;
  priceEtb?: number | null;
}

export function ExhibitionDetailView({ exhibitionId }: { exhibitionId: string }) {
  const [artworkId, setArtworkId] = useState("");
  const [curatorNote, setCuratorNote] = useState("");
  const [submitMsg, setSubmitMsg] = useState("");
  const [submitErr, setSubmitErr] = useState("");
  const queryClient = useQueryClient();

  const { data, isLoading, error } = useQuery({
    queryKey: ["exhibitions", exhibitionId],
    queryFn: () =>
      apiFetch<ExhibitionSummary>(`/api/v1/exhibitions/${encodeURIComponent(exhibitionId)}`),
    retry: false,
  });

  const submitMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/api/v1/exhibitions/${encodeURIComponent(exhibitionId)}/submissions`, {
        method: "POST",
        body: JSON.stringify({
          artworkId: artworkId.trim(),
          curatorNote: curatorNote.trim() || undefined,
        }),
      }),
    onSuccess: () => {
      setSubmitErr("");
      setSubmitMsg("Artwork submission sent for curatorial review.");
      setArtworkId("");
      setCuratorNote("");
    },
    onError: (err) => {
      setSubmitMsg("");
      setSubmitErr(err instanceof ApiClientError ? err.message : "Could not submit artwork.");
    },
  });

  const favoritesQuery = useQuery({
    queryKey: ["exhibition-favorites"],
    queryFn: () => apiFetch<string[]>("/api/v1/exhibitions/favorites"),
    retry: false,
  });
  const artworkIdsQuery = useQuery({
    queryKey: ["exhibition-artwork-ids", exhibitionId],
    queryFn: () => apiFetch<string[]>(`/api/v1/exhibitions/${encodeURIComponent(exhibitionId)}/artworks`),
    retry: false,
  });
  const artworksQuery = useQuery({
    queryKey: ["exhibition-artworks", exhibitionId, artworkIdsQuery.data],
    enabled: Boolean(artworkIdsQuery.data?.length),
    queryFn: async () => Promise.all((artworkIdsQuery.data ?? []).map((id) =>
      apiFetch<ExhibitionArtwork>(`/api/v1/artworks/${encodeURIComponent(id)}`))),
  });
  const favoriteMutation = useMutation({
    mutationFn: (isFavorite: boolean) => apiFetch<void>(
      `/api/v1/exhibitions/${encodeURIComponent(exhibitionId)}/favorite`,
      { method: isFavorite ? "DELETE" : "PUT" },
    ),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["exhibition-favorites"] }),
  });
  const interestMutation = useMutation({
    mutationFn: (artworkId: string) => apiFetch<void>(
      `/api/v1/exhibitions/${encodeURIComponent(exhibitionId)}/artworks/${encodeURIComponent(artworkId)}/interest`,
      { method: "POST" },
    ),
  });

  if (isLoading) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[1280px] px-5 md:px-10 space-y-6">
        <div className="h-12 w-2/3 rounded-xl bg-current/10 animate-pulse" />
        <div className="h-64 rounded-3xl bg-current/10 animate-pulse" />
      </main>
    );
  }

  if (error || !data) {
    return (
      <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10 min-h-[70vh]">
        <GlassCard className="p-10 space-y-4">
          <p className="label text-accent">Exhibition Detail</p>
          <h1 className="font-display text-4xl">Exhibition unavailable</h1>
          <p className="opacity-75 text-sm">
            {error instanceof ApiClientError
              ? error.message
              : "This exhibition may be private, still in draft, or does not exist."}
          </p>
          <div className="flex gap-3 pt-2">
            <Link href="/exhibitions" className="btn btn-ink">
              All exhibitions
            </Link>
            <Link href={`/exhibitions/${encodeURIComponent(exhibitionId)}/room`} className="btn btn-line">
              Open 3D room
            </Link>
          </div>
        </GlassCard>
      </main>
    );
  }

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1280px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <div className="flex flex-wrap items-start justify-between gap-6">
        <div className="space-y-4 max-w-3xl">
          <div className="flex flex-wrap items-center gap-2">
            <span className="label text-accent">{data.format}</span>
            <span className="pill text-xs">{data.status}</span>
            <span className="pill text-xs">{data.visibility}</span>
          </div>
          <h1 className="font-display text-5xl md:text-7xl tracking-tight">{data.title}</h1>
          <p className="text-lg opacity-80 leading-relaxed">{data.description}</p>
          {data.startsAt || data.endsAt ? (
            <p className="text-sm opacity-65">
              {data.startsAt ? `Opens: ${new Date(data.startsAt).toLocaleDateString()}` : ""}
              {data.startsAt && data.endsAt ? " · " : ""}
              {data.endsAt ? `Closes: ${new Date(data.endsAt).toLocaleDateString()}` : ""}
            </p>
          ) : null}
        </div>
        <div className="flex flex-wrap gap-3">
          <button
            type="button"
            className="btn btn-line"
            disabled={favoriteMutation.isPending || favoritesQuery.isError}
            onClick={() => favoriteMutation.mutate((favoritesQuery.data ?? []).includes(data.id))}
          >
            {(favoritesQuery.data ?? []).includes(data.id) ? "Remove favorite" : "Favorite show"}
          </button>
          <Link href={`/exhibitions/${encodeURIComponent(data.id)}/room`} className="btn btn-ink">
            {data.format.toUpperCase().includes("3D") ? "Enter 3D exhibition room" : "View exhibition room"}
          </Link>
          <Link href="/exhibitions" className="btn btn-line">
            Back to shows
          </Link>
        </div>
      </div>

      {favoriteMutation.isError || interestMutation.isError ? (
        <StatusBanner tone="error">
          {favoriteMutation.error instanceof ApiClientError
            ? favoriteMutation.error.message
            : interestMutation.error instanceof ApiClientError
              ? interestMutation.error.message
              : "Sign in to record exhibition engagement."}
        </StatusBanner>
      ) : null}
      {interestMutation.isSuccess ? (
        <StatusBanner tone="success">Purchase interest recorded. This does not reserve or purchase the artwork.</StatusBanner>
      ) : null}

      <section className="space-y-5">
        <div>
          <p className="label text-accent">Selected works</p>
          <h2 className="font-display text-3xl mt-2">Participating artworks</h2>
        </div>
        {artworksQuery.isLoading || artworkIdsQuery.isLoading ? (
          <p className="text-sm opacity-70">Loading participating artworks…</p>
        ) : artworksQuery.data?.length ? (
          <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
            {artworksQuery.data.map((work) => (
              <GlassCard key={work.id} className="overflow-hidden">
                <img src={work.imageUrl} alt={work.title} className="w-full aspect-[4/3] object-cover" />
                <div className="p-5 space-y-2">
                  <h3 className="font-display text-2xl">{work.title}</h3>
                  <p className="text-sm opacity-70">{work.artistName} · {work.medium}</p>
                  <button
                    type="button"
                    className="btn btn-line mt-3"
                    disabled={interestMutation.isPending}
                    onClick={() => interestMutation.mutate(work.id)}
                  >
                    Express purchase interest
                  </button>
                </div>
              </GlassCard>
            ))}
          </div>
        ) : (
          <p className="text-sm opacity-70">No artworks have been selected for this exhibition yet.</p>
        )}
      </section>

      {data.openCall ? (
        <GlassCard className="p-6 md:p-8 space-y-4 max-w-2xl">
          <p className="label text-accent">Open Call · ART-59</p>
          <h2 className="font-display text-3xl">Submit an artwork</h2>
          <p className="text-sm opacity-75">
            Invited artists with an active role can submit an eligible artwork UUID for curator review.
          </p>
          {submitMsg ? <StatusBanner tone="success">{submitMsg}</StatusBanner> : null}
          {submitErr ? <StatusBanner tone="error">{submitErr}</StatusBanner> : null}
          <input
            type="text"
            value={artworkId}
            onChange={(e) => setArtworkId(e.target.value)}
            placeholder="Artwork UUID"
            className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
          />
          <textarea
            rows={2}
            value={curatorNote}
            onChange={(e) => setCuratorNote(e.target.value)}
            placeholder="Optional note to curator"
            className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
          />
          <button
            type="button"
            disabled={submitMutation.isPending || !artworkId.trim()}
            onClick={() => submitMutation.mutate()}
            className="btn btn-ink"
          >
            {submitMutation.isPending ? "Submitting..." : "Submit artwork"}
          </button>
        </GlassCard>
      ) : null}
    </main>
  );
}
