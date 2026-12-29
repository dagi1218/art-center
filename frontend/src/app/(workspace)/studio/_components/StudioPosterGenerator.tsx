"use client";

import { useEffect, useRef, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { GlassCard } from "@/components/ui";

interface ArtworkSearchItem {
  id: string;
  title: string;
  subtitle?: string | null;
  category?: string | null;
  imageUrl?: string | null;
}

interface SearchPage {
  items: ArtworkSearchItem[];
}

export function StudioPosterGenerator() {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [selectedId, setSelectedId] = useState<string>("");
  const [customTitle, setCustomTitle] = useState("Contemporary Voices");
  const [customArtist, setCustomArtist] = useState("ArtCenter Featured Artist");
  const [customMeta, setCustomMeta] = useState("Addis Ababa · Exhibition Preview");
  const [palette, setPalette] = useState<"NOCTURNE" | "ATELIER">("NOCTURNE");

  const searchQuery = useQuery({
    queryKey: ["studio", "artworks"],
    queryFn: () => apiFetch<SearchPage>("/api/v1/discovery/search?type=ARTWORK&page=0&size=24"),
    retry: false,
  });

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const w = canvas.width;
    const h = canvas.height;
    const isDark = palette === "NOCTURNE";
    const bg = isDark ? "#0d0d10" : "#f7f3ec";
    const fg = isDark ? "#f5f1e8" : "#151412";
    const accent = isDark ? "#d4af37" : "#9c7a1f";
    const subtle = isDark ? "rgba(245,241,232,0.18)" : "rgba(21,20,18,0.18)";

    ctx.fillStyle = bg;
    ctx.fillRect(0, 0, w, h);

    ctx.strokeStyle = subtle;
    ctx.lineWidth = 2;
    ctx.strokeRect(42, 42, w - 84, h - 84);

    ctx.strokeStyle = accent;
    ctx.lineWidth = 1.5;
    ctx.strokeRect(58, 58, w - 116, h - 116);

    ctx.fillStyle = accent;
    ctx.font = "600 18px sans-serif";
    ctx.fillText("ARTCENTER · TEMPLATE STUDIO", 96, 120);

    // Decorative editorial frame
    const grad = ctx.createLinearGradient(96, 180, w - 96, 620);
    grad.addColorStop(0, isDark ? "#1e1b18" : "#ebe2d2");
    grad.addColorStop(1, isDark ? "#2f2618" : "#d8c9a8");
    ctx.fillStyle = grad;
    ctx.fillRect(96, 180, w - 192, 440);

    ctx.strokeStyle = accent;
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.arc(w / 2, 400, 110, 0, Math.PI * 2);
    ctx.stroke();

    ctx.fillStyle = fg;
    ctx.font = "300 62px Georgia, serif";
    const titleLines = wrapText(ctx, customTitle || "Untitled Exhibition", w - 192);
    let y = 720;
    for (const line of titleLines.slice(0, 2)) {
      ctx.fillText(line, 96, y);
      y += 72;
    }

    ctx.fillStyle = accent;
    ctx.font = "500 26px sans-serif";
    ctx.fillText(customArtist || "ArtCenter Artist", 96, y + 18);

    ctx.fillStyle = isDark ? "rgba(245,241,232,0.72)" : "rgba(21,20,18,0.72)";
    ctx.font = "400 20px sans-serif";
    ctx.fillText(customMeta || "", 96, h - 120);

    ctx.fillStyle = isDark ? "rgba(245,241,232,0.45)" : "rgba(21,20,18,0.45)";
    ctx.font = "400 14px sans-serif";
    ctx.fillText("Advisory template — does not certify authenticity or provenance.", 96, h - 84);
  }, [customTitle, customArtist, customMeta, palette]);

  function handleSelectArtwork(id: string) {
    setSelectedId(id);
    const found = searchQuery.data?.items.find((item) => item.id === id);
    if (found) {
      setCustomTitle(found.title);
      setCustomArtist(found.subtitle ?? "Featured Artist");
      setCustomMeta(found.category ?? "Published Artwork · ArtCenter");
    }
  }

  function handleDownload() {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const link = document.createElement("a");
    link.download = `${(customTitle || "artcenter-poster").toLowerCase().replace(/[^a-z0-9]+/g, "-")}.png`;
    link.href = canvas.toDataURL("image/png");
    link.click();
  }

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <div>
        <p className="label text-accent">Template Studio</p>
        <h1 className="font-display text-5xl md:text-7xl tracking-tight mt-2">
          Announcement &amp; poster studio
        </h1>
        <p className="mt-3 max-w-2xl opacity-75 text-lg leading-relaxed">
          Generate downloadable exhibition posters and social announcements directly in your browser.
        </p>
      </div>

      <div className="grid gap-8 lg:grid-cols-2 items-start">
        <GlassCard className="p-6 md:p-8 space-y-5">
          <div className="flex gap-2">
            {(["NOCTURNE", "ATELIER"] as const).map((theme) => (
              <button
                key={theme}
                type="button"
                onClick={() => setPalette(theme)}
                className={`chip ${palette === theme ? "is-on" : ""}`}
              >
                {theme}
              </button>
            ))}
          </div>

          {(searchQuery.data?.items.length ?? 0) > 0 ? (
            <label className="block space-y-2">
              <span className="label">Load from published artwork</span>
              <select
                value={selectedId}
                onChange={(e) => handleSelectArtwork(e.target.value)}
                className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
              >
                <option value="">Choose an artwork...</option>
                {searchQuery.data?.items.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.title}
                  </option>
                ))}
              </select>
            </label>
          ) : null}

          <label className="block space-y-2">
            <span className="label">Headline / Title</span>
            <input
              type="text"
              value={customTitle}
              onChange={(e) => setCustomTitle(e.target.value)}
              className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
            />
          </label>

          <label className="block space-y-2">
            <span className="label">Artist / Organizer</span>
            <input
              type="text"
              value={customArtist}
              onChange={(e) => setCustomArtist(e.target.value)}
              className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
            />
          </label>

          <label className="block space-y-2">
            <span className="label">Event / Subtitle</span>
            <input
              type="text"
              value={customMeta}
              onChange={(e) => setCustomMeta(e.target.value)}
              className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
            />
          </label>

          <button type="button" onClick={handleDownload} className="btn btn-ink w-full justify-center">
            Download PNG Poster
          </button>
        </GlassCard>

        <GlassCard className="p-4 flex justify-center">
          <canvas
            ref={canvasRef}
            width={800}
            height={1000}
            className="w-full max-w-[460px] h-auto rounded-2xl border rule"
          />
        </GlassCard>
      </div>
    </main>
  );
}

function wrapText(ctx: CanvasRenderingContext2D, text: string, maxWidth: number): string[] {
  const words = text.split(/\s+/);
  const lines: string[] = [];
  let current = "";
  for (const word of words) {
    const candidate = current ? `${current} ${word}` : word;
    if (ctx.measureText(candidate).width <= maxWidth) {
      current = candidate;
    } else {
      if (current) lines.push(current);
      current = word;
    }
  }
  if (current) lines.push(current);
  return lines;
}
