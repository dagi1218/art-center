"use client";

import dynamic from "next/dynamic";
import Link from "next/link";
import Image from "next/image";
import { useQuery } from "@tanstack/react-query";
import { GlassCard } from "@/components/ui";
import { apiFetch } from "@/lib/api/client";

interface ExhibitionRoomArtwork {
  id: string;
  title: string;
  artistName: string;
  imageUrl: string;
  medium: string;
  description?: string | null;
}

interface ExhibitionRoomSummary {
  id: string;
  title: string;
  format: string;
}

const GalleryRoom3D = dynamic(() => import("@/components/gallery3d/GalleryRoom3D"), {
  ssr: false,
  loading: () => (
    <div className="fixed inset-0 grid place-items-center bg-[#0d0c10] text-white">
      <p className="font-display text-3xl italic">Hanging the works…</p>
    </div>
  ),
});

export function ExhibitionRoomExperience({ exhibitionId }: { exhibitionId: string }) {
  const exhibition = useQuery({
    queryKey: ["exhibitions", exhibitionId],
    queryFn: () => apiFetch<ExhibitionRoomSummary>(`/api/v1/exhibitions/${encodeURIComponent(exhibitionId)}`),
    retry: false,
  });
  const artworkIds = useQuery({
    queryKey: ["exhibition-artwork-ids", exhibitionId],
    queryFn: () => apiFetch<string[]>(`/api/v1/exhibitions/${encodeURIComponent(exhibitionId)}/artworks`),
    retry: false,
  });
  const artworks = useQuery({
    queryKey: ["exhibition-artworks", exhibitionId, artworkIds.data],
    enabled: Boolean(artworkIds.data?.length),
    queryFn: () => Promise.all((artworkIds.data ?? []).map((id) =>
      apiFetch<ExhibitionRoomArtwork>(`/api/v1/artworks/${encodeURIComponent(id)}`))),
  });

  if (exhibition.isLoading || artworkIds.isLoading || (artworkIds.data?.length && artworks.isLoading)) {
    return <div className="fixed inset-0 grid place-items-center bg-[#0d0c10] text-white"><p>Loading exhibition…</p></div>;
  }
  if (!exhibition.data || exhibition.isError || artworkIds.isError || artworks.isError) {
    return <div className="min-h-screen grid place-items-center p-6"><GlassCard className="p-8 space-y-4"><h1 className="font-display text-3xl">Exhibition room unavailable</h1><Link className="btn btn-ink" href={`/exhibitions/${encodeURIComponent(exhibitionId)}`}>Back to exhibition</Link></GlassCard></div>;
  }

  if (exhibition.data.format.toUpperCase().includes("3D")) {
    return <GalleryRoom3D exhibitionId={exhibitionId} works={artworks.data ?? []} />;
  }

  return (
    <main className="min-h-screen bg-[#f3efe6] text-[#201d19] px-5 py-10 md:px-12 md:py-14">
      <div className="mx-auto max-w-7xl space-y-8">
        <div className="flex flex-wrap items-end justify-between gap-5">
          <div>
            <p className="label text-accent">2D exhibition · {exhibition.data.format}</p>
            <h1 className="font-display text-4xl md:text-6xl mt-2">{exhibition.data.title}</h1>
          </div>
          <Link className="btn btn-line" href={`/exhibitions/${encodeURIComponent(exhibitionId)}`}>Exhibition details</Link>
        </div>
        {artworks.data?.length ? (
          <div className="grid gap-8 sm:grid-cols-2 lg:grid-cols-3">
            {artworks.data.map((work) => (
              <article key={work.id} className="space-y-3">
                <div className="relative w-full aspect-[4/3] bg-black/5">
                  <Image src={work.imageUrl} alt={work.title} fill sizes="(max-width: 768px) 100vw, 33vw" unoptimized className="object-cover" />
                </div>
                <h2 className="font-display text-2xl">{work.title}</h2>
                <p className="text-sm opacity-70">{work.artistName} · {work.medium}</p>
                {work.description ? <p className="text-sm opacity-75">{work.description}</p> : null}
              </article>
            ))}
          </div>
        ) : <p className="opacity-70">No artworks have been selected for this exhibition yet.</p>}
      </div>
    </main>
  );
}
