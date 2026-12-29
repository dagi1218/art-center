import { CuratorPublicProfileView } from "./_components/CuratorPublicProfileView";

export default async function CuratorProfilePage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <CuratorPublicProfileView curatorId={id} />;
}
