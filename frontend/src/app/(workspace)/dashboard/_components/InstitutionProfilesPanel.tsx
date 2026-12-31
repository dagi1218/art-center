"use client";

import { useCallback, useEffect, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm, useWatch } from "react-hook-form";
import { z } from "zod";
import {
  AlertCircle,
  Building2,
  CheckCircle2,
  ExternalLink,
  FileEdit,
  Lock,
  Plus,
  RefreshCw,
  ShieldCheck,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { InstitutionVerificationSubmit } from "./InstitutionVerificationSubmit";
import { InstitutionRepresentativesManager } from "./InstitutionRepresentativesManager";
import type {
  InstitutionProfile,
  InstitutionRequest,
  InstitutionType,
  VerificationStatus,
} from "@/types/api";

const INSTITUTION_TYPES: { value: InstitutionType; label: string }[] = [
  { value: "GALLERY", label: "Gallery" },
  { value: "MUSEUM", label: "Museum" },
  { value: "ART_SPACE", label: "Art Space" },
  { value: "FOUNDATION", label: "Foundation" },
  { value: "CULTURAL_CENTER", label: "Cultural Center" },
];

const institutionSchema = z.object({
  name: z
    .string()
    .trim()
    .min(2, "Institution name must be between 2 and 150 characters.")
    .max(150, "Institution name must not exceed 150 characters."),
  institutionType: z.enum([
    "GALLERY",
    "MUSEUM",
    "ART_SPACE",
    "FOUNDATION",
    "CULTURAL_CENTER",
  ]),
  location: z
    .string()
    .trim()
    .min(2, "Location must be between 2 and 150 characters.")
    .max(150, "Location must not exceed 150 characters."),
  websiteUrl: z
    .string()
    .trim()
    .max(500, "Website URL must not exceed 500 characters.")
    .optional(),
  description: z
    .string()
    .trim()
    .min(20, "Description must be between 20 and 2000 characters.")
    .max(2000, "Description must not exceed 2000 characters."),
});

type InstitutionFormValues = z.infer<typeof institutionSchema>;

const EMPTY_VALUES: InstitutionFormValues = {
  name: "",
  institutionType: "GALLERY",
  location: "Addis Ababa, Ethiopia",
  websiteUrl: "",
  description: "",
};

function verificationPillClass(status: VerificationStatus): string {
  if (status === "VERIFIED") {
    return "pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40";
  }
  if (status === "REVOKED") {
    return "pill bg-red-500/15 text-red-300 border-red-400/40";
  }
  return "pill bg-accent/15 text-accent border-accent/40";
}

function formatTypeLabel(type: InstitutionType): string {
  return INSTITUTION_TYPES.find((item) => item.value === type)?.label ?? type;
}

export function InstitutionProfilesPanel() {
  const [institutions, setInstitutions] = useState<InstitutionProfile[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [refreshCount, setRefreshCount] = useState(0);
  const [authRequired, setAuthRequired] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [editingInstitutionId, setEditingInstitutionId] = useState<string | null>(null);
  const [submitNotice, setSubmitNotice] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const form = useForm<InstitutionFormValues>({
    resolver: zodResolver(institutionSchema),
    defaultValues: EMPTY_VALUES,
  });

  const descriptionValue = useWatch({ control: form.control, name: "description" }) ?? "";

  const refreshInstitutions = useCallback(() => {
    setIsLoading(true);
    setLoadError(null);
    setAuthRequired(false);
    setRefreshCount((prev) => prev + 1);
  }, []);

  useEffect(() => {
    let active = true;
    apiFetch<InstitutionProfile[]>("/api/v1/institutions/mine")
      .then((data) => {
        if (!active) {
          return;
        }
        setInstitutions(data);
        setAuthRequired(false);
        setLoadError(null);
      })
      .catch((err: unknown) => {
        if (!active) {
          return;
        }
        setInstitutions([]);
        if (err instanceof ApiClientError && err.status === 401) {
          setAuthRequired(true);
          setLoadError("Sign in with a verified ArtCenter account to register and manage institutional profiles.");
        } else {
          setLoadError(
            err instanceof ApiClientError
              ? err.message
              : "Could not load your institutional profiles."
          );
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
  }, [refreshCount]);

  const startEditing = (profile: InstitutionProfile) => {
    setEditingInstitutionId(profile.id);
    setSubmitNotice(null);
    setSubmitError(null);
    form.reset({
      name: profile.name,
      institutionType: profile.institutionType,
      location: profile.location,
      websiteUrl: profile.websiteUrl ?? "",
      description: profile.description,
    });
  };

  const cancelEditing = () => {
    setEditingInstitutionId(null);
    form.reset(EMPTY_VALUES);
  };

  const onSubmit = async (values: InstitutionFormValues) => {
    setSubmitNotice(null);
    setSubmitError(null);

    const payload: InstitutionRequest = {
      name: values.name.trim(),
      institutionType: values.institutionType,
      location: values.location.trim(),
      description: values.description.trim(),
      websiteUrl: values.websiteUrl?.trim() || undefined,
    };

    setIsSubmitting(true);
    try {
      if (editingInstitutionId) {
        const updated = await apiFetch<InstitutionProfile>(
          `/api/v1/institutions/${editingInstitutionId}`,
          {
            method: "PATCH",
            body: JSON.stringify(payload),
          }
        );
        setInstitutions((prev) =>
          prev.map((item) => (item.id === updated.id ? updated : item))
        );
        setEditingInstitutionId(null);
        form.reset(EMPTY_VALUES);
        setSubmitNotice(`Updated permitted profile fields for "${updated.name}".`);
      } else {
        const created = await apiFetch<InstitutionProfile>("/api/v1/institutions", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        setInstitutions((prev) => [created, ...prev]);
        form.reset(EMPTY_VALUES);
        setSubmitNotice(
          `Registered "${created.name}" as UNVERIFIED. Verified-only privileges remain locked until verification completes.`
        );
      }
    } catch (err) {
      setSubmitError(
        err instanceof ApiClientError
          ? err.message
          : "Could not save institutional profile."
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  if (isLoading) {
    return (
      <section className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-5 animate-pulse">
        <div className="h-4 w-48 rounded bg-white/10" />
        <div className="h-8 w-80 rounded bg-white/10" />
        <div className="grid gap-6 lg:grid-cols-12">
          <div className="lg:col-span-5 h-72 rounded-2xl border rule bg-white/5" />
          <div className="lg:col-span-7 h-72 rounded-2xl border rule bg-white/5" />
        </div>
      </section>
    );
  }

  return (
    <section className="space-y-6">
      <div className="rounded-3xl border rule bg-card p-6 md:p-8 flex flex-wrap items-start justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <span className="pill bg-accent text-white border-accent">FR-GOV-003</span>
            <span className="pill inline-flex items-center gap-1.5">
              <Lock className="w-3.5 h-3.5" />
              Unverified profiles start restricted
            </span>
          </div>
          <h2 className="font-display text-3xl md:text-4xl mt-3">
            Institutional Profiles
          </h2>
          <p className="mt-2 text-sm opacity-75 max-w-3xl leading-relaxed">
            Register an art gallery, museum, cultural center, or foundation and keep its public
            profile current. Newly created institutions remain <code>UNVERIFIED</code> and cannot
            use verified-only exhibition or auction privileges until platform verification completes.
          </p>
        </div>
        <button type="button" onClick={refreshInstitutions} className="btn btn-line">
          <RefreshCw className="w-4 h-4 mr-2" />
          Refresh
        </button>
      </div>

      {authRequired || loadError ? (
        <div className="rounded-3xl border rule bg-card p-6 md:p-8 space-y-4">
          <div className="flex items-start gap-3">
            <AlertCircle className="w-5 h-5 text-accent shrink-0 mt-0.5" />
            <div>
              <p className="label text-accent">
                {authRequired ? "Authentication required" : "Unable to load institutions"}
              </p>
              <p className="mt-1 text-sm opacity-80">{loadError}</p>
            </div>
          </div>
          <button type="button" onClick={refreshInstitutions} className="btn btn-line">
            <RefreshCw className="w-4 h-4 mr-2" />
            Retry
          </button>
        </div>
      ) : (
        <div className="grid gap-6 lg:grid-cols-12">
          <form
            onSubmit={form.handleSubmit(onSubmit)}
            className="lg:col-span-5 rounded-3xl border rule bg-card p-6 md:p-8 space-y-5 self-start"
            noValidate
          >
            <div className="flex items-center justify-between gap-3">
              <div>
                <p className="label text-accent">
                  {editingInstitutionId ? "Edit Permitted Fields" : "Register Organization"}
                </p>
                <h3 className="font-display text-2xl mt-1">
                  {editingInstitutionId ? "Update Institution" : "New Institutional Profile"}
                </h3>
              </div>
              {editingInstitutionId ? (
                <button type="button" onClick={cancelEditing} className="btn btn-line">
                  Cancel
                </button>
              ) : (
                <Building2 className="w-5 h-5 opacity-60" />
              )}
            </div>

            {submitNotice && (
              <div
                role="status"
                className="rounded-2xl border border-emerald-400/40 bg-emerald-500/10 p-3.5 text-sm flex items-start gap-2.5"
              >
                <CheckCircle2 className="w-4 h-4 text-emerald-300 shrink-0 mt-0.5" />
                <span>{submitNotice}</span>
              </div>
            )}

            {submitError && (
              <div
                role="alert"
                className="rounded-2xl border border-red-400/40 bg-red-500/10 p-3.5 text-sm flex items-start gap-2.5"
              >
                <AlertCircle className="w-4 h-4 text-red-300 shrink-0 mt-0.5" />
                <span>{submitError}</span>
              </div>
            )}

            <div className="space-y-2">
              <label htmlFor="inst-name" className="label block">
                Organization name
              </label>
              <input
                id="inst-name"
                {...form.register("name")}
                placeholder="Entoto Contemporary Space"
                className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
              />
              {form.formState.errors.name && (
                <p className="text-xs text-red-300">{form.formState.errors.name.message}</p>
              )}
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <label htmlFor="inst-type" className="label block">
                  Institution type
                </label>
                <select
                  id="inst-type"
                  {...form.register("institutionType")}
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                >
                  {INSTITUTION_TYPES.map((option) => (
                    <option key={option.value} value={option.value} className="bg-[#111111]">
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-2">
                <label htmlFor="inst-location" className="label block">
                  Location
                </label>
                <input
                  id="inst-location"
                  {...form.register("location")}
                  placeholder="Addis Ababa, Ethiopia"
                  className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
                />
                {form.formState.errors.location && (
                  <p className="text-xs text-red-300">{form.formState.errors.location.message}</p>
                )}
              </div>
            </div>

            <div className="space-y-2">
              <label htmlFor="inst-website" className="label block">
                Official website (optional)
              </label>
              <input
                id="inst-website"
                {...form.register("websiteUrl")}
                placeholder="https://entotoart.example.com"
                className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
              />
              {form.formState.errors.websiteUrl && (
                <p className="text-xs text-red-300">{form.formState.errors.websiteUrl.message}</p>
              )}
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <label htmlFor="inst-description" className="label block">
                  Curatorial & institutional profile description
                </label>
                <span className="text-xs opacity-60">{descriptionValue.length}/2000</span>
              </div>
              <textarea
                id="inst-description"
                rows={4}
                {...form.register("description")}
                placeholder="Describe the institution's mission, exhibition focus, and physical or archival space."
                className="w-full rounded-2xl border rule bg-transparent px-4 py-3 text-sm focus:outline-none focus:border-accent"
              />
              {form.formState.errors.description && (
                <p className="text-xs text-red-300">{form.formState.errors.description.message}</p>
              )}
            </div>

            <button type="submit" disabled={isSubmitting} className="btn btn-ink w-full justify-center">
              <Plus className="w-4 h-4 mr-2" />
              {isSubmitting
                ? "Saving profile..."
                : editingInstitutionId
                  ? "Save profile updates"
                  : "Create institutional profile"}
            </button>
          </form>

          <div className="lg:col-span-7 rounded-3xl border rule bg-card p-6 md:p-8 space-y-4">
            <div className="flex items-center justify-between gap-3">
              <div>
                <p className="label text-accent">
                  Managed Institutions ({institutions.length})
                </p>
                <h3 className="font-display text-2xl mt-1">Your Institutional Directory</h3>
              </div>
              <span className="text-xs opacity-65">Verified-only privileges stay locked until approved</span>
            </div>

            {institutions.length === 0 ? (
              <div className="rounded-2xl border border-dashed rule p-6 text-sm opacity-75">
                No institutional profiles registered under your account yet. Use the form on the
                left to register a gallery, museum, or cultural space in <code>UNVERIFIED</code>{" "}
                state.
              </div>
            ) : (
              <div className="space-y-3">
                {institutions.map((profile) => (
                  <article
                    key={profile.id}
                    className="rounded-2xl border rule p-5 space-y-3"
                  >
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <h4 className="font-display text-2xl">{profile.name}</h4>
                          <span className={verificationPillClass(profile.verificationStatus)}>
                            {profile.verificationStatus}
                          </span>
                          <span className="pill">{formatTypeLabel(profile.institutionType)}</span>
                        </div>
                        <p className="text-xs opacity-75">{profile.location}</p>
                      </div>

                      {profile.canManage && profile.verificationStatus !== "REVOKED" && (
                        <button
                          type="button"
                          onClick={() => startEditing(profile)}
                          className="btn btn-line"
                        >
                          <FileEdit className="w-3.5 h-3.5 mr-1.5" />
                          Edit fields
                        </button>
                      )}
                    </div>

                    <p className="text-sm opacity-80 leading-relaxed">{profile.description}</p>

                    <div className="flex flex-wrap items-center justify-between gap-3 pt-1 text-xs opacity-75">
                      <span className="inline-flex items-center gap-1.5">
                        {profile.verifiedPrivilegesEnabled ? (
                          <>
                            <ShieldCheck className="w-3.5 h-3.5 text-emerald-300" />
                            Verified institutional exhibition privileges active
                          </>
                        ) : (
                          <>
                            <Lock className="w-3.5 h-3.5 text-accent" />
                            Verified-only privileges locked until institutional verification
                          </>
                        )}
                      </span>
                      {profile.websiteUrl && (
                        <a
                          href={profile.websiteUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="inline-flex items-center gap-1 underline hover:opacity-100"
                        >
                          Website
                          <ExternalLink className="w-3 h-3" />
                        </a>
                      )}
                    </div>
                    {profile.canManage && profile.verificationStatus === "UNVERIFIED" ? (
                      <InstitutionVerificationSubmit
                        institutionId={profile.id}
                        onSubmitted={refreshInstitutions}
                      />
                    ) : null}
                    {profile.canManageRepresentatives && profile.verificationStatus === "VERIFIED" ? (
                      <InstitutionRepresentativesManager institutionId={profile.id} />
                    ) : null}
                  </article>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </section>
  );
}
