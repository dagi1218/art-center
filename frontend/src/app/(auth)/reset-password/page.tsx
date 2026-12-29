import { AuthStage } from "../_components/AuthStage";
import { ResetPasswordForm } from "./_components/ResetPasswordForm";

export default async function ResetPasswordPage({
  searchParams,
}: {
  searchParams: Promise<{ token?: string }>;
}) {
  const { token } = await searchParams;
  return (
    <AuthStage artworkSrc="/images/artworks/art-01.jpg" caption="Account Recovery · ART-19">
      <ResetPasswordForm initialToken={token} />
    </AuthStage>
  );
}
