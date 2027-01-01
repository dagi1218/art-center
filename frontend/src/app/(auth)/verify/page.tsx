import { AuthStage } from "../_components/AuthStage";
import { VerifyWorkspace } from "../_components/VerifyWorkspace";

export default function VerifyPage() {
  return (
    <AuthStage
      artworkSrc="/images/artworks/art-19.jpg"
      caption="Two-step identity confirmation · ART-14 & ART-15"
    >
      <VerifyWorkspace />
    </AuthStage>
  );
}
