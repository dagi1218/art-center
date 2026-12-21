"use client";

import { useEffect } from "react";
import { usePathname } from "next/navigation";

/**
 * Global IntersectionObserver driving `[data-reveal]` animations across App Router navigations.
 * Watches clip-reveal parents and respects the `.reduce-motion` accessibility toggle.
 */
export function RevealObserver() {
  const pathname = usePathname();

  useEffect(() => {
    const isReduced = () =>
      document.documentElement.classList.contains("reduce-motion") ||
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    const revealAll = () => {
      document.querySelectorAll<HTMLElement>("[data-reveal]:not(.is-in)").forEach((el) => {
        el.classList.add("is-in");
      });
    };

    if (!("IntersectionObserver" in window) || isReduced()) {
      revealAll();
      return;
    }

    const targets = new Map<Element, HTMLElement[]>();
    const io = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (!entry.isIntersecting) continue;
          const nodes = targets.get(entry.target) ?? [entry.target as HTMLElement];
          nodes.forEach((node) => node.classList.add("is-in"));
          io.unobserve(entry.target);
          targets.delete(entry.target);
        }
      },
      { rootMargin: "0px 0px -6% 0px", threshold: 0.05 },
    );

    const observePending = () => {
      document.querySelectorAll<HTMLElement>("[data-reveal]:not(.is-in)").forEach((el) => {
        const trigger =
          el.getAttribute("data-reveal") === "clip" && el.parentElement
            ? el.parentElement
            : el;
        const list = targets.get(trigger) ?? [];
        if (!list.includes(el)) {
          list.push(el);
          targets.set(trigger, list);
          io.observe(trigger);
        }
      });
    };

    observePending();

    const mo = new MutationObserver(() => {
      if (isReduced()) {
        revealAll();
      } else {
        observePending();
      }
    });
    mo.observe(document.body, { childList: true, subtree: true });

    return () => {
      io.disconnect();
      mo.disconnect();
    };
  }, [pathname]);

  return null;
}
