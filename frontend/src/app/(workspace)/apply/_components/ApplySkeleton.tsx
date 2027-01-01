export function ApplySkeleton({ embedded = false }: { embedded?: boolean }) {
  const grid = (
    <div className="grid lg:grid-cols-12 gap-10 animate-pulse" aria-busy="true" aria-live="polite">
      {!embedded && (
        <div className="lg:col-span-5 space-y-5">
          <div className="h-3 w-32 rounded-full bg-ink/15" />
          <div className="h-14 w-3/4 rounded-2xl bg-ink/15" />
          <div className="h-14 w-1/2 rounded-2xl bg-ink/10" />
          <div className="h-4 w-full rounded bg-ink/10 mt-6" />
          <div className="h-4 w-5/6 rounded bg-ink/10" />
          <div className="mt-10 space-y-4">
            {[0, 1, 2, 3].map((step) => (
              <div key={step} className="flex gap-4 items-center">
                <div className="w-9 h-9 rounded-full bg-ink/15 shrink-0" />
                <div className="space-y-2 flex-1">
                  <div className="h-3.5 w-28 rounded bg-ink/15" />
                  <div className="h-3 w-52 rounded bg-ink/10" />
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      <div className={embedded ? "space-y-6" : "lg:col-span-7 space-y-6"}>
        <div className="glass rounded-3xl p-6 md:p-8 space-y-6">
          <div className="flex items-center justify-between border-b rule pb-5">
            <div className="space-y-2">
              <div className="h-3 w-28 rounded bg-ink/15" />
              <div className="h-8 w-56 rounded-xl bg-ink/15" />
            </div>
            <div className="h-8 w-24 rounded-full bg-ink/15" />
          </div>
          <div className="grid sm:grid-cols-2 gap-5">
            <div className="h-12 rounded-xl bg-ink/10" />
            <div className="h-12 rounded-xl bg-ink/10" />
          </div>
          <div className="h-12 rounded-xl bg-ink/10" />
          <div className="h-28 rounded-xl bg-ink/10" />
          <div className="flex gap-3 pt-2">
            <div className="h-11 w-40 rounded-full bg-ink/15" />
            <div className="h-11 w-32 rounded-full bg-ink/10" />
          </div>
        </div>
      </div>
    </div>
  );

  if (embedded) {
    return grid;
  }

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1200px] px-5 md:px-10 min-h-[75vh]">
      {grid}
    </main>
  );
}
