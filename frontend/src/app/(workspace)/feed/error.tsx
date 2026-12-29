"use client";

export default function RouteError({
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[960px] px-5 md:px-10 min-h-[70vh] space-y-5">
      <p className="label text-accent">Unexpected Error</p>
      <h1 className="font-display text-4xl">Could not load your feed</h1>
      <p className="opacity-75 text-sm">Please try again in a moment.</p>
      <button type="button" onClick={reset} className="btn btn-ink">
        Retry
      </button>
    </main>
  );
}
