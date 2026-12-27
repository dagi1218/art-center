import { ExploreWorkspace } from "./_components/ExploreWorkspace";
import type { DiscoverySearchContentType } from "@/types/api";

type TypeParam = "ALL" | DiscoverySearchContentType;

function normalizeType(raw?: string): TypeParam {
  const upper = raw?.toUpperCase();
  if (upper === "ARTWORK" || upper === "ARTIST" || upper === "INSTITUTION") {
    return upper;
  }
  return "ALL";
}

export default async function ExplorePage({
  searchParams,
}: {
  searchParams: Promise<{ q?: string; type?: string }>;
}) {
  const params = await searchParams;
  return (
    <ExploreWorkspace
      initialQuery={params.q ?? ""}
      initialType={normalizeType(params.type)}
    />
  );
}
