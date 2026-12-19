"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm, useWatch } from "react-hook-form";
import { z } from "zod";
import {
  AlertCircle,
  CheckCircle2,
  EyeOff,
  FileEdit,
  Lock,
  Plus,
  RefreshCw,
  ShieldAlert,
  Trash2,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  ArtistApplicationResponse,
  ArtworkDraftDetail,
  PendingArtistWorkspaceResponse,
  PrivateDraftRequest,
  UpdatePendingApplicationRequest,
} from "@/types/api";

const applicationUpdateSchema = z.object({
  displayName: z
    .string()
    .trim()
    .min(2, "Display name must be between 2 and 120 characters.")
    .max(120, "Display name must not exceed 120 characters."),
  location: z.string().trim().max(120, "Location must not exceed 120 characters.").optional(),
  primaryMedium: z
    .string()
    .trim()
    .min(2, "Primary medium must be between 2 and 80 characters.")
    .max(80, "Primary medium must not exceed 80 characters."),
  websiteUrl: z.string().trim().max(500, "Website URL must not exceed 500 characters.").optional(),
  statement: z
    .string()
    .trim()
    .min(30, "Artist statement must be between 30 and 2000 characters.")
    .max(2000, "Artist statement must not exceed 2000 characters."),
  portfolioUrlsText: z
    .string()
    .trim()
    .min(1, "Provide at least one portfolio URL (one per line)."),
});

type ApplicationUpdateFormValues = z.infer<typeof applicationUpdateSchema>;

const draftFormSchema = z.object({
  title: z.string().trim().min(1, "Artwork title is required.").max(160),
  medium: z.string().trim().min(1, "Medium is required.").max(80),
  dimensions: z.string().trim().min(1, "Dimensions are required.").max(80),
  year: z.number().int().min(1900, "Year must be 1900 or later.").max(2100, "Year must be 2100 or earlier."),
  priceEtb: z.number().min(1, "Price must be at least 1 ETB."),
  category: z.string().trim().max(80).optional(),
  imageUrl: z.string().trim().max(500).optional(),
  description: z.string().trim().max(2500).optional(),
  authenticityConfirmed: z.boolean(),
});

type DraftFormValues = z.infer<typeof draftFormSchema>;

const EMPTY_DRAFT_VALUES: DraftFormValues = {
  title: "",
  medium: "Oil on Linen",
  dimensions: "80 x 100 cm",
  year: 2026,
  priceEtb: 25000,
  category: "Painting",
  imageUrl: "/images/artworks/art-01.jpg",
  description: "",
  authenticityConfirmed: false,
};

function formatEtb(value: number): string {
  return new Intl.NumberFormat("en-US", {
    maximumFractionDigits: 0,
  }).format(value);
}

