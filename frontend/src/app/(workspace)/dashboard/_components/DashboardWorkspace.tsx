"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { apiFetch } from "@/lib/api/client";
import type { UserProfile } from "@/types/api";
import { AccountProfilePanel } from "./AccountProfilePanel";
import { AppealsAndReinstatementPanel } from "./AppealsAndReinstatementPanel";
import { ArtistApplicationReviewPanel } from "./ArtistApplicationReviewPanel";
import { ArtistArtworkManagementPanel } from "./ArtistArtworkManagementPanel";
import { ArtistInvitationsPanel } from "./ArtistInvitationsPanel";
import { ArtistProfileEditorPanel } from "./ArtistProfileEditorPanel";
import { CommissionsPanel } from "./CommissionsPanel";
import { GovernanceReviewPanel } from "./GovernanceReviewPanel";
import { InstitutionProfilesPanel } from "./InstitutionProfilesPanel";
import { ModerationQueuePanel } from "./ModerationQueuePanel";
import { NotificationInboxPanel } from "./NotificationInboxPanel";
import { PendingArtistWorkspacePanel } from "./PendingArtistWorkspacePanel";
import { PreferencesPanel } from "./PreferencesPanel";
import { PrivacyLifecyclePanel } from "./PrivacyLifecyclePanel";
import { TransactionsAndReviewsPanel } from "./TransactionsAndReviewsPanel";

type DashboardTab =
  | "account"
  | "pending-workspace"
  | "artist-profile"
  | "artworks"
  | "commissions"
  | "transactions"
  | "notifications"
  | "preferences"
  | "privacy"
  | "appeals"
  | "institutions"
  | "artist-reviews"
  | "governance"
  | "moderation"
  | "invitations";

interface TabDef {
  id: DashboardTab;
  label: string;
  requiresRole?: "ARTIST" | "ADMIN";
}

const ALL_TABS: TabDef[] = [
  { id: "account", label: "Account Profile" },
  { id: "commissions", label: "Commissions" },
  { id: "transactions", label: "Transactions & Reviews" },
  { id: "notifications", label: "Notifications" },
  { id: "preferences", label: "Preferences" },
  { id: "privacy", label: "Privacy & Account" },
  { id: "appeals", label: "Appeals & Reinstatement" },
  { id: "pending-workspace", label: "Pending Artist Workspace" },
  { id: "artworks", label: "Artwork Portfolio", requiresRole: "ARTIST" },
  { id: "artist-profile", label: "Artist Profile", requiresRole: "ARTIST" },
  { id: "institutions", label: "Institutional Profiles" },
  { id: "artist-reviews", label: "Artist Reviews", requiresRole: "ADMIN" },
  { id: "governance", label: "Governance", requiresRole: "ADMIN" },
  { id: "moderation", label: "Moderation Queue", requiresRole: "ADMIN" },
  { id: "invitations", label: "Onboarding Invitations", requiresRole: "ADMIN" },
];

export function DashboardWorkspace() {
  const [activeTab, setActiveTab] = useState<DashboardTab>("account");
  const [user, setUser] = useState<UserProfile | null>(null);

  useEffect(() => {
    let active = true;
    apiFetch<UserProfile>("/api/v1/auth/me")
      .then((profile) => {
        if (active) setUser(profile);
      })
      .catch(() => {
        // Keep default tabs visible so panels render clean sign-in prompts.
      });
    return () => {
      active = false;
    };
  }, []);

  const visibleTabs = user
    ? ALL_TABS.filter((tab) => !tab.requiresRole || user.roles.includes(tab.requiresRole))
    : ALL_TABS;

  const currentTab = visibleTabs.some((t) => t.id === activeTab) ? activeTab : "account";

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-10">
      <div className="flex flex-wrap items-end justify-between gap-6">
        <div>
          <p className="label text-accent">Workspace</p>
          <h1 className="font-display text-5xl md:text-7xl tracking-tight mt-2">
            Role-based dashboard
          </h1>
          <p className="mt-3 max-w-2xl opacity-75 text-lg leading-relaxed">
            Manage your account, commissions, notifications, preferences, artworks, and
            administrative queues within your authorized role boundary.
          </p>
        </div>
        <div className="flex flex-wrap gap-3">
          <Link href="/messages" className="btn btn-ink">
            Messages
          </Link>
          <Link href="/apply" className="btn btn-line">
            Apply
          </Link>
        </div>
      </div>

      <div
        className="flex flex-wrap gap-2 border-b rule pb-4"
        role="tablist"
        aria-label="Dashboard sections"
      >
        {visibleTabs.map((tab) => (
          <button
            key={tab.id}
            type="button"
            role="tab"
            aria-selected={currentTab === tab.id}
            onClick={() => setActiveTab(tab.id)}
            className={currentTab === tab.id ? "btn btn-ink" : "btn btn-line"}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {currentTab === "account" ? (
        <AccountProfilePanel />
      ) : currentTab === "pending-workspace" ? (
        <PendingArtistWorkspacePanel />
      ) : currentTab === "artworks" ? (
        <ArtistArtworkManagementPanel />
      ) : currentTab === "artist-profile" ? (
        <ArtistProfileEditorPanel />
      ) : currentTab === "commissions" ? (
        <CommissionsPanel />
      ) : currentTab === "transactions" ? (
        <TransactionsAndReviewsPanel />
      ) : currentTab === "preferences" ? (
        <PreferencesPanel />
      ) : currentTab === "privacy" ? (
        <PrivacyLifecyclePanel />
      ) : currentTab === "appeals" ? (
        <AppealsAndReinstatementPanel />
      ) : currentTab === "artist-reviews" ? (
        <ArtistApplicationReviewPanel />
      ) : currentTab === "governance" ? (
        <GovernanceReviewPanel />
      ) : currentTab === "moderation" ? (
        <ModerationQueuePanel />
      ) : currentTab === "institutions" ? (
        <InstitutionProfilesPanel />
      ) : currentTab === "notifications" ? (
        <NotificationInboxPanel />
      ) : (
        <ArtistInvitationsPanel />
      )}
    </main>
  );
}
