import { ExhibitionDetailView } from "./_components/ExhibitionDetailView";

export default async function ExhibitionDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <ExhibitionDetailView exhibitionId={id} />;
}
