import { AuthStage } from "../_components/AuthStage";
import { LoginForm } from "../_components/LoginForm";

export default function LoginPage() {
  return (
    <AuthStage
      artworkSrc="/images/artworks/art-10.jpg"
      caption="ArtCenter Collection · Nocturne & Atelier Edition"
    >
      <LoginForm />
    </AuthStage>
  );
}
