"use client";

import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { useForm, useWatch } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { CuratorApplicationRequest, CuratorApplicationResponse } from "@/types/api";
import { GlassCard, StatusBanner } from "@/components/ui";

const curatorSchema = z.object({
  curatorialBio: z
    .string()
    .trim()
    .min(30, "Curatorial biography must be at least 30 characters.")
    .max(2000, "Curatorial biography must not exceed 2000 characters."),
  affiliatedInstitution: z
    .string()
    .trim()
    .max(150, "Affiliated institution must not exceed 150 characters.")
    .optional(),
  invitationToken: z.string().trim().max(128).optional(),
  portfolioUrls: z.array(z.string()).max(10),
});

type CuratorFormValues = z.infer<typeof curatorSchema>;

interface CuratorApplicationFormProps {
  initialInvitationToken?: string;
  onSuccess: (created: CuratorApplicationResponse) => void;
  onNotice: (message: string | null) => void;
}

export function CuratorApplicationForm({
  initialInvitationToken,
  onSuccess,
  onNotice,
}: CuratorApplicationFormProps) {
  const [linkInput, setLinkInput] = useState("");
  const [linkError, setLinkError] = useState("");
  const [submitError, setSubmitError] = useState("");

  const {
    register,
    control,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<CuratorFormValues>({
    resolver: zodResolver(curatorSchema),
    defaultValues: {
      curatorialBio: "",
      affiliatedInstitution: "",
      invitationToken: initialInvitationToken ?? "",
      portfolioUrls: [],
    },
  });

  const bioValue = useWatch({ control, name: "curatorialBio" }) ?? "";
  const portfolioUrls = useWatch({ control, name: "portfolioUrls" }) ?? [];

  const submitMutation = useMutation({
    mutationFn: (payload: CuratorApplicationRequest) =>
      apiFetch<CuratorApplicationResponse>("/api/v1/onboarding/curator/apply", {
        method: "POST",
        body: JSON.stringify(payload),
      }),
    onSuccess: (created) => {
      setSubmitError("");
      onNotice(
        "Curator application submitted and queued for review. No curator privileges are granted until approved.",
      );
      onSuccess(created);
    },
    onError: (err) => {
      setSubmitError(
        err instanceof ApiClientError
          ? err.message
          : "Unable to submit curator application right now.",
      );
    },
  });

  function addLink() {
    const trimmed = linkInput.trim();
    if (!trimmed) {
      setLinkError("Enter a link before adding.");
      return;
    }
    if (!/^https?:\/\/.+/i.test(trimmed) && !trimmed.startsWith("/")) {
      setLinkError("Use an http(s) URL or relative path.");
      return;
    }
    if (portfolioUrls.includes(trimmed)) {
      setLinkError("That link is already added.");
      return;
    }
    if (portfolioUrls.length >= 10) {
      setLinkError("Maximum 10 reference links allowed.");
      return;
    }
    setValue("portfolioUrls", [...portfolioUrls, trimmed]);
    setLinkInput("");
    setLinkError("");
  }

  function onSubmit(values: CuratorFormValues) {
    setSubmitError("");
    submitMutation.mutate({
      curatorialBio: values.curatorialBio,
      affiliatedInstitution: values.affiliatedInstitution || undefined,
      portfolioUrls: values.portfolioUrls.length ? values.portfolioUrls : undefined,
      invitationToken: values.invitationToken || undefined,
    });
  }

  return (
    <GlassCard reveal className="space-y-6">
      <div className="border-b rule pb-4">
        <p className="label text-accent">ART-65 · Curator Onboarding</p>
        <h2 className="font-display text-3xl mt-1">Apply for curator authorization</h2>
        <p className="text-sm opacity-70 mt-1">
          Independent from artist onboarding. Submitting an application or accepting an
          invitation grants no curator privileges until administrator review.
        </p>
      </div>

      <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-5">
        <div className="block text-sm">
          <div className="flex items-center justify-between">
            <label htmlFor="curator-bio" className="opacity-75">
              Curatorial biography &amp; experience
            </label>
            <span className="text-xs opacity-50 num">{bioValue.length} / 2000</span>
          </div>
          <textarea
            id="curator-bio"
            rows={5}
            placeholder="Describe exhibitions you have curated, galleries or cultural institutions you have worked with, and your curatorial focus..."
            className="field"
            {...register("curatorialBio")}
          />
          {errors.curatorialBio && (
            <p role="alert" className="mt-1.5 text-xs text-red-400">
              {errors.curatorialBio.message}
            </p>
          )}
        </div>

        <div className="block text-sm">
          <label htmlFor="curator-institution" className="opacity-75">
            Affiliated institution (optional)
          </label>
          <input
            id="curator-institution"
            type="text"
            placeholder="e.g. Addis Ababa Modern Art Center"
            className="field"
            {...register("affiliatedInstitution")}
          />
          {errors.affiliatedInstitution && (
            <p role="alert" className="mt-1.5 text-xs text-red-400">
              {errors.affiliatedInstitution.message}
            </p>
          )}
        </div>

        <div className="block text-sm">
          <label htmlFor="curator-links" className="opacity-75">
            Past exhibition / CV links (optional)
          </label>
          <div className="flex gap-2 items-end">
            <input
              id="curator-links"
              type="url"
              value={linkInput}
              onChange={(e) => setLinkInput(e.target.value)}
              placeholder="https://gallery.example.com/exhibitions/2026"
              className="field"
            />
            <button
              type="button"
              onClick={addLink}
              className="btn btn-line shrink-0 !py-3.5 !px-4 text-xs"
            >
              Add
            </button>
          </div>
          {linkError && (
            <p role="alert" className="mt-1.5 text-xs text-red-400">
              {linkError}
            </p>
          )}
          {portfolioUrls.length > 0 && (
            <ul className="mt-3 space-y-1.5 text-xs">
              {portfolioUrls.map((url) => (
                <li
                  key={url}
                  className="flex items-center justify-between gap-3 rounded-xl border rule px-3 py-2"
                >
                  <span className="truncate opacity-80">{url}</span>
                  <button
                    type="button"
                    onClick={() =>
                      setValue(
                        "portfolioUrls",
                        portfolioUrls.filter((item) => item !== url),
                      )
                    }
                    className="text-red-400 hover:underline shrink-0"
                  >
                    Remove
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="block text-sm">
          <label htmlFor="curator-invitation" className="opacity-75">
            Admin invitation token (optional)
          </label>
          <input
            id="curator-invitation"
            type="text"
            placeholder="Paste invitation token if invited by an admin"
            className="field"
            {...register("invitationToken")}
          />
        </div>

        {submitError && <StatusBanner tone="error">{submitError}</StatusBanner>}

        <button
          type="submit"
          disabled={submitMutation.isPending}
          className="btn btn-ink w-full justify-center !py-3.5 disabled:opacity-50"
        >
          {submitMutation.isPending ? "Submitting..." : "Submit curator application"}
        </button>
      </form>
    </GlassCard>
  );
}
