"use client";

import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { ArtistInvitationResponse } from "@/types/api";

interface InvitationBannerProps {
  token: string;
  onAccepted: () => void;
}

export function InvitationBanner({ token, onAccepted }: InvitationBannerProps) {
  const queryClient = useQueryClient();

  const {
    data: invitation,
    error,
    isLoading,
    refetch,
  } = useQuery({
    queryKey: ["onboarding", "artist", "invitation", token],
    queryFn: () =>
      apiFetch<ArtistInvitationResponse>(
        `/api/v1/onboarding/artist/invitations/${encodeURIComponent(token)}`,
      ),
    retry: false,
  });

  const acceptMutation = useMutation({
    mutationFn: () =>
      apiFetch<ArtistInvitationResponse>(
        `/api/v1/onboarding/artist/invitations/${encodeURIComponent(token)}/accept`,
        { method: "POST" },
      ),
    onSuccess: (updated) => {
      queryClient.setQueryData(["onboarding", "artist", "invitation", token], updated);
      onAccepted();
    },
  });

  if (isLoading) {
    return (
      <div className="mb-6 glass rounded-2xl p-5 animate-pulse">
        <div className="h-3 w-36 rounded bg-ink/15" />
        <div className="h-4 w-2/3 rounded bg-ink/10 mt-3" />
      </div>
    );
  }

  if (error instanceof ApiClientError && error.status === 401) {
    return (
      <div className="mb-6 glass rounded-2xl p-5 border border-accent/40 flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="label text-accent">Artist invitation detected</p>
          <p className="text-sm opacity-80 mt-1">
            Sign in with the invited ArtCenter account to verify and accept this invitation.
          </p>
        </div>
        <Link href="/login" className="btn btn-ink">
          Sign in to accept
        </Link>
      </div>
    );
  }

  if (error) {
    return (
      <div
        role="alert"
        className="mb-6 glass rounded-2xl p-5 border border-red-400/40 flex flex-wrap items-center justify-between gap-4"
      >
        <div>
          <p className="label text-red-400">Invitation issue</p>
          <p className="text-sm opacity-80 mt-1">
            {error instanceof Error ? error.message : "Could not load this invitation."}
          </p>
        </div>
        <button type="button" onClick={() => void refetch()} className="btn btn-line">
          Retry
        </button>
      </div>
    );
  }

  if (!invitation) return null;

  return (
    <section className="mb-8 glass rounded-2xl p-5 border border-accent/35 space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="label text-accent">Artist invitation</p>
          <p className="text-sm font-medium mt-1">
            Issued for <span className="underline">{invitation.inviteeEmail}</span>
          </p>
        </div>
        <span className="chip is-on font-semibold">{invitation.status}</span>
      </div>

      {invitation.note && (
        <p className="text-sm opacity-75 italic">&ldquo;{invitation.note}&rdquo;</p>
      )}

      <p className="text-xs opacity-60 num">
        Expires {new Date(invitation.expiresAt).toLocaleDateString()} · Accepting does not grant
        artist privileges until your application is approved.
      </p>

      {acceptMutation.error && (
        <p role="alert" className="text-xs text-red-400">
          {acceptMutation.error instanceof Error
            ? acceptMutation.error.message
            : "Could not accept invitation."}
        </p>
      )}

      {invitation.status === "ISSUED" && (
        <button
          type="button"
          className="btn btn-ink"
          disabled={acceptMutation.isPending}
          onClick={() => acceptMutation.mutate()}
        >
          {acceptMutation.isPending ? "Accepting..." : "Accept invitation"}
        </button>
      )}
    </section>
  );
}
