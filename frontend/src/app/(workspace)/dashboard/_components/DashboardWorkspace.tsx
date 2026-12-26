"use client";

import Link from "next/link";
import { useState } from "react";
import { ArtistApplicationReviewPanel } from "./ArtistApplicationReviewPanel";
import { ArtistArtworkManagementPanel } from "./ArtistArtworkManagementPanel";
import { ArtistInvitationsPanel } from "./ArtistInvitationsPanel";
import { ArtistProfileEditorPanel } from "./ArtistProfileEditorPanel";
import { InstitutionProfilesPanel } from "./InstitutionProfilesPanel";
import { NotificationInboxPanel } from "./NotificationInboxPanel";
import { PendingArtistWorkspacePanel } from "./PendingArtistWorkspacePanel";

type DashboardTab =
  | "pending-workspace"
  | "artist-profile"
  | "artworks"
  | "artist-reviews"
  | "institutions"
  | "notifications"
  | "invitations";

export function DashboardWorkspace() {
  const [activeTab, setActiveTab] = useState<DashboardTab>("pending-workspace");

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <div className="flex flex-wrap items-end justify-between gap-6">
        <div>
          <p className="label text-accent">Workspace</p>
          <h1 className="font-display text-5xl md:text-7xl tracking-tight mt-2">
            Role-based dashboard
          </h1>
          <p className="mt-3 max-w-2xl opacity-75 text-lg leading-relaxed">
            Manage pending artist staging drafts, applicant dossier updates, and onboarding
            invitations within your authorized role boundary.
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

      <div className="flex flex-wrap gap-2 border-b rule pb-4" role="tablist" aria-label="Dashboard sections">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "artworks"}
          onClick={() => setActiveTab("artworks")}
          className={activeTab === "artworks" ? "btn btn-ink" : "btn btn-line"}
        >
          Artwork portfolio
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "pending-workspace"}
          onClick={() => setActiveTab("pending-workspace")}
          className={activeTab === "pending-workspace" ? "btn btn-ink" : "btn btn-line"}
        >
          Pending Artist Workspace
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "artist-profile"}
          onClick={() => setActiveTab("artist-profile")}
          className={activeTab === "artist-profile" ? "btn btn-ink" : "btn btn-line"}
        >
          Artist Profile
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "artist-reviews"}
          onClick={() => setActiveTab("artist-reviews")}
          className={activeTab === "artist-reviews" ? "btn btn-ink" : "btn btn-line"}
        >
          Artist Reviews
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "institutions"}
          onClick={() => setActiveTab("institutions")}
          className={activeTab === "institutions" ? "btn btn-ink" : "btn btn-line"}
        >
          Institutional Profiles
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "notifications"}
          onClick={() => setActiveTab("notifications")}
          className={activeTab === "notifications" ? "btn btn-ink" : "btn btn-line"}
        >
          Notification Inbox
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === "invitations"}
          onClick={() => setActiveTab("invitations")}
          className={activeTab === "invitations" ? "btn btn-ink" : "btn btn-line"}
        >
          Onboarding Invitations
        </button>
      </div>

      {activeTab === "pending-workspace" ? (
        <PendingArtistWorkspacePanel />
      ) : activeTab === "artworks" ? (
        <ArtistArtworkManagementPanel />
      ) : activeTab === "artist-profile" ? (
        <ArtistProfileEditorPanel />
      ) : activeTab === "artist-reviews" ? (
        <ArtistApplicationReviewPanel />
      ) : activeTab === "institutions" ? (
        <InstitutionProfilesPanel />
      ) : activeTab === "notifications" ? (
        <NotificationInboxPanel />
      ) : (
        <ArtistInvitationsPanel />
      )}
    </main>
  );
}
