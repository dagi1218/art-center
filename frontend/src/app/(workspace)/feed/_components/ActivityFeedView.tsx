"use client";

import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { GlassCard, StatusBanner } from "@/components/ui";

interface ActivityFeedItem {
  activityType: string;
  actorAccountType: string;
  actorAccountId: string;
  actorDisplayName: string;
  targetType: string;
  targetId: string;
  targetTitle: string;
  targetImageUrl?: string | null;
  occurredAt: string;
}

interface FollowingItem {
  accountType: string;
  accountId: string;
  followedAt: string;
}

interface PageResp<T> {
  items: T[];
  totalElements: number;
}

export function ActivityFeedView() {
  const queryClient = useQueryClient();

  const feedQuery = useQuery({
    queryKey: ["feed", "activity"],
    queryFn: () => apiFetch<PageResp<ActivityFeedItem>>("/api/v1/feed?page=0&size=25"),
    retry: false,
  });

  const followingQuery = useQuery({
    queryKey: ["feed", "following"],
    queryFn: () => apiFetch<PageResp<FollowingItem>>("/api/v1/following?page=0&size=50"),
    retry: false,
  });

  const unfollowMutation = useMutation({
    mutationFn: ({ accountType, accountId }: FollowingItem) =>
      apiFetch(
        `/api/v1/accounts/${encodeURIComponent(accountType)}/${encodeURIComponent(accountId)}/follow`,
        { method: "DELETE" },
      ),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ["feed"] });
    },
  });

  const isAuthError =
    feedQuery.error instanceof ApiClientError && feedQuery.error.status === 401;

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <div className="flex flex-wrap items-end justify-between gap-6">
        <div>
          <p className="label text-accent">Personalized Feed · ART-78</p>
          <h1 className="font-display text-5xl md:text-7xl tracking-tight mt-2">
            Your activity feed
          </h1>
          <p className="mt-3 max-w-2xl opacity-75 text-lg leading-relaxed">
            Latest public artworks and exhibitions from artists, curators, and institutions you follow.
          </p>
        </div>
        <Link href="/explore" className="btn btn-line">
          Discover artists
        </Link>
      </div>

      {isAuthError ? (
        <StatusBanner tone="info">
          <Link href="/login" className="underline">
            Sign in
          </Link>{" "}
          to view your personalized following list and activity feed.
        </StatusBanner>
      ) : (
        <div className="grid gap-8 lg:grid-cols-3">
          <section className="lg:col-span-2 space-y-4">
            <h2 className="font-display text-3xl">Recent updates</h2>
            {feedQuery.isLoading ? (
              <div className="h-48 rounded-3xl bg-current/10 animate-pulse" />
            ) : (feedQuery.data?.items.length ?? 0) === 0 ? (
              <GlassCard className="p-8 space-y-3">
                <p className="opacity-75 text-sm">
                  No updates yet. Follow artists or institutions from their profile pages.
                </p>
                <Link href="/explore" className="btn btn-ink inline-flex">
                  Browse marketplace
                </Link>
              </GlassCard>
            ) : (
              feedQuery.data?.items.map((item) => (
                <GlassCard key={`${item.activityType}-${item.targetId}`} className="p-6 space-y-2">
                  <div className="flex flex-wrap justify-between gap-2">
                    <span className="label text-accent">{item.activityType.replaceAll("_", " ")}</span>
                    <span className="text-xs opacity-60">
                      {new Date(item.occurredAt).toLocaleDateString()}
                    </span>
                  </div>
                  <p className="font-display text-2xl">{item.targetTitle}</p>
                  <p className="text-sm opacity-75">By {item.actorDisplayName}</p>
                  <div className="pt-2">
                    <Link
                      href={
                        item.targetType === "EXHIBITION"
                          ? `/exhibitions/${encodeURIComponent(item.targetId)}`
                          : `/artworks/${encodeURIComponent(item.targetId)}`
                      }
                      className="btn btn-line"
                    >
                      Open {item.targetType.toLowerCase()}
                    </Link>
                  </div>
                </GlassCard>
              ))
            )}
          </section>

          <aside className="space-y-4">
            <h2 className="font-display text-3xl">Following ({followingQuery.data?.totalElements ?? 0})</h2>
            <GlassCard className="p-6 space-y-3">
              {followingQuery.isLoading ? (
                <p className="opacity-70 text-sm">Loading...</p>
              ) : (followingQuery.data?.items.length ?? 0) === 0 ? (
                <p className="opacity-70 text-sm">You are not following anyone yet.</p>
              ) : (
                followingQuery.data?.items.map((f) => (
                  <div
                    key={`${f.accountType}-${f.accountId}`}
                    className="flex items-center justify-between gap-3 border-b rule pb-3 last:border-b-0 last:pb-0"
                  >
                    <div className="min-w-0">
                      <p className="label text-accent">{f.accountType}</p>
                      <p className="text-xs opacity-75 truncate">{f.accountId}</p>
                    </div>
                    <button
                      type="button"
                      disabled={unfollowMutation.isPending}
                      onClick={() => unfollowMutation.mutate(f)}
                      className="btn btn-line !py-1.5 !px-3 text-xs"
                    >
                      Unfollow
                    </button>
                  </div>
                ))
              )}
            </GlassCard>
          </aside>
        </div>
      )}
    </main>
  );
}