export function PendingArtistWorkspacePanel() {
  const [workspace, setWorkspace] = useState<PendingArtistWorkspaceResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [refreshCount, setRefreshCount] = useState(0);
  const [accessState, setAccessState] = useState<"ok" | "unauthenticated" | "forbidden" | "error">("ok");
  const [loadError, setLoadError] = useState<string | null>(null);

  const [profileNotice, setProfileNotice] = useState<string | null>(null);
  const [profileError, setProfileError] = useState<string | null>(null);
  const [isSavingProfile, setIsSavingProfile] = useState(false);

  const [editingDraftId, setEditingDraftId] = useState<string | null>(null);
  const [draftNotice, setDraftNotice] = useState<string | null>(null);
  const [draftError, setDraftError] = useState<string | null>(null);
  const [isSavingDraft, setIsSavingDraft] = useState(false);
  const [deletingDraftId, setDeletingDraftId] = useState<string | null>(null);

  const appForm = useForm<ApplicationUpdateFormValues>({
    resolver: zodResolver(applicationUpdateSchema),
    defaultValues: {
      displayName: "",
      location: "",
      primaryMedium: "",
      websiteUrl: "",
      statement: "",
      portfolioUrlsText: "",
    },
  });

  const draftForm = useForm<DraftFormValues>({
    resolver: zodResolver(draftFormSchema),
    defaultValues: EMPTY_DRAFT_VALUES,
  });

  const statementValue = useWatch({ control: appForm.control, name: "statement" }) ?? "";

  const syncApplicationForm = useCallback(
    (app: ArtistApplicationResponse) => {
      appForm.reset({
        displayName: app.displayName,
        location: app.location ?? "",
        primaryMedium: app.primaryMedium,
        websiteUrl: app.websiteUrl ?? "",
        statement: app.statement,
        portfolioUrlsText: app.portfolioUrls.join("\n"),
      });
    },
    [appForm]
  );

  const refreshWorkspace = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setAccessState("ok");
    setRefreshCount((prev) => prev + 1);
  }, []);

  useEffect(() => {
    let active = true;
    apiFetch<PendingArtistWorkspaceResponse>("/api/v1/onboarding/artist/workspace")
      .then((data) => {
        if (!active) {
          return;
        }
        setWorkspace(data);
        setAccessState("ok");
        setLoadError(null);
        syncApplicationForm(data.application);
      })
      .catch((err: unknown) => {
        if (!active) {
          return;
        }
        setWorkspace(null);
        if (err instanceof ApiClientError) {
          if (err.status === 401) {
            setAccessState("unauthenticated");
            setLoadError("Sign in with your ArtCenter account to enter your pending artist workspace.");
          } else if (err.status === 403) {
            setAccessState("forbidden");
            setLoadError(err.message);
          } else {
            setAccessState("error");
            setLoadError(err.message);
          }
        } else {
          setAccessState("error");
          setLoadError("Could not reach the backend service.");
        }
      })
      .finally(() => {
        if (active) {
          setIsLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, [refreshCount, syncApplicationForm]);

  const onSaveApplication = async (values: ApplicationUpdateFormValues) => {
    setProfileNotice(null);
    setProfileError(null);

    const portfolioUrls = values.portfolioUrlsText
      .split(/\r?\n/)
      .map((line) => line.trim())
      .filter(Boolean);

    if (portfolioUrls.length === 0) {
      setProfileError("Provide at least one valid portfolio URL (http:// or https://).");
      return;
    }

    const payload: UpdatePendingApplicationRequest = {
      displayName: values.displayName.trim(),
      location: values.location?.trim() || undefined,
      primaryMedium: values.primaryMedium.trim(),
      websiteUrl: values.websiteUrl?.trim() || undefined,
      statement: values.statement.trim(),
      portfolioUrls,
    };

    setIsSavingProfile(true);
    try {
      const updated = await apiFetch<ArtistApplicationResponse>("/api/v1/onboarding/artist/application", {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
      setWorkspace((prev) => (prev ? { ...prev, application: updated } : prev));
      syncApplicationForm(updated);
      setProfileNotice("Pending application details saved. Your status remains PENDING under review.");
    } catch (err) {
      setProfileError(err instanceof ApiClientError ? err.message : "Could not update pending application.");
    } finally {
      setIsSavingProfile(false);
    }
  };

  const startEditingDraft = (draft: ArtworkDraftDetail) => {
    setEditingDraftId(draft.id);
    setDraftNotice(null);
    setDraftError(null);
    draftForm.reset({
      title: draft.title,
      medium: draft.medium,
      dimensions: draft.dimensions,
      year: draft.year,
      priceEtb: Number(draft.priceEtb),
      category: draft.category ?? "",
      imageUrl: draft.imageUrl,
      description: draft.description ?? "",
      authenticityConfirmed: draft.authenticityConfirmed,
    });
  };

  const cancelEditingDraft = () => {
    setEditingDraftId(null);
    draftForm.reset(EMPTY_DRAFT_VALUES);
  };

  const onSaveDraft = async (values: DraftFormValues) => {
    setDraftNotice(null);
    setDraftError(null);

    const payload: PrivateDraftRequest = {
      title: values.title.trim(),
      medium: values.medium.trim(),
      dimensions: values.dimensions.trim(),
      year: values.year,
      priceEtb: values.priceEtb,
      category: values.category?.trim() || undefined,
      imageUrl: values.imageUrl?.trim() || undefined,
      description: values.description?.trim() || undefined,
      authenticityConfirmed: values.authenticityConfirmed,
    };

    setIsSavingDraft(true);
    try {
      if (editingDraftId) {
        const updated = await apiFetch<ArtworkDraftDetail>(
          `/api/v1/onboarding/artist/workspace/drafts/${editingDraftId}`,
          {
            method: "PATCH",
            body: JSON.stringify(payload),
          }
        );
        setWorkspace((prev) =>
          prev
            ? {
                ...prev,
                privateDrafts: prev.privateDrafts.map((item) =>
                  item.id === updated.id ? updated : item
                ),
              }
            : prev
        );
        setEditingDraftId(null);
        draftForm.reset(EMPTY_DRAFT_VALUES);
        setDraftNotice(`Updated private draft "${updated.title}".`);
      } else {
        const created = await apiFetch<ArtworkDraftDetail>("/api/v1/onboarding/artist/workspace/drafts", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        setWorkspace((prev) =>
          prev
            ? {
                ...prev,
                privateDrafts: [created, ...prev.privateDrafts],
              }
            : prev
        );
        draftForm.reset(EMPTY_DRAFT_VALUES);
        setDraftNotice(`Staged private draft "${created.title}" (DRAFT · PRIVATE).`);
      }
    } catch (err) {
      setDraftError(err instanceof ApiClientError ? err.message : "Could not save private artwork draft.");
    } finally {
      setIsSavingDraft(false);
    }
  };

  const onDeleteDraft = async (draft: ArtworkDraftDetail) => {
    setDraftNotice(null);
    setDraftError(null);
    setDeletingDraftId(draft.id);
    try {
      await apiFetch<void>(`/api/v1/onboarding/artist/workspace/drafts/${draft.id}`, {
        method: "DELETE",
      });
      setWorkspace((prev) =>
        prev
          ? {
              ...prev,
              privateDrafts: prev.privateDrafts.filter((item) => item.id !== draft.id),
            }
          : prev
      );
      if (editingDraftId === draft.id) {
        cancelEditingDraft();
      }
      setDraftNotice(`Deleted private draft "${draft.title}".`);
    } catch (err) {
      setDraftError(err instanceof ApiClientError ? err.message : "Could not delete private draft.");
    } finally {
      setDeletingDraftId(null);
    }
  };

  if (isLoading) {
    return (
      <section className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-5 animate-pulse">
        <div className="h-4 w-44 rounded bg-white/10" />
        <div className="h-9 w-80 rounded bg-white/10" />
        <div className="grid gap-6 lg:grid-cols-2">
          <div className="h-72 rounded-2xl bg-white/5 border rule" />
          <div className="h-72 rounded-2xl bg-white/5 border rule" />
        </div>
      </section>
    );
  }

  if (!workspace) {
    return (
      <section className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-4">
        <div className="flex items-start gap-3">
          <ShieldAlert className="w-5 h-5 text-accent shrink-0 mt-1" />
          <div>
            <p className="label text-accent">
              {accessState === "unauthenticated"
                ? "Authentication required"
                : accessState === "forbidden"
                  ? "Pending workspace restricted"
                  : "Unable to load pending workspace"}
            </p>
            <h2 className="font-display text-3xl mt-1">Pending Artist Workspace</h2>
            <p className="mt-2 text-sm opacity-80 max-w-2xl leading-relaxed">{loadError}</p>
          </div>
        </div>
        <div className="flex flex-wrap gap-3 pt-1">
          <Link href="/apply" className="btn btn-ink">
            Go to artist application
          </Link>
          <button type="button" onClick={refreshWorkspace} className="btn btn-line">
            <RefreshCw className="w-4 h-4 mr-2" />
            Retry
          </button>
        </div>
      </section>
    );
  }

  const { application, privateDrafts } = workspace;

  return (
    <section className="space-y-6">
      <div className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-4">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <span className="pill bg-accent text-white border-accent">{application.status} REVIEW</span>
              <span className="pill inline-flex items-center gap-1.5">
                <Lock className="w-3.5 h-3.5" />
                Publishing locked
              </span>
              <span className="pill inline-flex items-center gap-1.5">
                <EyeOff className="w-3.5 h-3.5" />
                Private staging only
              </span>
            </div>
            <h2 className="font-display text-3xl md:text-4xl mt-3">
              {application.displayName} · Staging Workspace
            </h2>
            <p className="mt-2 text-sm opacity-75 max-w-3xl leading-relaxed">
              While your artist application is under review, you can refine your applicant dossier
              and prepare private artwork drafts. Drafts remain strictly <code>DRAFT</code> and{" "}
              <code>PRIVATE</code> until an administrator grants full artist publishing privileges.
            </p>
          </div>
          <button type="button" onClick={refreshWorkspace} className="btn btn-line">
            <RefreshCw className="w-4 h-4 mr-2" />
            Refresh
          </button>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-12">
        <form
          onSubmit={appForm.handleSubmit(onSaveApplication)}
          className="lg:col-span-5 rounded-3xl border rule bg-card p-6 md:p-8 space-y-5 self-start"
          noValidate
        >
          <div className="flex items-center justify-between gap-3">
            <div>
              <p className="label text-accent">Pending Application Profile</p>
              <h3 className="font-display text-2xl mt-1">Update Dossier</h3>
            </div>
            <FileEdit className="w-5 h-5 opacity-60" />
          </div>

          {profileNotice && (
            <div
              role="status"
              className="rounded-2xl border border-emerald-400/40 bg-emerald-500/10 p-3.5 text-sm flex items-start gap-2.5"
            >
              <CheckCircle2 className="w-4 h-4 text-emerald-300 shrink-0 mt-0.5" />
              <span>{profileNotice}</span>
            </div>
          )}

          {profileError && (
            <div
              role="alert"
              className="rounded-2xl border border-red-400/40 bg-red-500/10 p-3.5 text-sm flex items-start gap-2.5"
            >
              <AlertCircle className="w-4 h-4 text-red-300 shrink-0 mt-0.5" />
              <span>{profileError}</span>
            </div>
          )}

          <div className="space-y-2">
            <label htmlFor="ws-displayName" className="label block">
              Display name
            </label>
            <input
              id="ws-displayName"
              {...appForm.register("displayName")}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
            />
            {appForm.formState.errors.displayName && (
              <p className="text-xs text-red-300">{appForm.formState.errors.displayName.message}</p>
            )}
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-2">
              <label htmlFor="ws-primaryMedium" className="label block">
                Primary medium
              </label>
              <input
                id="ws-primaryMedium"
                {...appForm.register("primaryMedium")}
                className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
              />
              {appForm.formState.errors.primaryMedium && (
                <p className="text-xs text-red-300">
                  {appForm.formState.errors.primaryMedium.message}
                </p>
              )}
            </div>
            <div className="space-y-2">
              <label htmlFor="ws-location" className="label block">
                Location
              </label>
              <input
                id="ws-location"
                {...appForm.register("location")}
                className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
              />
            </div>
          </div>

          <div className="space-y-2">
            <label htmlFor="ws-websiteUrl" className="label block">
              Website or studio archive
            </label>
            <input
              id="ws-websiteUrl"
              {...appForm.register("websiteUrl")}
              placeholder="https://studio.example.com"
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
            />
          </div>

          <div className="space-y-2">
            <label htmlFor="ws-portfolioUrls" className="label block">
              Portfolio URLs (one per line)
            </label>
            <textarea
              id="ws-portfolioUrls"
              rows={3}
              {...appForm.register("portfolioUrlsText")}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
            />
            {appForm.formState.errors.portfolioUrlsText && (
              <p className="text-xs text-red-300">
                {appForm.formState.errors.portfolioUrlsText.message}
              </p>
            )}
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <label htmlFor="ws-statement" className="label block">
                Artist statement
              </label>
              <span className="text-xs opacity-60">{statementValue.length}/2000</span>
            </div>
            <textarea
              id="ws-statement"
              rows={4}
              {...appForm.register("statement")}
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
            />
            {appForm.formState.errors.statement && (
              <p className="text-xs text-red-300">{appForm.formState.errors.statement.message}</p>
            )}
          </div>

          <button type="submit" disabled={isSavingProfile} className="btn btn-ink w-full justify-center">
            {isSavingProfile ? "Saving changes..." : "Save pending dossier"}
          </button>
        </form>

        <div className="lg:col-span-7 space-y-6">
          <form
            onSubmit={draftForm.handleSubmit(onSaveDraft)}
            className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-5"
            noValidate
          >
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="label text-accent">
                  {editingDraftId ? "Editing Private Draft" : "Stage New Private Artwork"}
                </p>
                <h3 className="font-display text-2xl mt-1">
                  {editingDraftId ? "Update Draft Details" : "Private Draft Staging"}
                </h3>
              </div>
              {editingDraftId ? (
                <button type="button" onClick={cancelEditingDraft} className="btn btn-line">
                  Cancel edit
                </button>
              ) : (
                <span className="pill">DRAFT · PRIVATE</span>
              )}
            </div>

            {draftNotice && (
              <div
                role="status"
                className="rounded-2xl border border-emerald-400/40 bg-emerald-500/10 p-3.5 text-sm flex items-start gap-2.5"
              >
                <CheckCircle2 className="w-4 h-4 text-emerald-300 shrink-0 mt-0.5" />
                <span>{draftNotice}</span>
              </div>
            )}

            {draftError && (
              <div
                role="alert"
                className="rounded-2xl border border-red-400/40 bg-red-500/10 p-3.5 text-sm flex items-start gap-2.5"
              >
                <AlertCircle className="w-4 h-4 text-red-300 shrink-0 mt-0.5" />
                <span>{draftError}</span>
              </div>
            )}

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2 sm:col-span-2">
                <label htmlFor="draft-title" className="label block">
                  Artwork title
                </label>
                <input
                  id="draft-title"
                  {...draftForm.register("title")}
                  placeholder="Addis Dusk Study"
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
                {draftForm.formState.errors.title && (
                  <p className="text-xs text-red-300">{draftForm.formState.errors.title.message}</p>
                )}
              </div>

              <div className="space-y-2">
                <label htmlFor="draft-medium" className="label block">
                  Medium
                </label>
                <input
                  id="draft-medium"
                  {...draftForm.register("medium")}
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
                {draftForm.formState.errors.medium && (
                  <p className="text-xs text-red-300">{draftForm.formState.errors.medium.message}</p>
                )}
              </div>

              <div className="space-y-2">
                <label htmlFor="draft-dimensions" className="label block">
                  Dimensions
                </label>
                <input
                  id="draft-dimensions"
                  {...draftForm.register("dimensions")}
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
                {draftForm.formState.errors.dimensions && (
                  <p className="text-xs text-red-300">
                    {draftForm.formState.errors.dimensions.message}
                  </p>
                )}
              </div>

              <div className="space-y-2">
                <label htmlFor="draft-year" className="label block">
                  Year
                </label>
                <input
                  id="draft-year"
                  type="number"
                  {...draftForm.register("year", { valueAsNumber: true })}
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
                {draftForm.formState.errors.year && (
                  <p className="text-xs text-red-300">{draftForm.formState.errors.year.message}</p>
                )}
              </div>

              <div className="space-y-2">
                <label htmlFor="draft-price" className="label block">
                  Estimated price (ETB)
                </label>
                <input
                  id="draft-price"
                  type="number"
                  {...draftForm.register("priceEtb", { valueAsNumber: true })}
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
                {draftForm.formState.errors.priceEtb && (
                  <p className="text-xs text-red-300">
                    {draftForm.formState.errors.priceEtb.message}
                  </p>
                )}
              </div>

              <div className="space-y-2">
                <label htmlFor="draft-category" className="label block">
                  Category (optional)
                </label>
                <input
                  id="draft-category"
                  {...draftForm.register("category")}
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
              </div>

              <div className="space-y-2">
                <label htmlFor="draft-imageUrl" className="label block">
                  Preview image URL (optional)
                </label>
                <input
                  id="draft-imageUrl"
                  {...draftForm.register("imageUrl")}
                  placeholder="/images/artworks/art-01.jpg"
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
              </div>

              <div className="space-y-2 sm:col-span-2">
                <label htmlFor="draft-description" className="label block">
                  Curatorial / studio notes (optional)
                </label>
                <textarea
                  id="draft-description"
                  rows={2}
                  {...draftForm.register("description")}
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
              </div>
            </div>

            <label className="flex items-start gap-3 text-sm cursor-pointer">
              <input
                type="checkbox"
                {...draftForm.register("authenticityConfirmed")}
                className="mt-1 h-4 w-4 accent-[var(--accent)]"
              />
              <span className="opacity-85">
                I confirm this staged work is my original creation and understand it stays private
                until artist approval.
              </span>
            </label>

            <button type="submit" disabled={isSavingDraft} className="btn btn-ink">
              <Plus className="w-4 h-4 mr-2" />
              {isSavingDraft
                ? "Saving draft..."
                : editingDraftId
                  ? "Save draft changes"
                  : "Save as private draft"}
            </button>
          </form>

          <div className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <p className="label text-accent">Staged Inventory ({privateDrafts.length})</p>
                <h3 className="font-display text-2xl mt-1">Your Private Drafts</h3>
              </div>
              <span className="text-xs opacity-65">Hidden from public discovery & sales</span>
            </div>

            {privateDrafts.length === 0 ? (
              <div className="rounded-2xl border border-dashed rule p-6 text-sm opacity-75">
                No private artwork drafts staged yet. Use the form above to prepare artworks ahead
                of approval.
              </div>
            ) : (
              <div className="space-y-3">
                {privateDrafts.map((draft) => (
                  <article
                    key={draft.id}
                    className="rounded-2xl border rule p-4 flex flex-wrap items-center justify-between gap-4"
                  >
                    <div className="space-y-1 min-w-[220px]">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-medium text-base">{draft.title}</span>
                        <span className="pill">{draft.lifecycleState}</span>
                        <span className="pill">{draft.visibility}</span>
                      </div>
                      <p className="text-xs opacity-75">
                        {draft.medium} · {draft.dimensions} · {draft.year} · ETB{" "}
                        {formatEtb(Number(draft.priceEtb))}
                      </p>
                      {draft.description && (
                        <p className="text-xs opacity-65 line-clamp-2 max-w-xl">
                          {draft.description}
                        </p>
                      )}
                    </div>

                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => startEditingDraft(draft)}
                        className="btn btn-line"
                      >
                        <FileEdit className="w-3.5 h-3.5 mr-1.5" />
                        Edit
                      </button>
                      <button
                        type="button"
                        disabled={deletingDraftId === draft.id}
                        onClick={() => void onDeleteDraft(draft)}
                        className="btn btn-line text-red-300 border-red-400/40"
                      >
                        <Trash2 className="w-3.5 h-3.5 mr-1.5" />
                        {deletingDraftId === draft.id ? "Removing..." : "Delete"}
                      </button>
                    </div>
                  </article>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </section>
  );
}
