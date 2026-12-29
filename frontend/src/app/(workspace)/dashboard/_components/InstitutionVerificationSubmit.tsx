"use client";

import { useState } from "react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { StatusBanner } from "@/components/ui";

export function InstitutionVerificationSubmit({
  institutionId,
  onSubmitted,
}: {
  institutionId: string;
  onSubmitted: () => void;
}) {
  const [open, setOpen] = useState(false);
  const [urlsText, setUrlsText] = useState("");
  const [note, setNote] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState("");
  const [doneMsg, setDoneMsg] = useState("");

  async function handleSubmit() {
    setErrorMsg("");
    setDoneMsg("");
    const supportingUrls = urlsText
      .split(/\r?\n|,/)
      .map((s) => s.trim())
      .filter(Boolean);
    if (supportingUrls.length === 0) {
      setErrorMsg("Enter at least one supporting document URL.");
      return;
    }
    setSubmitting(true);
    try {
      await apiFetch(`/api/v1/institutions/${encodeURIComponent(institutionId)}/verification`, {
        method: "POST",
        body: JSON.stringify({
          supportingUrls,
          note: note.trim() || undefined,
        }),
      });
      setDoneMsg("Verification materials submitted for admin review.");
      setUrlsText("");
      setNote("");
      onSubmitted();
    } catch (err) {
      setErrorMsg(
        err instanceof ApiClientError ? err.message : "Could not submit verification materials.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="pt-2 space-y-2">
      <button type="button" onClick={() => setOpen((v) => !v)} className="btn btn-line !py-1.5 !px-3 text-xs">
        {open ? "Hide verification form" : "Submit verification docs"}
      </button>
      {doneMsg ? <StatusBanner tone="success">{doneMsg}</StatusBanner> : null}
      {errorMsg ? <StatusBanner tone="error">{errorMsg}</StatusBanner> : null}
      {open ? (
        <div className="border rule rounded-xl p-4 space-y-3">
          <textarea
            rows={2}
            value={urlsText}
            onChange={(e) => setUrlsText(e.target.value)}
            placeholder="Supporting document URLs (one per line or comma-separated)"
            className="w-full bg-transparent border rule rounded-xl p-2.5 text-xs"
          />
          <input
            type="text"
            value={note}
            onChange={(e) => setNote(e.target.value)}
            placeholder="Optional note for reviewers"
            className="w-full bg-transparent border rule rounded-xl p-2.5 text-xs"
          />
          <button
            type="button"
            disabled={submitting}
            onClick={handleSubmit}
            className="btn btn-ink !py-1.5 !px-3 text-xs"
          >
            {submitting ? "Submitting..." : "Send for review"}
          </button>
        </div>
      ) : null}
    </div>
  );
}
