"use client";

import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { BadgeCheck, Star } from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { GlassCard, StatusBanner } from "@/components/ui";
import type { ReviewResponse } from "@/types/api";

interface CredentialBadge {
  category: string;
  label: string;
  status: string;
  scope: string;
}

interface ReviewPage {
  items: ReviewResponse[];
  totalElements: number;
}

export function ArtistReviewsAndBadges({ artistId }: { artistId: string }) {
  const [following, setFollowing] = useState(false);
  const [followNotice, setFollowNotice] = useState("");
  const [followErr, setFollowErr] = useState("");

  const badgesQuery = useQuery({
    queryKey: ["users", artistId, "badges"],
    queryFn: () =>
      apiFetch<CredentialBadge[]>(`/api/v1/users/${encodeURIComponent(artistId)}/badges`),
    retry: false,
  });

  const reviewsQuery = useQuery({
    queryKey: ["artists", artistId, "reviews"],
    queryFn: () =>
      apiFetch<ReviewPage>(`/api/v1/artists/${encodeURIComponent(artistId)}/reviews?page=0&size=12`),
    retry: false,
  });

  const followMutation = useMutation({
    mutationFn: (shouldFollow: boolean) =>
      apiFetch(`/api/v1/accounts/ARTIST/${encodeURIComponent(artistId)}/follow`, {
        method: shouldFollow ? "POST" : "DELETE",
      }),
    onSuccess: (_data, shouldFollow) => {
      setFollowing(shouldFollow);
      setFollowErr("");
      setFollowNotice(shouldFollow ? "Now following this artist." : "Unfollowed this artist.");
    },
    onError: (err) => {
      setFollowNotice("");
      setFollowErr(
        err instanceof ApiClientError && err.status === 401
          ? "Sign in to follow this artist."
          : err instanceof ApiClientError
            ? err.message
            : "Could not update follow status.",
      );
    },
  });

  return (
    <section className="space-y-6 pt-4">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-2">
          {(badgesQuery.data ?? []).map((b) => (
            <span
              key={`${b.category}-${b.label}`}
              title={b.scope}
              className="pill bg-emerald-500/15 text-emerald-300 border-emerald-400/40 inline-flex items-center gap-1.5"
            >
              <BadgeCheck className="w-3.5 h-3.5" aria-hidden="true" />
              {b.label}
            </span>
          ))}
        </div>
        <button
          type="button"
          disabled={followMutation.isPending}
          onClick={() => followMutation.mutate(!following)}
          className={following ? "btn btn-line" : "btn btn-ink"}
        >
          {following ? "Following" : "Follow artist"}
        </button>
      </div>

      {(badgesQuery.data?.length ?? 0) > 0 ? (
        <p className="text-xs opacity-70">
          Professional credentials do not verify artwork authenticity or guarantee transaction reliability.
        </p>
      ) : null}

      {followNotice ? <StatusBanner tone="success">{followNotice}</StatusBanner> : null}
      {followErr ? <StatusBanner tone="error">{followErr}</StatusBanner> : null}

      <GlassCard className="p-6 md:p-8 space-y-4">
        <div className="flex items-center justify-between gap-4">
          <h2 className="font-display text-3xl">Transaction reviews</h2>
          <span className="label opacity-70">{reviewsQuery.data?.totalElements ?? 0} published</span>
        </div>
        {reviewsQuery.isLoading ? (
          <p className="text-sm opacity-70">Loading reviews...</p>
        ) : (reviewsQuery.data?.items.length ?? 0) === 0 ? (
          <p className="text-sm opacity-70">
            No completed transaction reviews have been published yet.
          </p>
        ) : (
          <div className="grid gap-4 md:grid-cols-2">
            {reviewsQuery.data?.items.map((review) => (
              <div key={review.id} className="border rule rounded-2xl p-4 space-y-2">
                <div className="flex items-center justify-between gap-2">
                  <p className="font-medium text-sm">{review.authorDisplayName}</p>
                  <span className="inline-flex items-center gap-1 text-accent text-sm">
                    <Star className="w-3.5 h-3.5 fill-current" aria-hidden="true" />
                    {review.rating}/5
                  </span>
                </div>
                {review.comment ? (
                  <p className="text-sm opacity-80 leading-relaxed">{review.comment}</p>
                ) : null}
                {review.commissionId ? (
                  <p className="text-xs opacity-60">Completed custom commission · {review.commissionId}</p>
                ) : null}
                <p className="text-xs opacity-55">
                  {new Date(review.publishedAt).toLocaleDateString()}
                </p>
              </div>
            ))}
          </div>
        )}
      </GlassCard>
    </section>
  );
}
