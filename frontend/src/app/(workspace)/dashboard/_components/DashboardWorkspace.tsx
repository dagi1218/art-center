"use client";

import Link from "next/link";
import { ArtistInvitationsPanel } from "./ArtistInvitationsPanel";

export function DashboardWorkspace() {
  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <div className="flex flex-wrap items-end justify-between gap-6">
        <div>
          <p className="label text-accent">Workspace</p>
          <h1 className="font-display text-5xl md:text-7xl tracking-tight mt-2">
            Role-based dashboard
          </h1>
          <p className="mt-3 max-w-2xl opacity-75 text-lg leading-relaxed">
            Manage onboarding invitations, artist authorization status, studio drafts, and upcoming
            workspace modules.
          </p>
        </div>
        <div className="flex flex-wrap gap-3">
          <Link href="/apply" className="btn btn-ink">
            Artist application
          </Link>
          <Link href="/studio" className="btn btn-line">
            Studio
          </Link>
        </div>
      </div>

      <ArtistInvitationsPanel />
    </main>
  );
}
