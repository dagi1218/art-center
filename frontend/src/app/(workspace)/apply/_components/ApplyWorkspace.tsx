"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { ArtistApplicationResponse, CuratorApplicationResponse } from "@/types/api";
import { ApplyLifecycleSidebar } from "./ApplyLifecycleSidebar";
import { ApplicationStatusCard } from "./ApplicationStatusCard";
import { ArtistApplicationForm } from "./ArtistApplicationForm";
import { ApplySkeleton } from "./ApplySkeleton";
import { CuratorApplicationForm } from "./CuratorApplicationForm";
import { CuratorStatusCard } from "./CuratorStatusCard";
import { InvitationBanner } from "./InvitationBanner";

type OnboardingTrack = "artist" | "curator";

export function ApplyWorkspace({
  initialInvitationToken,
}: {
  initialInvitationToken?: string;
}) {
  const queryClient = useQueryClient();
  const [track, setTrack] = useState<OnboardingTrack>("artist");
  const [bannerMessage, setBannerMessage] = useState<string | null>(null);
  const [isResubmitting, setIsResubmitting] = useState(false);

  const {
    data: existingApplication,
    error: fetchError,
    isLoading,
    refetch,
  } = useQuery({
    queryKey: ["onboarding", "artist", "application"],
    queryFn: () => apiFetch<ArtistApplicationResponse>("/api/v1/onboarding/artist/application"),
    retry: false,
  });

  const {
    data: existingCuratorApp,
    isLoading: curatorLoading,
    error: curatorError,
  } = useQuery({
    queryKey: ["onboarding", "curator", "application"],
    queryFn: () =>
      apiFetch<CuratorApplicationResponse>("/api/v1/onboarding/curator/application"),
    retry: false,
    enabled: track === "curator",
  });

  const errorStatus = fetchError instanceof ApiClientError ? fetchError.status : null;
  const curatorErrorStatus =
    curatorError instanceof ApiClientError ? curatorError.status : null;
  const isUnauthenticated =
    errorStatus === 401 || (track === "curator" && curatorErrorStatus === 401);
  const isUnexpectedFetchError =
    Boolean(fetchError) && errorStatus !== 401 && errorStatus !== 404;

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1200px] px-5 md:px-10 min-h-[75vh]">
      <div className="grid lg:grid-cols-12 gap-10">
        <ApplyLifecycleSidebar
          hasApplication={Boolean(existingApplication)}
          status={existingApplication?.status}
        />

        <div className="lg:col-span-7">
          <div className="mb-6 flex flex-wrap gap-2" role="tablist" aria-label="Onboarding role track">
            <button
              type="button"
              role="tab"
              aria-selected={track === "artist"}
              onClick={() => {
                setBannerMessage(null);
                setTrack("artist");
              }}
              className={`chip ${track === "artist" ? "is-on" : ""}`}
            >
              Artist Authorization (ART-2)
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={track === "curator"}
              onClick={() => {
                setBannerMessage(null);
                setTrack("curator");
              }}
              className={`chip ${track === "curator" ? "is-on" : ""}`}
            >
              Curator Authorization (ART-65)
            </button>
          </div>

          {bannerMessage && (
            <div className="mb-6 glass rounded-2xl p-4 border border-accent/40 text-sm">
              {bannerMessage}
            </div>
          )}

          {initialInvitationToken && (
            <InvitationBanner
              token={initialInvitationToken}
              onAccepted={() =>
                setBannerMessage(
                  "Invitation accepted. Complete and submit your artist application below.",
                )
              }
            />
          )}

          {isUnauthenticated && !initialInvitationToken && (
            <div className="mb-8 glass rounded-2xl p-5 flex flex-wrap items-center justify-between gap-4">
              <div>
                <p className="label text-accent">Sign in required to submit</p>
                <p className="text-sm opacity-75 mt-1">
                  You must sign in with a verified email and phone number to submit an artist
                  application.
                </p>
              </div>
              <Link href="/login" className="btn btn-ink">
                Sign in
              </Link>
            </div>
          )}

          {track === "curator" ? (
            curatorLoading ? (
              <ApplySkeleton embedded />
            ) : existingCuratorApp ? (
              <CuratorStatusCard application={existingCuratorApp} />
            ) : (
              <CuratorApplicationForm
                onNotice={setBannerMessage}
                onSuccess={(created) => {
                  queryClient.setQueryData(["onboarding", "curator", "application"], created);
                }}
              />
            )
          ) : isLoading ? (
            <ApplySkeleton embedded />
          ) : isUnexpectedFetchError ? (
            <section
              role="alert"
              className="glass rounded-3xl p-6 md:p-8 border border-red-400/40 space-y-4"
            >
              <p className="label text-red-400">Connection error</p>
              <h2 className="font-display text-3xl">Unable to check your application status</h2>
              <p className="text-sm opacity-75">
                {fetchError instanceof Error
                  ? fetchError.message
                  : "The onboarding service did not respond as expected."}
              </p>
              <div className="flex flex-wrap gap-3 pt-2">
                <button type="button" onClick={() => void refetch()} className="btn btn-ink">
                  Retry
                </button>
                <Link href="/" className="btn btn-line">
                  Back to home
                </Link>
              </div>
            </section>
          ) : existingApplication && !isResubmitting ? (
            <ApplicationStatusCard
              application={existingApplication}
              onResubmit={() => {
                setBannerMessage(null);
                setIsResubmitting(true);
              }}
            />
          ) : existingApplication && isResubmitting ? (
            <ArtistApplicationForm
              mode="resubmit"
              initialApplication={existingApplication}
              onNotice={setBannerMessage}
              onCancel={() => setIsResubmitting(false)}
              onSuccess={(updated) => {
                setIsResubmitting(false);
                queryClient.setQueryData(["onboarding", "artist", "application"], updated);
                void queryClient.invalidateQueries({
                  queryKey: ["onboarding", "artist", "history"],
                });
              }}
            />
          ) : (
            <ArtistApplicationForm
              invitationToken={initialInvitationToken}
              onNotice={setBannerMessage}
              onSuccess={(created) => {
                queryClient.setQueryData(["onboarding", "artist", "application"], created);
              }}
            />
          )}
        </div>
      </div>
    </main>
  );
}
