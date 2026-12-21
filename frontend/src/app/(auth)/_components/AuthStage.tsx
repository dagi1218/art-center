import Link from "next/link";
import type { ReactNode } from "react";
import { GlassCard } from "@/components/ui";

interface AuthStageProps {
  artworkSrc: string;
  caption?: string;
  children: ReactNode;
}

/**
 * Full-bleed atmospheric stage matching Nocturne / Atelier `login.html`, `signup.html`, and `verify.html`:
 * Ken Burns artwork backdrop, radial vignette, drifting aurora glow, centered wordmark, and luminous glass card.
 */
export function AuthStage({ artworkSrc, caption, children }: AuthStageProps) {
  return (
    <main className="relative min-h-[100svh] grid place-items-center px-4 py-24 overflow-hidden">
      <div className="absolute inset-0 pointer-events-none" aria-hidden="true">
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img
          src={artworkSrc}
          alt=""
          className="w-full h-full object-cover opacity-40 kenburns"
        />
      </div>
      <div
        className="absolute inset-0 pointer-events-none bg-[radial-gradient(ellipse_at_center,transparent_0%,rgb(var(--paper))_75%)]"
        aria-hidden="true"
      />
      <div
        className="aurora w-[42vw] h-[42vw] bg-accent/20 left-[8%] top-[8%]"
        aria-hidden="true"
      />
      <div
        className="aurora w-[30vw] h-[30vw] bg-accent/15 right-[6%] bottom-[6%]"
        style={{ animationDelay: "-6s" }}
        aria-hidden="true"
      />

      <Link
        href="/"
        data-cursor="Home"
        className="absolute top-7 left-1/2 -translate-x-1/2 z-10 font-display text-2xl tracking-[0.28em] uppercase whitespace-nowrap hover:text-accent transition"
      >
        Art<span className="text-accent">·</span>Center
      </Link>

      <div className="relative z-10 w-full max-w-[460px]">
        <GlassCard reveal>{children}</GlassCard>
      </div>

      {caption && (
        <p className="absolute bottom-6 left-1/2 -translate-x-1/2 z-10 text-xs opacity-50 whitespace-nowrap">
          {caption}
        </p>
      )}
    </main>
  );
}
