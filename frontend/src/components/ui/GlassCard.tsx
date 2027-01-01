import type { ReactNode } from "react";

interface GlassCardProps {
  children: ReactNode;
  className?: string;
  glow?: boolean;
  reveal?: boolean;
}

/**
 * Frosted Nocturne / Atelier glass card with optional luminous accent border.
 */
export function GlassCard({
  children,
  className = "",
  glow = true,
  reveal = false,
}: GlassCardProps) {
  return (
    <div
      data-reveal={reveal ? "" : undefined}
      className={`glass ${glow ? "glow-border" : ""} rounded-[32px] p-7 sm:p-10 shadow-[0_40px_120px_-30px_rgb(0_0_0/0.7)] ${className}`}
    >
      {children}
    </div>
  );
}
