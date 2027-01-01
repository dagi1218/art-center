import { ArtistPublicProfileView } from "./_components/ArtistPublicProfileView";

export default async function ArtistProfilePage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <ArtistPublicProfileView artistId={id} />;
}
