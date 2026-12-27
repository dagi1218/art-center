"use client";

import Link from "next/link";
import { useState } from "react";
import {
  AlertCircle,
  BookmarkCheck,
  CheckCircle2,
  Flag,
  MessageSquare,
  Sparkles,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  ArtworkReservationResponse,
  CommissionResponse,
  PublicArtworkDetail,
} from "@/types/api";

type ActionTab = "inquire" | "commission" | "reserve" | "report";

const REPORT_CATEGORIES = [
  "MISLEADING_INFORMATION",
  "INTELLECTUAL_PROPERTY_VIOLATION",
  "FRAUD_OR_SCAM",
  "IMPERSONATION",
  "INAPPROPRIATE_CONTENT",
  "SPAM",
  "OTHER",
];

export function ArtworkActionPanels({ artwork }: { artwork: PublicArtworkDetail }) {
  const [tab, setTab] = useState<ActionTab>("inquire");
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [authNeeded, setAuthNeeded] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const [inquiryMessage, setInquiryMessage] = useState("");
  const [commissionBrief, setCommissionBrief] = useState("");
  const [commissionBudget, setCommissionBudget] = useState(
    artwork.priceEtb > 0 ? String(Math.round(artwork.priceEtb)) : "15000"
  );
  const [commissionTargetDate, setCommissionTargetDate] = useState("");
  const [reserveBuyerId, setReserveBuyerId] = useState("");
  const [reserveReason, setReserveReason] = useState("");
  const [reportCategory, setReportCategory] = useState("MISLEADING_INFORMATION");
  const [reportExplanation, setReportExplanation] = useState("");

  function switchTab(next: ActionTab) {
    setTab(next);
    setNotice(null);
    setError(null);
    setAuthNeeded(false);
  }

  function handleError(err: unknown, fallback: string) {
    if (err instanceof ApiClientError && err.status === 401) {
      setAuthNeeded(true);
      setError("Please sign in to perform this action.");
      return;
    }
    setError(err instanceof ApiClientError ? err.message : fallback);
  }

  async function submitInquiry(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setNotice(null);
    setError(null);
    setAuthNeeded(false);
    setIsSubmitting(true);
    try {
      await apiFetch("/api/v1/inquiries", {
        method: "POST",
        body: JSON.stringify({
          artistId: artwork.artistId,
          artworkId: artwork.id,
          message: inquiryMessage.trim(),
        }),
      });
      setInquiryMessage("");
      setNotice("Your inquiry has been sent to the artist. Continue the conversation in Messages.");
    } catch (err: unknown) {
      handleError(err, "Unable to send your inquiry.");
    } finally {
      setIsSubmitting(false);
    }
  }

  async function submitCommission(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setNotice(null);
    setError(null);
    setAuthNeeded(false);
    const budget = Number(commissionBudget);
    if (Number.isNaN(budget) || budget < 100) {
      setError("Commission budget must be at least ETB 100.");
      return;
    }
    setIsSubmitting(true);
    try {
      const created = await apiFetch<CommissionResponse>("/api/v1/commissions", {
        method: "POST",
        body: JSON.stringify({
          artistId: artwork.artistId,
          brief: commissionBrief.trim(),
          budgetEtb: budget,
          targetDate: commissionTargetDate || undefined,
        }),
      });
      setCommissionBrief("");
      setCommissionTargetDate("");
      setNotice(`Commission request submitted (${created.status}). Track it from your dashboard.`);
    } catch (err: unknown) {
      handleError(err, "Unable to submit your commission request.");
    } finally {
      setIsSubmitting(false);
    }
  }

  async function submitReservation(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setNotice(null);
    setError(null);
    setAuthNeeded(false);
    setIsSubmitting(true);
    try {
      const created = await apiFetch<ArtworkReservationResponse>(
        `/api/v1/artworks/${encodeURIComponent(artwork.id)}/reservations`,
        {
          method: "POST",
          body: JSON.stringify({
            buyerId: reserveBuyerId.trim(),
            reason: reserveReason.trim(),
          }),
        }
      );
      setReserveBuyerId("");
      setReserveReason("");
      setNotice(`Artwork reserved (${created.status}) for buyer ${created.buyerId}.`);
    } catch (err: unknown) {
      handleError(err, "Unable to reserve this artwork.");
    } finally {
      setIsSubmitting(false);
    }
  }

  async function submitReport(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setNotice(null);
    setError(null);
    setAuthNeeded(false);
    setIsSubmitting(true);
    try {
      await apiFetch("/api/v1/reports", {
        method: "POST",
        body: JSON.stringify({
          targetType: "ARTWORK",
          targetId: artwork.id,
          category: reportCategory,
          explanation: reportExplanation.trim(),
        }),
      });
      setReportExplanation("");
      setNotice("Report submitted for moderation review. Thank you for helping keep ArtCenter safe.");
    } catch (err: unknown) {
      handleError(err, "Unable to submit report.");
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <div className="glass rounded-3xl border rule p-6 md:p-7 space-y-5">
      <div className="flex flex-wrap gap-2" role="tablist" aria-label="Artwork actions">
        <button
          type="button"
          role="tab"
          aria-selected={tab === "inquire"}
          onClick={() => switchTab("inquire")}
          className={tab === "inquire" ? "btn btn-ink inline-flex items-center gap-1.5" : "btn btn-line inline-flex items-center gap-1.5"}
        >
          <MessageSquare className="w-4 h-4" aria-hidden="true" />
          Inquire
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === "commission"}
          onClick={() => switchTab("commission")}
          className={tab === "commission" ? "btn btn-ink inline-flex items-center gap-1.5" : "btn btn-line inline-flex items-center gap-1.5"}
        >
          <Sparkles className="w-4 h-4" aria-hidden="true" />
          Commission
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === "reserve"}
          onClick={() => switchTab("reserve")}
          className={tab === "reserve" ? "btn btn-ink inline-flex items-center gap-1.5" : "btn btn-line inline-flex items-center gap-1.5"}
        >
          <BookmarkCheck className="w-4 h-4" aria-hidden="true" />
          Reserve
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === "report"}
          onClick={() => switchTab("report")}
          className={tab === "report" ? "btn btn-ink inline-flex items-center gap-1.5" : "btn btn-line inline-flex items-center gap-1.5"}
        >
          <Flag className="w-4 h-4" aria-hidden="true" />
          Report
        </button>
      </div>

      {notice && (
        <div className="rounded-2xl border border-emerald-400/40 bg-emerald-500/15 text-emerald-200 px-4 py-3 text-sm flex items-start gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" aria-hidden="true" />
          <div className="space-y-1">
            <p>{notice}</p>
            {tab === "inquire" && (
              <Link href="/messages" className="underline hover:text-white">
                Open Messages
              </Link>
            )}
          </div>
        </div>
      )}

      {error && (
        <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-4 py-3 text-sm flex items-start gap-2">
          <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" aria-hidden="true" />
          <div className="space-y-1">
            <p>{error}</p>
            {authNeeded && (
              <Link href="/login" className="underline hover:text-white">
                Sign in to continue
              </Link>
            )}
          </div>
        </div>
      )}

      {tab === "inquire" && (
        <form onSubmit={submitInquiry} className="space-y-4">
          <p className="text-sm opacity-75">
            Send a direct message to <strong>{artwork.artistName}</strong> about availability,
            framing, provenance, or viewing. Inquiries do not reserve the piece.
          </p>
          <textarea
            required
            minLength={5}
            maxLength={2000}
            rows={4}
            value={inquiryMessage}
            onChange={(e) => setInquiryMessage(e.target.value)}
            placeholder="Hello, I'm interested in this artwork. Could you share more about…"
            className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent text-sm"
          />
          <button type="submit" disabled={isSubmitting} className="btn btn-ink w-full justify-center">
            {isSubmitting ? "Sending…" : "Send inquiry"}
          </button>
        </form>
      )}

      {tab === "commission" && (
        <form onSubmit={submitCommission} className="space-y-4">
          <p className="text-sm opacity-75">
            Request a custom piece inspired by this work. Final price and terms are agreed directly
            with the artist after submission.
          </p>
          <label className="block space-y-1.5 text-sm">
            <span className="label opacity-70">Creative brief (20–2000 chars)</span>
            <textarea
              required
              minLength={20}
              maxLength={2000}
              rows={4}
              value={commissionBrief}
              onChange={(e) => setCommissionBrief(e.target.value)}
              placeholder="Describe subject, dimensions, medium, color mood, and placement…"
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Budget (ETB)</span>
              <input
                type="number"
                required
                min="100"
                step="100"
                value={commissionBudget}
                onChange={(e) => setCommissionBudget(e.target.value)}
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              />
            </label>
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Target date (optional)</span>
              <input
                type="date"
                value={commissionTargetDate}
                onChange={(e) => setCommissionTargetDate(e.target.value)}
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              />
            </label>
          </div>
          <button type="submit" disabled={isSubmitting} className="btn btn-ink w-full justify-center">
            {isSubmitting ? "Submitting…" : "Submit commission request"}
          </button>
        </form>
      )}

      {tab === "reserve" && (
        <form onSubmit={submitReservation} className="space-y-4">
          <p className="text-sm opacity-75">
            Artist/admin action: manually reserve this available artwork for an identified buyer.
          </p>
          <label className="block space-y-1.5 text-sm">
            <span className="label opacity-70">Buyer User ID (UUID)</span>
            <input
              type="text"
              required
              value={reserveBuyerId}
              onChange={(e) => setReserveBuyerId(e.target.value)}
              placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
              className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
            />
          </label>
          <label className="block space-y-1.5 text-sm">
            <span className="label opacity-70">Reservation note</span>
            <input
              type="text"
              required
              maxLength={500}
              value={reserveReason}
              onChange={(e) => setReserveReason(e.target.value)}
              placeholder="e.g. Confirmed direct sale pending bank transfer"
              className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
            />
          </label>
          <button type="submit" disabled={isSubmitting} className="btn btn-ink w-full justify-center">
            {isSubmitting ? "Reserving…" : "Reserve artwork"}
          </button>
        </form>
      )}

      {tab === "report" && (
        <form onSubmit={submitReport} className="space-y-4">
          <p className="text-sm opacity-75">
            Flag misleading details, suspected IP violations, or policy concerns for moderator
            review.
          </p>
          <label className="block space-y-1.5 text-sm">
            <span className="label opacity-70">Category</span>
            <select
              value={reportCategory}
              onChange={(e) => setReportCategory(e.target.value)}
              className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
            >
              {REPORT_CATEGORIES.map((cat) => (
                <option key={cat} value={cat}>
                  {cat.replaceAll("_", " ")}
                </option>
              ))}
            </select>
          </label>
          <label className="block space-y-1.5 text-sm">
            <span className="label opacity-70">Explanation</span>
            <textarea
              required
              rows={3}
              maxLength={2000}
              value={reportExplanation}
              onChange={(e) => setReportExplanation(e.target.value)}
              placeholder="Describe the issue clearly for our moderation team…"
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <button type="submit" disabled={isSubmitting} className="btn btn-line w-full justify-center">
            {isSubmitting ? "Submitting…" : "Submit report"}
          </button>
        </form>
      )}
    </div>
  );
}
