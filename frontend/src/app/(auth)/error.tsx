"use client";

import Link from "next/link";
import { AuthStage } from "./_components/AuthStage";
import { StatusBanner } from "@/components/ui";

export default function AuthError({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <AuthStage artworkSrc="/images/artworks/art-10.jpg">
      <div className="space-y-5 text-center">
        <p className="label text-accent">Authentication</p>
        <h1 className="font-display text-4xl font-light">
          Something went <em>wrong</em>
        </h1>
        <StatusBanner tone="error">
          {error.message || "We could not load this page. Please try again."}
        </StatusBanner>
        <div className="flex flex-wrap justify-center gap-3">
          <button type="button" onClick={reset} className="btn btn-ink">
            Try again
          </button>
          <Link href="/" className="btn btn-line">
            Back home
          </Link>
        </div>
      </div>
    </AuthStage>
  );
}
