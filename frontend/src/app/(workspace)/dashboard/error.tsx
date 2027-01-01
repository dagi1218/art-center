"use client";

import Link from "next/link";

export default function DashboardError({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh]">
      <div className="glass rounded-3xl p-8 max-w-2xl space-y-4">
        <p className="label text-red-400">Workspace Error</p>
        <h1 className="font-display text-4xl">Unable to render dashboard</h1>
        <p className="text-sm opacity-75">{error.message || "Unexpected workspace failure."}</p>
        <div className="flex flex-wrap gap-3 pt-2">
          <button type="button" onClick={reset} className="btn btn-ink">
            Try again
          </button>
          <Link href="/" className="btn btn-line">
            Back to home
          </Link>
        </div>
      </div>
    </main>
  );
}
