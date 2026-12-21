import Link from "next/link";
import { AuthStage } from "../_components/AuthStage";

export default function ResetPasswordPage() {
  return (
    <AuthStage
      artworkSrc="/images/artworks/art-01.jpg"
      caption="Account Recovery · ART-19"
    >
      <div className="text-center">
        <p className="label text-accent">Account Recovery</p>
        <h1 className="font-display text-5xl font-light mt-3">
          Reset <em>password</em>
        </h1>
        <p className="mt-4 text-sm opacity-75 leading-relaxed">
          Token-based password recovery completion view (<strong>ART-19</strong>) will be wired in Sprint 2.
        </p>
        <div className="mt-7">
          <Link href="/login" className="btn btn-line w-full justify-center !py-3.5">
            Back to sign in
          </Link>
        </div>
      </div>
    </AuthStage>
  );
}
