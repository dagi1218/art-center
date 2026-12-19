"use client";

import Link from "next/link";

export default function ApplyError({
  error,
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1200px] px-5 md:px-10 min-h-[75vh]">
      <div className="glass rounded-3xl p-8 md:p-10 max-w-2xl space-y-5">
        <p className="label text-red-400">Artist Application Error</p>
        <h1 className="font-display text-4xl md:text-5xl tracking-tight">
          Something interrupted this page.
        </h1>
        <p className="text-sm opacity-75 leading-relaxed">
          {error.message || "An unexpected error occurred while loading the application page."}
        </p>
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
