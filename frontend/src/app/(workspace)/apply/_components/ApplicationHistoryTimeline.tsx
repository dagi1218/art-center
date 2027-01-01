"use client";

import type { ArtistApplicationHistoryEntry } from "@/types/api";

const ACTION_LABEL: Record<ArtistApplicationHistoryEntry["action"], string> = {
  SUBMITTED: "Application submitted",
  UPDATED: "Pending details updated",
  APPROVED: "Approved as Artist",
  REJECTED: "Rejected by reviewer",
  RESUBMITTED: "Revised & resubmitted",
};

interface ApplicationHistoryTimelineProps {
  entries: ArtistApplicationHistoryEntry[];
  isLoading?: boolean;
}

export function ApplicationHistoryTimeline({
  entries,
  isLoading = false,
}: ApplicationHistoryTimelineProps) {
  if (isLoading) {
    return (
      <div className="space-y-3 animate-pulse pt-2" aria-busy="true">
        <div className="h-4 w-40 rounded bg-ink/10" />
        <div className="h-10 w-full rounded-xl bg-ink/10" />
      </div>
    );
  }

  if (!entries.length) {
    return (
      <p className="text-xs opacity-60">
        Decision and lifecycle history will appear here as actions are recorded.
      </p>
    );
  }

  return (
    <ol className="relative border-l rule pl-5 space-y-4">
      {entries.map((entry) => (
        <li key={entry.id} className="relative">
          <span
            aria-hidden="true"
            className={`absolute -left-[25px] top-1 w-2.5 h-2.5 rounded-full ${
              entry.action === "APPROVED"
                ? "bg-emerald-400"
                : entry.action === "REJECTED"
                  ? "bg-red-400"
                  : "bg-accent"
            }`}
          />
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <p className="text-sm font-medium">{ACTION_LABEL[entry.action] ?? entry.action}</p>
            <time className="text-[11px] opacity-55 num">
              {new Date(entry.createdAt).toLocaleString()}
            </time>
          </div>
          {entry.note && (
            <p className="mt-1 text-xs opacity-75 leading-relaxed">{entry.note}</p>
          )}
        </li>
      ))}
    </ol>
  );
}
