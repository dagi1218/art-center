export default function RouteLoading() {
  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[70vh] space-y-6">
      <div className="h-6 w-32 rounded-full bg-current/10 animate-pulse" />
      <div className="h-14 w-96 max-w-full rounded-xl bg-current/10 animate-pulse" />
      <div className="grid gap-6 md:grid-cols-3">
        {[0, 1, 2].map((i) => (
          <div key={i} className="h-64 rounded-3xl bg-current/10 animate-pulse" />
        ))}
      </div>
    </main>
  );
}
