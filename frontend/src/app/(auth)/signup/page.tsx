import { AuthStage } from "../_components/AuthStage";
import { SignupForm } from "../_components/SignupForm";

export default function SignupPage() {
  return (
    <AuthStage
      artworkSrc="/images/artworks/art-03.jpg"
      caption="Verified accounts · Email & mandatory SMS OTP"
    >
      <SignupForm />
    </AuthStage>
  );
}
