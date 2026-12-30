"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";
import { Menu, Search, Bell, MessageSquare, X } from "lucide-react";

const NAV_LINKS = [
  { href: "/explore", label: "Discover" },
  { href: "/feed", label: "Feed" },
  { href: "/auctions", label: "Auctions" },
  { href: "/exhibitions", label: "Exhibitions" },
  { href: "/exhibitions/ex1/room", label: "3D Room" },
  { href: "/studio", label: "Studio" },
];

export function Navbar() {
  const pathname = usePathname();
  const [mobileOpen, setMobileOpen] = useState(false);
  const menuButtonRef = useRef<HTMLButtonElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const closeMenu = useCallback(() => {
    setMobileOpen(false);
    requestAnimationFrame(() => menuButtonRef.current?.focus());
  }, []);

  useEffect(() => {
    if (!mobileOpen) return;
    closeButtonRef.current?.focus();
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") closeMenu();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [closeMenu, mobileOpen]);

  return (
    <>
      <header className="fixed top-0 inset-x-0 z-50 px-3 sm:px-6 pt-3">
        <div className="mx-auto max-w-[1440px] h-[64px] px-5 glass rounded-full flex items-center justify-between gap-4">
          <Link
            href="/"
            className="font-display text-2xl tracking-[0.12em] uppercase whitespace-nowrap"
          >
            Art<span className="text-accent">·</span>Center
          </Link>

          <nav className="hidden lg:flex items-center gap-1 text-sm" aria-label="Primary">
            {NAV_LINKS.map((item) => {
              const active = pathname === item.href || pathname.startsWith(`${item.href}/`);
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  className={`px-3.5 py-2 rounded-full transition ${
                    active ? "bg-ink/10 text-accent" : "opacity-80 hover:opacity-100 hover:bg-ink/5"
                  }`}
                  aria-current={active ? "page" : undefined}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>

          <div className="flex items-center gap-1.5">
            <Link
              href="/explore"
              aria-label="Search"
              className="hidden sm:grid w-9 h-9 place-items-center rounded-full hover:bg-ink/10"
            >
              <Search size={17} strokeWidth={1.6} />
            </Link>
            <Link
              href="/messages"
              aria-label="Messages"
              className="hidden sm:grid w-9 h-9 place-items-center rounded-full hover:bg-ink/10"
            >
              <MessageSquare size={17} strokeWidth={1.6} />
            </Link>
            <Link
              href="/dashboard"
              aria-label="Notifications"
              className="hidden sm:grid w-9 h-9 place-items-center rounded-full hover:bg-ink/10"
            >
              <Bell size={17} strokeWidth={1.6} />
            </Link>
            <Link href="/login" className="hidden sm:inline px-3 text-sm opacity-80 hover:opacity-100">
              Log in
            </Link>
            <Link href="/signup" className="btn btn-ink !py-2 !px-4 text-xs whitespace-nowrap">
              Join ArtCenter
            </Link>
            <button
              ref={menuButtonRef}
              type="button"
              onClick={() => setMobileOpen(true)}
              aria-label="Open menu"
              aria-expanded={mobileOpen}
              aria-controls="mobile-navigation"
              className="lg:hidden grid w-9 h-9 place-items-center"
            >
              <Menu size={20} strokeWidth={1.6} />
            </button>
          </div>
        </div>
      </header>

      {mobileOpen && (
        <div
          id="mobile-navigation"
          className="fixed inset-0 z-[80] bg-paper/95 backdrop-blur-xl p-6 flex flex-col lg:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Site navigation"
          onKeyDown={(event) => {
            if (event.key === "Escape") {
              closeMenu();
              return;
            }
            if (event.key !== "Tab") return;
            const focusable = event.currentTarget.querySelectorAll<HTMLElement>(
              'a[href], button:not([disabled]), [tabindex]:not([tabindex="-1"])',
            );
            const first = focusable[0];
            const last = focusable[focusable.length - 1];
            if (event.shiftKey && document.activeElement === first) {
              event.preventDefault();
              last?.focus();
            } else if (!event.shiftKey && document.activeElement === last) {
              event.preventDefault();
              first?.focus();
            }
          }}
        >
          <div className="flex justify-between items-center">
            <span className="font-display text-2xl tracking-[0.14em] uppercase">ArtCenter</span>
            <button
              ref={closeButtonRef}
              type="button"
              onClick={closeMenu}
              aria-label="Close menu"
              className="p-2"
            >
              <X size={26} />
            </button>
          </div>
          <nav className="mt-12 flex flex-col gap-4">
            {[...NAV_LINKS, { href: "/dashboard", label: "Dashboard" }, { href: "/login", label: "Log in" }].map(
              (item) => (
                <Link
                  key={item.href}
                  href={item.href}
                  onClick={closeMenu}
                  aria-current={pathname === item.href ? "page" : undefined}
                  className="font-display text-4xl italic"
                >
                  {item.label}
                </Link>
              ),
            )}
          </nav>
        </div>
      )}
    </>
  );
}
