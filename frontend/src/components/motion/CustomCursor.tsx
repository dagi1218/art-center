"use client";

import { useEffect, useRef } from "react";

/**
 * Smooth golden circular cursor ring + ambient spotlight tracker from Nocturne / Atelier.
 * Automatically disables itself on touch devices and when reduced motion is active.
 */
export function CustomCursor() {
  const ringRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (typeof window === "undefined") return;
    if (window.matchMedia("(hover: none), (pointer: coarse)").matches) return;

    const ring = ringRef.current;
    if (!ring) return;

    let x = -100;
    let y = -100;
    let cx = -100;
    let cy = -100;
    let rafId = 0;

    const isReduced = () => document.documentElement.classList.contains("reduce-motion");

    const onPointerMove = (e: PointerEvent) => {
      if (e.pointerType === "touch" || isReduced()) {
        ring.classList.remove("is-on");
        return;
      }

      x = e.clientX;
      y = e.clientY;
      ring.classList.add("is-on");
      document.body.style.setProperty("--cx", `${x}px`);
      document.body.style.setProperty("--cy", `${y}px`);

      const target = e.target as Element | null;
      const expandTarget = target?.closest?.(".art-card a, [data-cursor]") ?? null;
      const interactiveTarget =
        !expandTarget && target?.closest?.("a, button, input, select, textarea, [role='button']");

      ring.classList.toggle("is-big", Boolean(expandTarget));
      ring.classList.toggle("is-active", Boolean(interactiveTarget));
      ring.textContent = expandTarget
        ? expandTarget.getAttribute("data-cursor") || "View"
        : "";
    };

    const onPointerDown = () => {
      if (!isReduced()) ring.classList.add("is-active");
    };

    const onPointerUp = () => {
      ring.classList.remove("is-active");
    };

    const onPointerLeave = () => {
      ring.classList.remove("is-on", "is-big", "is-active");
      document.body.style.setProperty("--cx", "-999px");
      document.body.style.setProperty("--cy", "-999px");
    };

    const loop = () => {
      cx += (x - cx) * 0.2;
      cy += (y - cy) * 0.2;
      ring.style.transform = `translate3d(${cx.toFixed(1)}px, ${cy.toFixed(1)}px, 0)`;
      rafId = requestAnimationFrame(loop);
    };

    document.addEventListener("pointermove", onPointerMove, { passive: true });
    document.addEventListener("pointerdown", onPointerDown, { passive: true });
    document.addEventListener("pointerup", onPointerUp, { passive: true });
    document.addEventListener("pointerleave", onPointerLeave);
    rafId = requestAnimationFrame(loop);

    return () => {
      cancelAnimationFrame(rafId);
      document.removeEventListener("pointermove", onPointerMove);
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("pointerup", onPointerUp);
      document.removeEventListener("pointerleave", onPointerLeave);
    };
  }, []);

  return <div ref={ringRef} className="cursor" aria-hidden="true" />;
}
