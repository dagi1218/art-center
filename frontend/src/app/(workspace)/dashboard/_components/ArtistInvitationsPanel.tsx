"use client";

import { useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { zodResolver } from "@hookform/resolvers/zod";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { ArtistInvitationRequest, ArtistInvitationResponse } from "@/types/api";
import { DashboardSkeleton } from "./DashboardSkeleton";

const invitationSchema = z.object({
  inviteeEmail: z
    .string()
    .trim()
    .email("Enter a valid email address.")
    .max(255, "Email must not exceed 255 characters."),
  note: z.string().trim().max(500, "Note must not exceed 500 characters.").optional(),
});

type InvitationFormValues = z.infer<typeof invitationSchema>;

export function ArtistInvitationsPanel() {
  const queryClient = useQueryClient();
  const [issueError, setIssueError] = useState<string | null>(null);
  const [issueNotice, setIssueNotice] = useState<string | null>(null);
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const {
    data: invitations,
    error: fetchError,
    isLoading,
    refetch,
  } = useQuery({
    queryKey: ["onboarding", "artist", "invitations"],
    queryFn: () =>
      apiFetch<ArtistInvitationResponse[]>("/api/v1/onboarding/artist/invitations"),
    retry: false,
  });

  const {
    register,
    handleSubmit,
    setError,
    reset,
    formState: { errors },
  } = useForm<InvitationFormValues>({
    resolver: zodResolver(invitationSchema),
    defaultValues: { inviteeEmail: "", note: "" },
  });

  const issueMutation = useMutation({
    mutationFn: (payload: ArtistInvitationRequest) =>
      apiFetch<ArtistInvitationResponse>("/api/v1/onboarding/artist/invitations", {
        method: "POST",
        body: JSON.stringify(payload),
      }),
    onSuccess: (created) => {
      setIssueError(null);
      setIssueNotice(`Invitation issued to ${created.inviteeEmail}.`);
      reset({ inviteeEmail: "", note: "" });
      queryClient.setQueryData<ArtistInvitationResponse[]>(
        ["onboarding", "artist", "invitations"],
        (prev) => (prev ? [created, ...prev] : [created]),
      );
    },
    onError: (err) => {
      if (err instanceof ApiClientError) {
        if (err.fieldErrors?.inviteeEmail) {
          setError("inviteeEmail", { message: err.fieldErrors.inviteeEmail });
        }
        if (err.fieldErrors?.note) {
          setError("note", { message: err.fieldErrors.note });
        }
        setIssueError(err.message);
        return;
      }
      setIssueError("Could not issue invitation.");
    },
  });

  async function copyInviteLink(inv: ArtistInvitationResponse) {
    if (typeof window === "undefined") return;
    const link = `${window.location.origin}/apply?invitation=${encodeURIComponent(inv.token)}`;
    try {
      await navigator.clipboard.writeText(link);
      setCopiedId(inv.id);
      setTimeout(() => setCopiedId((prev) => (prev === inv.id ? null : prev)), 2000);
    } catch {
      setIssueNotice(`Invite URL: ${link}`);
    }
  }

  const isUnauthenticated =
    fetchError instanceof ApiClientError && fetchError.status === 401;

  if (isLoading) {
    return <DashboardSkeleton embedded />;
  }

  if (isUnauthenticated) {
    return (
      <section className="glass rounded-3xl p-6 md:p-8 flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="label text-accent">Authentication required</p>
          <h2 className="font-display text-3xl mt-1">Sign in to manage workspace items</h2>
          <p className="text-sm opacity-75 mt-1">
            Curators and administrators can issue artist invitations; buyers can view incoming
            invitations once signed in.
          </p>
        </div>
        <Link href="/login" className="btn btn-ink">
          Sign in
        </Link>
      </section>
    );
  }

  if (fetchError) {
    return (
      <section role="alert" className="glass rounded-3xl p-6 border border-red-400/40 space-y-3">
        <p className="label text-red-400">Connection error</p>
        <p className="text-sm opacity-80">
          {fetchError instanceof Error
            ? fetchError.message
            : "Could not load artist invitations."}
        </p>
        <button type="button" onClick={() => void refetch()} className="btn btn-line">
          Retry
        </button>
      </section>
    );
  }

  return (
    <div className="grid lg:grid-cols-12 gap-8">
      <section className="lg:col-span-5 glass rounded-3xl p-6 md:p-7 space-y-5">
        <div>
          <p className="label text-accent">ART-26 · Curators &amp; Admins</p>
          <h2 className="font-display text-3xl mt-1">Invite an artist</h2>
          <p className="text-sm opacity-70 mt-1">
            Authorized administrators and curators can issue a 14-day onboarding link tied to
            the invitee&apos;s email address.
          </p>
        </div>

        {issueNotice && (
          <div className="rounded-2xl border border-accent/40 bg-accent/10 p-3 text-sm">
            {issueNotice}
          </div>
        )}
        {issueError && (
          <div role="alert" className="rounded-2xl border border-red-400/40 bg-red-500/10 p-3 text-sm">
            {issueError}
          </div>
        )}

        <form
          className="space-y-4"
          onSubmit={handleSubmit((vals) => {
            setIssueError(null);
            setIssueNotice(null);
            issueMutation.mutate({
              inviteeEmail: vals.inviteeEmail,
              note: vals.note || undefined,
            });
          })}
          noValidate
        >
          <label className="block">
            <span className="label opacity-60 block mb-2">Invitee email</span>
            <input
              type="email"
              className="field"
              placeholder="artist@studio.et"
              {...register("inviteeEmail")}
            />
            {errors.inviteeEmail && (
              <p className="text-xs text-red-400 mt-1">{errors.inviteeEmail.message}</p>
            )}
          </label>

          <label className="block">
            <span className="label opacity-60 block mb-2">Curatorial note (optional)</span>
            <textarea
              className="field"
              rows={3}
              placeholder="Include context about why you are inviting this artist..."
              {...register("note")}
            />
            {errors.note && (
              <p className="text-xs text-red-400 mt-1">{errors.note.message}</p>
            )}
          </label>

          <button type="submit" className="btn btn-ink" disabled={issueMutation.isPending}>
            {issueMutation.isPending ? "Sending..." : "Issue invitation"}
          </button>
        </form>
      </section>

      <section className="lg:col-span-7 glass rounded-3xl p-6 md:p-7 space-y-5">
        <div className="flex items-center justify-between border-b rule pb-4">
          <div>
            <p className="label opacity-60">Lifecycle ledger</p>
            <h2 className="font-display text-3xl mt-1">Artist invitations</h2>
          </div>
          <span className="chip num">{invitations?.length ?? 0} total</span>
        </div>

        {!invitations || invitations.length === 0 ? (
          <p className="text-sm opacity-70 py-6">
            No artist invitations issued or received yet.
          </p>
        ) : (
          <ul className="space-y-3">
            {invitations.map((inv) => (
              <li
                key={inv.id}
                className="rounded-2xl border rule p-4 flex flex-wrap items-center justify-between gap-4"
              >
                <div className="min-w-0 space-y-1">
                  <p className="font-medium truncate">{inv.inviteeEmail}</p>
                  <p className="text-xs opacity-60 num">
                    Expires {new Date(inv.expiresAt).toLocaleDateString()}
                    {inv.note ? ` · ${inv.note}` : ""}
                  </p>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <span className="chip is-on text-xs">{inv.status}</span>
                  <button
                    type="button"
                    className="btn btn-line text-xs py-1.5 px-3"
                    onClick={() => void copyInviteLink(inv)}
                  >
                    {copiedId === inv.id ? "Copied" : "Copy link"}
                  </button>
                  <Link
                    href={`/apply?invitation=${encodeURIComponent(inv.token)}`}
                    className="btn btn-line text-xs py-1.5 px-3"
                  >
                    Open
                  </Link>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
