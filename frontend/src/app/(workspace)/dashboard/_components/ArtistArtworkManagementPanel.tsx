"use client";

import { useCallback, useEffect, useState } from "react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  ArtistArtwork,
  ArtworkStatusHistoryEntry,
  ArtworkSubmission,
  ArtworkSubmissionType,
  SaleAvailabilityStatus,
  SensitiveArtworkChangeRequest,
  SensitiveArtworkChange,
  SensitiveArtworkChangeType,
  UpdateArtworkMetadataRequest,
} from "@/types/api";

function messageOf(error: unknown): string {
  return error instanceof ApiClientError ? error.message : "The artwork request could not be completed.";
}

export function ArtistArtworkManagementPanel() {
  const [artworks, setArtworks] = useState<ArtistArtwork[]>([]);
  const [submissions, setSubmissions] = useState<ArtworkSubmission[]>([]);
  const [changes, setChanges] = useState<SensitiveArtworkChange[]>([]);
  const [histories, setHistories] = useState<Record<string, ArtworkStatusHistoryEntry[]>>({});
  const [editing, setEditing] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const refresh = useCallback(async () => {
    const [owned, mine, sensitive] = await Promise.all([
      apiFetch<ArtistArtwork[]>("/api/v1/artworks/mine"),
      apiFetch<ArtworkSubmission[]>("/api/v1/artworks/submissions/mine"),
      apiFetch<SensitiveArtworkChange[]>("/api/v1/artworks/sensitive-changes/mine"),
    ]);
    setArtworks(owned);
    setSubmissions(mine);
    setChanges(sensitive);
  }, []);

  useEffect(() => {
    let active = true;
    Promise.all([
      apiFetch<ArtistArtwork[]>("/api/v1/artworks/mine"),
      apiFetch<ArtworkSubmission[]>("/api/v1/artworks/submissions/mine"),
      apiFetch<SensitiveArtworkChange[]>("/api/v1/artworks/sensitive-changes/mine"),
    ])
      .then(([owned, mine, sensitive]) => {
        if (!active) return;
        setArtworks(owned);
        setSubmissions(mine);
        setChanges(sensitive);
      })
      .catch((reason: unknown) => {
        if (!active) return;
        setError(messageOf(reason));
      });
    return () => {
      active = false;
    };
  }, []);

  async function perform(action: () => Promise<unknown>, success: string) {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      await refresh();
      setEditing(null);
      setNotice(success);
    } catch (reason) {
      setError(messageOf(reason));
    } finally {
      setBusy(false);
    }
  }

  function startEditing(artwork: ArtistArtwork) {
    setEditing(editing === artwork.id ? null : artwork.id);
  }

  async function loadHistory(artworkId: string) {
    setError(null);
    try {
      const entries = await apiFetch<ArtworkStatusHistoryEntry[]>(`/api/v1/artworks/${artworkId}/status-history`);
      setHistories((current) => ({ ...current, [artworkId]: entries }));
    } catch (reason) {
      setError(messageOf(reason));
    }
  }

  return (
    <section className="space-y-6" aria-labelledby="portfolio-heading">
      <div>
        <p className="label text-accent">Artist workspace</p>
        <h2 id="portfolio-heading" className="font-display text-3xl">Artwork portfolio</h2>
        <p className="mt-2 opacity-75">Edit ordinary details, publish eligible work, submit it for review, and track status history.</p>
      </div>
      {error && <p role="alert" className="rounded-xl border border-red-500/40 p-4 text-red-700">{error}</p>}
      {notice && <p role="status" className="rounded-xl border border-emerald-500/40 p-4">{notice}</p>}
      {artworks.length === 0 ? <p className="rounded-2xl border rule p-6">No artworks found for this artist account.</p> : null}

      <div className="space-y-5">
        {artworks.map((artwork) => (
          <article key={artwork.id} className="rounded-2xl border rule p-5 space-y-5">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <h3 className="font-display text-2xl">{artwork.title}</h3>
                <p className="opacity-70">{artwork.medium} · {artwork.dimensions} · {artwork.lifecycleState} / {artwork.visibility}</p>
                <p className="mt-1 text-sm opacity-70">Sale: {artwork.saleAvailabilityStatus} · Auction: {artwork.auctionParticipationStatus}</p>
              </div>
              <div className="flex flex-wrap gap-2">
                <button className="btn btn-line" type="button" onClick={() => startEditing(artwork)}>Edit details</button>
                {artwork.lifecycleState === "ARCHIVED" ? (
                  <button className="btn btn-line" type="button" disabled={busy} onClick={() => void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}/restore`, { method: "POST" }), "Artwork restored.")}>Restore</button>
                ) : (
                  <button className="btn btn-line" type="button" disabled={busy} onClick={() => void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}/archive`, { method: "POST" }), "Artwork archived.")}>Archive</button>
                )}
                {artwork.lifecycleState !== "PUBLISHED" && artwork.lifecycleState !== "ARCHIVED" && (
                  <button className="btn btn-ink" type="button" disabled={busy} onClick={() => void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}/publish`, { method: "POST", body: JSON.stringify({ visibility: "PUBLIC" }) }), "Artwork published.")}>Publish</button>
                )}
                <button className="btn btn-line" type="button" onClick={() => void loadHistory(artwork.id)}>Status history</button>
              </div>
            </div>

            {editing === artwork.id && (
              <form className="grid gap-3 md:grid-cols-2" onSubmit={(event) => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                const request: UpdateArtworkMetadataRequest = {
                  title: String(data.get("title") ?? ""),
                  description: String(data.get("description") ?? ""),
                  tags: String(data.get("tags") ?? "").split(",").map((tag) => tag.trim()).filter(Boolean),
                  medium: String(data.get("medium") ?? ""),
                  dimensions: String(data.get("dimensions") ?? ""),
                  creationDate: String(data.get("creationDate") ?? "") || null,
                };
                void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}`, { method: "PATCH", body: JSON.stringify(request) }), "Artwork details updated.");
              }}>
                <label>Title<input className="input" name="title" required defaultValue={artwork.title} /></label>
                <label>Medium<input className="input" name="medium" required defaultValue={artwork.medium} /></label>
                <label>Dimensions<input className="input" name="dimensions" required defaultValue={artwork.dimensions} /></label>
                <label>Creation date<input className="input" name="creationDate" type="date" defaultValue={artwork.creationDate ?? ""} /></label>
                <label>Tags, comma separated<input className="input" name="tags" defaultValue={artwork.tags.join(", ")} /></label>
                <label>Description<textarea className="input min-h-24" name="description" defaultValue={artwork.description ?? ""} /></label>
                <button className="btn btn-ink md:col-span-2" type="submit" disabled={busy}>Save details</button>
              </form>
            )}

            <div className="grid gap-4 lg:grid-cols-3">
              <form className="space-y-2" onSubmit={(event) => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                const request = { status: String(data.get("saleStatus")) as SaleAvailabilityStatus, reason: "Artist updated sale availability from portfolio workspace." };
                void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}/sale-availability`, { method: "PUT", body: JSON.stringify(request) }), "Sale availability updated.");
              }}>
                <h4 className="font-semibold">Sale availability</h4>
                <p className="text-sm opacity-70">Separate from publication and auction participation.</p>
                <select className="input w-full" name="saleStatus" defaultValue={artwork.saleAvailabilityStatus === "Available" ? "AVAILABLE" : artwork.saleAvailabilityStatus === "Reserved" ? "RESERVED" : "SOLD"}>
                  {artwork.saleAvailabilityStatus === "Available" && <option value="RESERVED">Reserved</option>}
                  {artwork.saleAvailabilityStatus === "Reserved" && <><option value="AVAILABLE">Available</option><option value="SOLD">Sold</option></>}
                  {artwork.saleAvailabilityStatus === "Sold" && <option value="SOLD">Sold</option>}
                </select>
                <button className="btn btn-line" type="submit" disabled={busy || artwork.saleAvailabilityStatus === "Sold"}>Update sale status</button>
              </form>
              <form className="space-y-2" onSubmit={(event) => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}/authenticity-declaration`, { method: "PUT", body: JSON.stringify({ declaration: data.get("declaration"), evidenceUrl: data.get("evidenceUrl") }) }), "Declaration saved as artist-provided information.");
              }}>
                <h4 className="font-semibold">Authenticity declaration</h4>
                <textarea className="input w-full" name="declaration" required defaultValue={artwork.authenticityDeclaration ?? ""} placeholder="I declare that…" />
                <input className="input w-full" name="evidenceUrl" defaultValue={artwork.authenticityEvidenceUrl ?? ""} placeholder="Evidence URL (optional)" />
                <button className="btn btn-line" type="submit" disabled={busy}>Save declaration</button>
              </form>

              <form className="space-y-2" onSubmit={(event) => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                const request = { type: String(data.get("type")) as ArtworkSubmissionType, targetReference: String(data.get("targetReference") ?? ""), details: String(data.get("details") ?? "") };
                void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}/submissions`, { method: "POST", body: JSON.stringify(request) }), "Submission sent for review.");
              }}>
                <h4 className="font-semibold">Submit to a call</h4>
                <select className="input w-full" name="type"><option value="AUCTION">Auction</option><option value="CURATED_EXHIBITION">Curated exhibition</option></select>
                <input className="input w-full" name="targetReference" required placeholder="Auction or exhibition call ID" />
                <textarea className="input w-full" name="details" required placeholder="Submission details" />
                <button className="btn btn-line" type="submit" disabled={busy}>Submit artwork</button>
              </form>

              <form className="space-y-2" onSubmit={(event) => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                const request: SensitiveArtworkChangeRequest = { changeType: String(data.get("type")) as SensitiveArtworkChangeType, requestedValue: String(data.get("requestedValue") ?? ""), evidenceReference: String(data.get("evidenceReference") ?? "") };
                void perform(() => apiFetch(`/api/v1/artworks/${artwork.id}/sensitive-changes`, { method: "POST", body: JSON.stringify(request) }), "Sensitive change submitted for review.");
              }}>
                <h4 className="font-semibold">Request sensitive change</h4>
                <select className="input w-full" name="type"><option value="PRIMARY_IMAGE">Primary image</option><option value="OWNERSHIP">Ownership</option><option value="PROVENANCE">Provenance</option><option value="AUTHENTICITY">Authenticity</option></select>
                <textarea className="input w-full" name="requestedValue" required placeholder="Requested value or image URL" />
                <input className="input w-full" name="evidenceReference" required placeholder="Evidence URL or reference" />
                <button className="btn btn-line" type="submit" disabled={busy}>Request review</button>
              </form>
            </div>

            {histories[artwork.id] && <div className="rounded-xl border rule p-4"><h4 className="font-semibold">Status history</h4><ul className="mt-2 space-y-1 text-sm">{histories[artwork.id].map((entry) => <li key={entry.id}>{entry.createdAt}: {entry.dimension} {entry.previousValue ?? "—"} ? {entry.newValue}</li>)}</ul></div>}
          </article>
        ))}
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        <section className="rounded-2xl border rule p-5"><h3 className="font-display text-2xl">Submission status</h3>{submissions.length ? <ul className="mt-3 space-y-2">{submissions.map((item) => <li key={item.id}>{item.type} · {item.targetReference} · {item.status}{item.decisionNote ? ` — ${item.decisionNote}` : ""}</li>)}</ul> : <p className="mt-2 opacity-70">No submissions yet.</p>}</section>
        <section className="rounded-2xl border rule p-5"><h3 className="font-display text-2xl">Sensitive change status</h3>{changes.length ? <ul className="mt-3 space-y-2">{changes.map((item) => <li key={item.id}>{item.changeType} · {item.status}{item.decisionNote ? ` — ${item.decisionNote}` : ""}</li>)}</ul> : <p className="mt-2 opacity-70">No sensitive change requests yet.</p>}</section>
      </div>
    </section>
  );
}
