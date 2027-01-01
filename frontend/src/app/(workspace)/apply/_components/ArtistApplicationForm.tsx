"use client";

import { useEffect, useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { useForm, useWatch } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { ArtistApplicationRequest, ArtistApplicationResponse } from "@/types/api";
import {
  applicationSchema,
  clearArtistDraft,
  DEFAULT_APPLICATION_VALUES,
  MEDIUM_OPTIONS,
  readArtistDraft,
  saveArtistDraft,
  type ApplicationFormValues,
} from "./schema";

interface ArtistApplicationFormProps {
  invitationToken?: string;
  mode?: "apply" | "resubmit";
  initialApplication?: ArtistApplicationResponse;
  onSuccess: (created: ArtistApplicationResponse) => void;
  onNotice: (message: string | null) => void;
  onCancel?: () => void;
}

const VALID_FIELD_NAMES = new Set<keyof ApplicationFormValues>([
  "displayName",
  "location",
  "primaryMedium",
  "websiteUrl",
  "statement",
  "portfolioUrls",
  "declarationsConfirmed",
]);

export function ArtistApplicationForm({
  invitationToken,
  mode = "apply",
  initialApplication,
  onSuccess,
  onNotice,
  onCancel,
}: ArtistApplicationFormProps) {
  const [portfolioInput, setPortfolioInput] = useState("");
  const [portfolioInputError, setPortfolioInputError] = useState<string | null>(null);
  const [originalityChecked, setOriginalityChecked] = useState(false);
  const [settlementChecked, setSettlementChecked] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const {
    register,
    control,
    handleSubmit,
    getValues,
    setValue,
    setError,
    reset,
    formState: { errors },
  } = useForm<ApplicationFormValues>({
    resolver: zodResolver(applicationSchema),
    defaultValues: DEFAULT_APPLICATION_VALUES,
  });

  const statementValue = useWatch({ control, name: "statement" }) ?? "";
  const portfolioUrls = useWatch({ control, name: "portfolioUrls" }) ?? [];

  useEffect(() => {
    if (mode === "resubmit" && initialApplication) {
      reset({
        ...DEFAULT_APPLICATION_VALUES,
        displayName: initialApplication.displayName,
        location: initialApplication.location ?? DEFAULT_APPLICATION_VALUES.location,
        primaryMedium: initialApplication.primaryMedium,
        websiteUrl: initialApplication.websiteUrl ?? "",
        statement: initialApplication.statement,
        portfolioUrls: initialApplication.portfolioUrls,
        declarationsConfirmed: false,
      });
      return;
    }
    const draft = readArtistDraft();
    if (!draft) return;
    reset({
      ...DEFAULT_APPLICATION_VALUES,
      displayName: draft.displayName ?? "",
      location: draft.location ?? DEFAULT_APPLICATION_VALUES.location,
      primaryMedium: draft.primaryMedium ?? DEFAULT_APPLICATION_VALUES.primaryMedium,
      websiteUrl: draft.websiteUrl ?? "",
      statement: draft.statement ?? "",
      portfolioUrls: Array.isArray(draft.portfolioUrls) ? draft.portfolioUrls : [],
      declarationsConfirmed: false,
    });
  }, [initialApplication, mode, reset]);

  const submitMutation = useMutation({
    mutationFn: (payload: ArtistApplicationRequest) =>
      apiFetch<ArtistApplicationResponse>(
        mode === "resubmit"
          ? "/api/v1/onboarding/artist/application/resubmit"
          : "/api/v1/onboarding/artist/apply",
        {
          method: "POST",
          body: JSON.stringify(payload),
        },
      ),
    onSuccess: (created) => {
      clearArtistDraft();
      setSubmitError(null);
      onNotice(
        mode === "resubmit"
          ? "Application resubmitted and returned to pending review. Previous history and private drafts were preserved."
          : "Application submitted. We will notify you once review is complete.",
      );
      onSuccess(created);
    },
    onError: (err) => {
      if (err instanceof ApiClientError) {
        if (err.fieldErrors) {
          for (const [field, msg] of Object.entries(err.fieldErrors)) {
            if (VALID_FIELD_NAMES.has(field as keyof ApplicationFormValues)) {
              setError(field as keyof ApplicationFormValues, { message: msg });
            }
          }
        }
        setSubmitError(err.message);
        return;
      }
      setSubmitError("Unable to submit application right now.");
    },
  });

  function addPortfolioLink() {
    const trimmed = portfolioInput.trim();
    if (!trimmed) {
      setPortfolioInputError("Enter a portfolio link before adding.");
      return;
    }
    if (!/^https?:\/\/.+/i.test(trimmed) && !trimmed.startsWith("/")) {
      setPortfolioInputError("Portfolio link must start with http://, https://, or /.");
      return;
    }
    if (portfolioUrls.includes(trimmed)) {
      setPortfolioInputError("That link is already listed.");
      return;
    }
    if (portfolioUrls.length >= 10) {
      setPortfolioInputError("You can attach at most 10 portfolio links.");
      return;
    }
    setValue("portfolioUrls", [...portfolioUrls, trimmed], { shouldValidate: true });
    setPortfolioInput("");
    setPortfolioInputError(null);
  }

  function removePortfolioLink(urlToRemove: string) {
    setValue(
      "portfolioUrls",
      portfolioUrls.filter((item) => item !== urlToRemove),
      { shouldValidate: true },
    );
  }

  function handleSaveDraft() {
    saveArtistDraft(getValues());
    onNotice("Draft saved in this browser. Submit when ready for review.");
  }

  function onSubmit(values: ApplicationFormValues) {
    setSubmitError(null);
    onNotice(null);
    setPortfolioInputError(null);
    submitMutation.mutate({
      displayName: values.displayName,
      location: values.location || undefined,
      primaryMedium: values.primaryMedium,
      websiteUrl: values.websiteUrl || undefined,
      statement: values.statement,
      portfolioUrls: values.portfolioUrls,
      declarationsConfirmed: values.declarationsConfirmed,
      invitationToken: invitationToken || undefined,
    });
  }

  return (
    <form className="space-y-12" onSubmit={handleSubmit(onSubmit)} noValidate>
      {submitError && (
        <div role="alert" className="rounded-2xl border border-red-400/50 bg-red-500/10 p-4 text-sm">
          {submitError}
        </div>
      )}

      <fieldset className="space-y-6">
        <legend className="font-display text-3xl mb-2">1 · About you</legend>
        <div className="grid sm:grid-cols-2 gap-6">
          <label className="block">
            <span className="label opacity-60 block mb-2">Artist name</span>
            <input
              className="field"
              placeholder="Selamawit Tadesse"
              {...register("displayName")}
            />
            {errors.displayName && (
              <p className="text-xs text-red-400 mt-1">{errors.displayName.message}</p>
            )}
          </label>
          <label className="block">
            <span className="label opacity-60 block mb-2">City</span>
            <input className="field" placeholder="Addis Ababa, Ethiopia" {...register("location")} />
            {errors.location && (
              <p className="text-xs text-red-400 mt-1">{errors.location.message}</p>
            )}
          </label>
        </div>

        <label className="block">
          <span className="label opacity-60 block mb-2">Primary discipline</span>
          <select className="field" {...register("primaryMedium")}>
            {MEDIUM_OPTIONS.map((medium) => (
              <option key={medium} value={medium} className="bg-panel text-ink">
                {medium}
              </option>
            ))}
          </select>
          {errors.primaryMedium && (
            <p className="text-xs text-red-400 mt-1">{errors.primaryMedium.message}</p>
          )}
        </label>

        <label className="block">
          <span className="label opacity-60 block mb-2">Website or social URL (optional)</span>
          <input
            className="field"
            placeholder="https://instagram.com/yourstudio"
            {...register("websiteUrl")}
          />
          {errors.websiteUrl && (
            <p className="text-xs text-red-400 mt-1">{errors.websiteUrl.message}</p>
          )}
        </label>
      </fieldset>

      <fieldset className="space-y-4">
        <legend className="font-display text-3xl mb-2">
          2 · Portfolio <span className="text-base font-sans opacity-60">· 1 to 10 work links</span>
        </legend>
        <div className="flex flex-col sm:flex-row gap-3">
          <input
            type="url"
            className="field flex-1"
            placeholder="https://portfolio.example.com/painting-series"
            value={portfolioInput}
            onChange={(e) => setPortfolioInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                addPortfolioLink();
              }
            }}
          />
          <button type="button" className="btn btn-line shrink-0" onClick={addPortfolioLink}>
            Add link
          </button>
        </div>
        {(portfolioInputError || errors.portfolioUrls) && (
          <p className="text-xs text-red-400">
            {portfolioInputError || errors.portfolioUrls?.message}
          </p>
        )}

        {portfolioUrls.length > 0 && (
          <ul className="space-y-2">
            {portfolioUrls.map((url) => (
              <li
                key={url}
                className="flex items-center justify-between gap-3 rounded-xl border rule px-4 py-2.5 text-sm"
              >
                <span className="truncate opacity-85">{url}</span>
                <button
                  type="button"
                  onClick={() => removePortfolioLink(url)}
                  className="text-xs opacity-60 hover:opacity-100 shrink-0"
                  aria-label={`Remove ${url}`}
                >
                  Remove
                </button>
              </li>
            ))}
          </ul>
        )}
      </fieldset>

      <fieldset className="space-y-4">
        <legend className="font-display text-3xl mb-2">3 · Statement</legend>
        <textarea
          className="field"
          rows={4}
          placeholder="Describe your practice, materials, themes, and exhibition history (minimum 30 characters)..."
          {...register("statement")}
        />
        <div className="flex items-center justify-between text-xs">
          {errors.statement ? (
            <p className="text-red-400">{errors.statement.message}</p>
          ) : (
            <span className="opacity-60">Minimum 30 characters required</span>
          )}
          <p className="opacity-60 num">{statementValue.length} / 2,000</p>
        </div>
      </fieldset>

      <fieldset className="space-y-4">
        <legend className="font-display text-3xl mb-2">4 · Declarations</legend>
        <label className="flex gap-3 cursor-pointer text-sm">
          <input
            type="checkbox"
            checked={originalityChecked}
            onChange={(e) => {
              const next = e.target.checked;
              setOriginalityChecked(next);
              setValue("declarationsConfirmed", next && settlementChecked, {
                shouldValidate: true,
              });
            }}
            className="mt-1 w-4 h-4 accent-[rgb(var(--accent))]"
          />
          <span>
            The works I submit are my original creations, or I hold the legal rights to exhibit
            and sell them.
          </span>
        </label>
        <label className="flex gap-3 cursor-pointer text-sm">
          <input
            type="checkbox"
            checked={settlementChecked}
            onChange={(e) => {
              const next = e.target.checked;
              setSettlementChecked(next);
              setValue("declarationsConfirmed", originalityChecked && next, {
                shouldValidate: true,
              });
            }}
            className="mt-1 w-4 h-4 accent-[rgb(var(--accent))]"
          />
          <span>
            I understand that payment and delivery are arranged directly with buyers and recorded
            on ArtCenter.
          </span>
        </label>
        {errors.declarationsConfirmed && (
          <p className="text-xs text-red-400">{errors.declarationsConfirmed.message}</p>
        )}
      </fieldset>

      <div className="flex flex-wrap gap-3 items-center">
        <button type="submit" className="btn btn-ink" disabled={submitMutation.isPending}>
          {submitMutation.isPending
            ? mode === "resubmit"
              ? "Resubmitting..."
              : "Submitting..."
            : mode === "resubmit"
              ? "Resubmit application"
              : "Submit application"}
        </button>
        {mode === "resubmit" && onCancel ? (
          <button type="button" className="btn btn-line" onClick={onCancel}>
            Cancel
          </button>
        ) : (
          <button type="button" className="btn btn-line" onClick={handleSaveDraft}>
            Save local draft
          </button>
        )}
        <span className="text-sm opacity-60">Average review time: 5 days</span>
      </div>
    </form>
  );
}
