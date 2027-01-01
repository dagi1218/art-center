import { use } from "react";
import { ExhibitionRoomExperience } from "./ExhibitionRoomExperience";

export default function ExhibitionRoomPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = use(params);
  return <ExhibitionRoomExperience exhibitionId={id} />;
}
