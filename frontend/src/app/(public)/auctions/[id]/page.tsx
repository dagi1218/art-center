import { AuctionRoomView } from "./_components/AuctionRoomView";

export default async function AuctionRoomPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <AuctionRoomView auctionId={id} />;
}
