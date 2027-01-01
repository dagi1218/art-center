export function DashboardSkeleton({ embedded = false }: { embedded?: boolean }) {
  const content = (
    <div className="space-y-8 animate-pulse" aria-busy="true" aria-live="polite">
      {!embedded && (
        <div className="space-y-3">
          <div className="h-3 w-28 rounded bg-ink/15" />
          <div className="h-12 w-72 rounded-2xl bg-ink/15" />
          <div className="h-4 w-2/3 rounded bg-ink/10" />
        </div>
      )}
      <div className="grid lg:grid-cols-12 gap-8">
        <div className="lg:col-span-5 glass rounded-3xl p-6 space-y-4">
          <div className="h-6 w-48 rounded bg-ink/15" />
          <div className="h-12 rounded-xl bg-ink/10" />
          <div className="h-24 rounded-xl bg-ink/10" />
          <div className="h-11 w-36 rounded-full bg-ink/15" />
        </div>
        <div className="lg:col-span-7 glass rounded-3xl p-6 space-y-4">
          <div className="h-6 w-44 rounded bg-ink/15" />
          <div className="h-16 rounded-2xl bg-ink/10" />
          <div className="h-16 rounded-2xl bg-ink/10" />
        </div>
      </div>
    </div>
  );

  if (embedded) return content;

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh]">
      {content}
    </main>
  );
}
