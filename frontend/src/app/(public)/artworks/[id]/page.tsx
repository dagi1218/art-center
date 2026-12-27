import { ArtworkDetailView } from "./_components/ArtworkDetailView";

export default async function ArtworkDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <ArtworkDetailView artworkId={id} />;
}
