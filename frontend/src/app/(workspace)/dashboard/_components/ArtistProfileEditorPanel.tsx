"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  ExternalLink,
  Info,
  Lock,
  Plus,
  RefreshCw,
  Trash2,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  ArtistPublicProfile,
  CommissionRateItem,
  ProfileVisibility,
  UpdateArtistProfileRequest,
} from "@/types/api";

interface RateDraft {
  category: string;
  startingPriceEtb: string;
  unit: string;
  turnaroundEstimate: string;
  notes: string;
}

function toRateDrafts(rates: CommissionRateItem[]): RateDraft[] {
  return rates.map((rate) => ({
    category: rate.category,
    startingPriceEtb: String(rate.startingPriceEtb),
    unit: rate.unit ?? "",
    turnaroundEstimate: rate.turnaroundEstimate ?? "",
    notes: rate.notes ?? "",
  }));
}

function splitLines(raw: string): string[] {
  return raw
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0);
}

export function ArtistProfileEditorPanel() {
  const [profile, setProfile] = useState<ArtistPublicProfile | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [refreshCount, setRefreshCount] = useState(0);
  const [authState, setAuthState] = useState<"ok" | "unauthenticated" | "forbidden">("ok");
  const [loadError, setLoadError] = useState<string | null>(null);

  const [displayName, setDisplayName] = useState("");
  const [headline, setHeadline] = useState("");
  const [primaryMedium, setPrimaryMedium] = useState("");
  const [location, setLocation] = useState("");
  const [websiteUrl, setWebsiteUrl] = useState("");
  const [bio, setBio] = useState("");
  const [socialLinksText, setSocialLinksText] = useState("");
  const [portfolioUrlsText, setPortfolioUrlsText] = useState("");
  const [visibility, setVisibility] = useState<ProfileVisibility>("PUBLIC");

  const [openForCommissions, setOpenForCommissions] = useState(false);
  const [startingCommissionEtb, setStartingCommissionEtb] = useState("");
  const [commissionRatesNote, setCommissionRatesNote] = useState("");
  const [rateDrafts, setRateDrafts] = useState<RateDraft[]>([]);

  const [isSaving, setIsSaving] = useState(false);
  const [isClearing, setIsClearing] = useState(false);
  const [saveNotice, setSaveNotice] = useState<string | null>(null);
  const [saveError, setSaveError] = useState<string | null>(null);

  const applyProfile = useCallback((data: ArtistPublicProfile) => {
    setProfile(data);
    setDisplayName(data.displayName ?? "");
    setHeadline(data.headline ?? "");
    setPrimaryMedium(data.primaryMedium ?? "");
    setLocation(data.location ?? "");
    setWebsiteUrl(data.websiteUrl ?? "");
    setBio(data.bio ?? "");
    setSocialLinksText((data.socialLinks ?? []).join("\n"));
    setPortfolioUrlsText((data.portfolioUrls ?? []).join("\n"));
    setVisibility(data.visibility ?? "PUBLIC");
    setOpenForCommissions(Boolean(data.openForCommissions));
    setStartingCommissionEtb(
      data.startingCommissionEtb != null ? String(data.startingCommissionEtb) : ""
    );
    setCommissionRatesNote(data.commissionRatesNote ?? "");
    setRateDrafts(toRateDrafts(data.commissionRates ?? []));
  }, []);

  const refresh = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setAuthState("ok");
    setRefreshCount((prev) => prev + 1);
  }, []);

  useEffect(() => {
    let active = true;
    apiFetch<ArtistPublicProfile>("/api/v1/artists/me/profile")
      .then((data) => {
        if (!active) return;
        applyProfile(data);
        setAuthState("ok");
        setLoadError(null);
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && err.status === 401) {
          setAuthState("unauthenticated");
        } else if (err instanceof ApiClientError && err.status === 403) {
          setAuthState("forbidden");
        } else if (err instanceof ApiClientError) {
          setLoadError(err.message);
        } else {
          setLoadError("Unable to load your artist profile.");
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
    };
  }, [applyProfile, refreshCount]);

  function addRateRow() {
    setRateDrafts((prev) => [
      ...prev,
      { category: "", startingPriceEtb: "", unit: "", turnaroundEstimate: "", notes: "" },
    ]);
  }

  function updateRateRow(index: number, field: keyof RateDraft, value: string) {
    setRateDrafts((prev) =>
      prev.map((row, idx) => (idx === index ? { ...row, [field]: value } : row))
    );
  }

  function removeRateRow(index: number) {
    setRateDrafts((prev) => prev.filter((_, idx) => idx !== index));
  }

  async function handleSave(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaveNotice(null);
    setSaveError(null);

    if (displayName.trim().length < 2) {
      setSaveError("Display name must be at least 2 characters.");
      return;
    }

    const parsedStarting = startingCommissionEtb.trim();
    let startingValue: number | undefined;
    if (parsedStarting.length > 0) {
      const n = Number(parsedStarting);
      if (Number.isNaN(n) || n < 0) {
        setSaveError("Starting commission rate must be a non-negative number.");
        return;
      }
      startingValue = n;
    }

    const commissionRates: CommissionRateItem[] = [];
    for (const draft of rateDrafts) {
      const category = draft.category.trim();
      const priceText = draft.startingPriceEtb.trim();
      if (!category && !priceText && !draft.unit.trim() && !draft.notes.trim()) {
        continue;
      }
      const parsedPrice = Number(priceText);
      if (!category || !priceText || Number.isNaN(parsedPrice) || parsedPrice < 0) {
        setSaveError("Each commission rate row requires a category and non-negative ETB price.");
        return;
      }
      commissionRates.push({
        category,
        startingPriceEtb: parsedPrice,
        unit: draft.unit.trim() || undefined,
        turnaroundEstimate: draft.turnaroundEstimate.trim() || undefined,
        notes: draft.notes.trim() || undefined,
      });
    }

    const payload: UpdateArtistProfileRequest = {
      displayName: displayName.trim(),
      headline: headline.trim(),
      primaryMedium: primaryMedium.trim(),
      location: location.trim(),
      websiteUrl: websiteUrl.trim(),
      bio: bio.trim(),
      socialLinks: splitLines(socialLinksText),
      portfolioUrls: splitLines(portfolioUrlsText),
      visibility,
      openForCommissions,
      startingCommissionEtb: startingValue,
      clearStartingCommission: parsedStarting.length === 0,
      commissionRatesNote: commissionRatesNote.trim(),
      commissionRates,
    };

    setIsSaving(true);
    try {
      const updated = await apiFetch<ArtistPublicProfile>("/api/v1/artists/me/profile", {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
      applyProfile(updated);
      setSaveNotice("Your artist profile and commission guidance have been saved.");
    } catch (err: unknown) {
      setSaveError(
        err instanceof ApiClientError ? err.message : "Failed to save artist profile changes."
      );
    } finally {
      setIsSaving(false);
    }
  }

  async function handleClearRates() {
    setSaveNotice(null);
    setSaveError(null);
    setIsClearing(true);
    try {
      const updated = await apiFetch<ArtistPublicProfile>("/api/v1/artists/me/commission-rates", {
        method: "DELETE",
      });
      applyProfile(updated);
      setSaveNotice("All displayed commission rates have been removed.");
    } catch (err: unknown) {
      setSaveError(
        err instanceof ApiClientError ? err.message : "Failed to clear commission rates."
      );
    } finally {
      setIsClearing(false);
    }
  }

  if (isLoading) {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-4">
        <div className="h-6 w-48 rounded-full bg-current/10 animate-pulse" />
        <div className="h-40 rounded-2xl bg-current/10 animate-pulse" />
      </div>
    );
  }

  if (authState === "unauthenticated") {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-4">
        <div className="inline-flex items-center gap-2 text-accent label">
          <Lock className="w-4 h-4" aria-hidden="true" />
          Authentication required
        </div>
        <h2 className="font-display text-3xl tracking-tight">Sign in to manage your profile</h2>
        <p className="opacity-75 max-w-xl">
          Sign in with an approved artist account to customize your public portfolio profile and
          optional commission rate guidance.
        </p>
        <Link href="/login" className="btn btn-ink">
          Sign in
        </Link>
      </div>
    );
  }

  if (authState === "forbidden") {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-4">
        <div className="inline-flex items-center gap-2 text-accent label">
          <Lock className="w-4 h-4" aria-hidden="true" />
          Approved artist role required
        </div>
        <h2 className="font-display text-3xl tracking-tight">Public profile locked</h2>
        <p className="opacity-75 max-w-2xl leading-relaxed">
          Pending applicants can prepare private staging drafts under the{" "}
          <strong>Pending Artist Workspace</strong> tab, while public artist profile privileges and
          commission rate publishing require approved artist status.
        </p>
        <Link href="/apply" className="btn btn-ink">
          View or submit artist application
        </Link>
      </div>
    );
  }

  if (loadError) {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-4">
        <div className="inline-flex items-center gap-2 text-red-300">
          <AlertCircle className="w-5 h-5" aria-hidden="true" />
          <span>{loadError}</span>
        </div>
        <button type="button" onClick={refresh} className="btn btn-line inline-flex items-center gap-2">
          <RefreshCw className="w-4 h-4" aria-hidden="true" />
          Retry
        </button>
      </div>
    );
  }

  return (
    <form onSubmit={handleSave} className="space-y-8">
      <div className="glass glow-border rounded-3xl border rule p-7 md:p-9 space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="label text-accent">ART-116 · Public Profile</p>
            <h2 className="font-display text-3xl md:text-4xl tracking-tight mt-1">
              Professional artist profile
            </h2>
            <p className="text-sm opacity-75 mt-2 max-w-2xl">
              Updates stay linked to your existing account and never change your authorization role.
              Your email address and phone number are excluded from the public view.
            </p>
          </div>
          {profile && (
            <Link
              href={`/artists/${encodeURIComponent(profile.artistId)}`}
              className="btn btn-line inline-flex items-center gap-2"
            >
              Preview public profile
              <ExternalLink className="w-4 h-4" aria-hidden="true" />
            </Link>
          )}
        </div>

        {saveNotice && (
          <div className="rounded-2xl border border-emerald-400/40 bg-emerald-500/15 text-emerald-200 px-4 py-3 text-sm flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 shrink-0" aria-hidden="true" />
            {saveNotice}
          </div>
        )}
        {saveError && (
          <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-4 py-3 text-sm flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
            {saveError}
          </div>
        )}

        <div className="grid gap-5 md:grid-cols-2">
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Public display name *</span>
            <input
              type="text"
              required
              minLength={2}
              maxLength={120}
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Headline</span>
            <input
              type="text"
              maxLength={160}
              placeholder="e.g. Contemporary oil & mixed-media painter"
              value={headline}
              onChange={(e) => setHeadline(e.target.value)}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Primary medium</span>
            <input
              type="text"
              maxLength={80}
              placeholder="e.g. Oil on Linen"
              value={primaryMedium}
              onChange={(e) => setPrimaryMedium(e.target.value)}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Location</span>
            <input
              type="text"
              maxLength={120}
              placeholder="e.g. Addis Ababa, Ethiopia"
              value={location}
              onChange={(e) => setLocation(e.target.value)}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Website URL</span>
            <input
              type="url"
              maxLength={500}
              placeholder="https://yourstudio.example.com"
              value={websiteUrl}
              onChange={(e) => setWebsiteUrl(e.target.value)}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Profile visibility</span>
            <select
              value={visibility}
              onChange={(e) => setVisibility(e.target.value as ProfileVisibility)}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            >
              <option value="PUBLIC">Public (discoverable on ArtCenter)</option>
              <option value="PRIVATE">Private (visible only to you and admins)</option>
            </select>
          </label>
        </div>

        <label className="block space-y-2 text-sm">
          <span className="label opacity-75">Biography & artistic statement</span>
          <textarea
            rows={4}
            maxLength={2000}
            value={bio}
            onChange={(e) => setBio(e.target.value)}
            placeholder="Share your artistic background, themes, exhibitions, and practice."
            className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
          />
          <span className="text-xs opacity-55">{bio.length} / 2000</span>
        </label>

        <div className="grid gap-5 md:grid-cols-2">
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Social links (one http(s) URL per line)</span>
            <textarea
              rows={3}
              value={socialLinksText}
              onChange={(e) => setSocialLinksText(e.target.value)}
              placeholder={"https://instagram.com/yourhandle\nhttps://behance.net/yourhandle"}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Portfolio reference URLs (one per line)</span>
            <textarea
              rows={3}
              value={portfolioUrlsText}
              onChange={(e) => setPortfolioUrlsText(e.target.value)}
              placeholder={"https://yourstudio.example.com/archive/1"}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
        </div>
      </div>

      <div className="glass rounded-3xl border rule p-7 md:p-9 space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="label text-accent">Optional Pricing Guidance</p>
            <h3 className="font-display text-3xl tracking-tight mt-1">Custom commission rates</h3>
          </div>
          <button
            type="button"
            onClick={handleClearRates}
            disabled={isClearing}
            className="btn btn-line inline-flex items-center gap-2 text-red-300 border-red-400/40"
          >
            <Trash2 className="w-4 h-4" aria-hidden="true" />
            {isClearing ? "Removing…" : "Remove all displayed rates"}
          </button>
        </div>

        <div className="rounded-2xl border border-accent/30 bg-accent/10 p-4 flex gap-3 items-start text-sm">
          <Info className="w-4 h-4 text-accent shrink-0 mt-0.5" aria-hidden="true" />
          <p className="opacity-90 leading-relaxed">
            Displayed rates are informational starting points only — never binding offers. Final
            commission pricing and terms are negotiated through the commission proposal workflow
            (ART-4).
          </p>
        </div>

        <div className="grid gap-5 md:grid-cols-2 items-end">
          <label className="flex items-center gap-3 rounded-2xl border rule px-4 py-3.5 cursor-pointer">
            <input
              type="checkbox"
              checked={openForCommissions}
              onChange={(e) => setOpenForCommissions(e.target.checked)}
              className="w-4 h-4 accent-amber-400"
            />
            <span className="text-sm font-medium">Display “Open for commissions” on profile</span>
          </label>

          <label className="space-y-2 text-sm">
            <span className="label opacity-75">Starting commission (ETB, optional)</span>
            <input
              type="number"
              min="0"
              step="100"
              value={startingCommissionEtb}
              onChange={(e) => setStartingCommissionEtb(e.target.value)}
              placeholder="e.g. 15000"
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
        </div>

        <label className="block space-y-2 text-sm">
          <span className="label opacity-75">General commission notes (optional)</span>
          <textarea
            rows={2}
            maxLength={1000}
            value={commissionRatesNote}
            onChange={(e) => setCommissionRatesNote(e.target.value)}
            placeholder="Share framing, shipping, deposit, or customization guidance."
            className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
          />
        </label>

        <div className="space-y-4">
          <div className="flex items-center justify-between gap-4">
            <span className="label opacity-75">Structured rate cards ({rateDrafts.length})</span>
            <button
              type="button"
              onClick={addRateRow}
              className="btn btn-line inline-flex items-center gap-1.5 text-sm"
            >
              <Plus className="w-4 h-4" aria-hidden="true" />
              Add rate guidance
            </button>
          </div>

          {rateDrafts.map((row, index) => (
            <div
              key={index}
              className="rounded-2xl border rule p-5 space-y-4 bg-current/[0.02]"
            >
              <div className="flex items-center justify-between gap-3">
                <span className="label opacity-65">Rate #{index + 1}</span>
                <button
                  type="button"
                  onClick={() => removeRateRow(index)}
                  className="text-xs opacity-70 hover:text-red-300 inline-flex items-center gap-1"
                >
                  <Trash2 className="w-3.5 h-3.5" aria-hidden="true" />
                  Remove
                </button>
              </div>
              <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-4">
                <label className="space-y-1.5 text-sm">
                  <span className="text-xs opacity-70">Category *</span>
                  <input
                    type="text"
                    maxLength={80}
                    placeholder="Custom Oil Portrait"
                    value={row.category}
                    onChange={(e) => updateRateRow(index, "category", e.target.value)}
                    className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
                  />
                </label>
                <label className="space-y-1.5 text-sm">
                  <span className="text-xs opacity-70">Starting price (ETB) *</span>
                  <input
                    type="number"
                    min="0"
                    step="100"
                    placeholder="18000"
                    value={row.startingPriceEtb}
                    onChange={(e) => updateRateRow(index, "startingPriceEtb", e.target.value)}
                    className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
                  />
                </label>
                <label className="space-y-1.5 text-sm">
                  <span className="text-xs opacity-70">Size / unit</span>
                  <input
                    type="text"
                    maxLength={60}
                    placeholder="per canvas (60x80cm)"
                    value={row.unit}
                    onChange={(e) => updateRateRow(index, "unit", e.target.value)}
                    className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
                  />
                </label>
                <label className="space-y-1.5 text-sm">
                  <span className="text-xs opacity-70">Est. turnaround</span>
                  <input
                    type="text"
                    maxLength={80}
                    placeholder="3–4 weeks"
                    value={row.turnaroundEstimate}
                    onChange={(e) => updateRateRow(index, "turnaroundEstimate", e.target.value)}
                    className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
                  />
                </label>
              </div>
              <label className="block space-y-1.5 text-sm">
                <span className="text-xs opacity-70">Notes</span>
                <input
                  type="text"
                  maxLength={500}
                  placeholder="Optional scope or deposit guidance"
                  value={row.notes}
                  onChange={(e) => updateRateRow(index, "notes", e.target.value)}
                  className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
                />
              </label>
            </div>
          ))}
        </div>

        <div className="flex flex-wrap items-center justify-end gap-3 pt-4 border-t rule">
          <button type="button" onClick={refresh} className="btn btn-line">
            Reset unsaved changes
          </button>
          <button type="submit" disabled={isSaving} className="btn btn-ink">
            {isSaving ? "Saving…" : "Save profile & rates"}
          </button>
        </div>
      </div>
    </form>
  );
}
