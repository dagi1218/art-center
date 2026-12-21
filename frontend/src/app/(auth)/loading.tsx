import { AuthStage } from "./_components/AuthStage";

export default function AuthLoading() {
  return (
    <AuthStage artworkSrc="/images/artworks/art-10.jpg">
      <div className="space-y-4 animate-pulse" aria-busy="true" aria-label="Loading">
        <div className="h-3 w-24 mx-auto rounded-full bg-ink/15" />
        <div className="h-10 w-44 mx-auto rounded-xl bg-ink/10" />
        <div className="h-12 w-full rounded-[14px] bg-ink/10 mt-6" />
        <div className="h-12 w-full rounded-[14px] bg-ink/10" />
        <div className="h-12 w-full rounded-full bg-accent/25 mt-2" />
      </div>
    </AuthStage>
  );
}
