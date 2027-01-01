import type { ReactNode } from "react";

type StatusTone = "error" | "success" | "info";

const TONE_CLASS: Record<StatusTone, string> = {
  error: "banner-error",
  success: "banner-success",
  info: "banner-info",
};

interface StatusBannerProps {
  tone: StatusTone;
  children: ReactNode;
  className?: string;
}

/**
 * Accessible frosted feedback banner adapting smoothly to Nocturne (dark) & Atelier (light).
 */
export function StatusBanner({ tone, children, className = "" }: StatusBannerProps) {
  return (
    <div
      role={tone === "error" ? "alert" : "status"}
      className={`rounded-2xl border px-4 py-3 text-xs leading-relaxed ${TONE_CLASS[tone]} ${className}`}
    >
      {children}
    </div>
  );
}
