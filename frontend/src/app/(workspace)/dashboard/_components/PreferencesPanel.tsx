"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, Lock, RotateCcw } from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  DiscoveryPreferencesResponse,
  NotificationPreferenceItem,
  NotificationPreferencesResponse,
} from "@/types/api";

function parseList(raw: string): string[] {
  return raw
    .split(",")
    .map((s) => s.trim())
    .filter((s) => s.length > 0);
}

export function PreferencesPanel() {
  const [notifPrefs, setNotifPrefs] = useState<NotificationPreferenceItem[]>([]);
  const [categoriesText, setCategoriesText] = useState("");
  const [mediumsText, setMediumsText] = useState("");
  const [isLoading, setIsLoading] = useState(true);
  const [authNeeded, setAuthNeeded] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    Promise.all([
      apiFetch<NotificationPreferencesResponse>("/api/v1/notifications/preferences"),
      apiFetch<DiscoveryPreferencesResponse>("/api/v1/discovery/preferences"),
    ])
      .then(([notif, disc]) => {
        if (!active) return;
        setNotifPrefs(notif.categories);
        setCategoriesText(disc.preferredCategories.join(", "));
        setMediumsText(disc.preferredMediums.join(", "));
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && err.status === 401) {
          setAuthNeeded(true);
        } else {
          setError(err instanceof ApiClientError ? err.message : "Unable to load preferences.");
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  function toggleNotif(category: string, field: "inAppEnabled" | "emailEnabled") {
    setNotifPrefs((prev) =>
      prev.map((item) =>
        item.category === category && !item.essential
          ? { ...item, [field]: !item[field] }
          : item
      )
    );
  }

  async function saveNotifPrefs() {
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      const updated = await apiFetch<NotificationPreferencesResponse>(
        "/api/v1/notifications/preferences",
        {
          method: "PATCH",
          body: JSON.stringify({
            categories: notifPrefs.map((c) => ({
              category: c.category,
              inAppEnabled: c.inAppEnabled,
              emailEnabled: c.emailEnabled,
            })),
          }),
        }
      );
      setNotifPrefs(updated.categories);
      setNotice("Notification channel preferences saved.");
    } catch (err: unknown) {
      setError(
        err instanceof ApiClientError ? err.message : "Unable to save notification preferences."
      );
    } finally {
      setBusy(false);
    }
  }

  async function saveDiscoveryPrefs(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      const updated = await apiFetch<DiscoveryPreferencesResponse>("/api/v1/discovery/preferences", {
        method: "PATCH",
        body: JSON.stringify({
          preferredCategories: parseList(categoriesText),
          preferredMediums: parseList(mediumsText),
        }),
      });
      setCategoriesText(updated.preferredCategories.join(", "));
      setMediumsText(updated.preferredMediums.join(", "));
      setNotice("Discovery recommendation preferences saved.");
    } catch (err: unknown) {
      setError(
        err instanceof ApiClientError ? err.message : "Unable to save discovery preferences."
      );
    } finally {
      setBusy(false);
    }
  }

  async function resetDiscoveryPrefs() {
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      const reset = await apiFetch<DiscoveryPreferencesResponse>("/api/v1/discovery/preferences", {
        method: "DELETE",
      });
      setCategoriesText(reset.preferredCategories.join(", "));
      setMediumsText(reset.preferredMediums.join(", "));
      setNotice("Discovery preferences reset to defaults.");
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to reset preferences.");
    } finally {
      setBusy(false);
    }
  }

  if (isLoading) {
    return <div className="glass rounded-3xl border rule p-8 h-60 animate-pulse" />;
  }

  if (authNeeded) {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-4">
        <div className="inline-flex items-center gap-2 text-accent label">
          <Lock className="w-4 h-4" aria-hidden="true" />
          Authentication required
        </div>
        <p className="opacity-75">Sign in to manage your notification and discovery preferences.</p>
        <Link href="/login" className="btn btn-ink">
          Sign in
        </Link>
      </div>
    );
  }

  return (
    <div className="space-y-8">
      {notice && (
        <div className="rounded-2xl border border-emerald-400/40 bg-emerald-500/15 text-emerald-200 px-4 py-3 text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0" aria-hidden="true" />
          {notice}
        </div>
      )}
      {error && (
        <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-4 py-3 text-sm flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
          {error}
        </div>
      )}

      <section className="glass rounded-3xl border rule p-7 md:p-9 space-y-5">
        <div>
          <p className="label text-accent">ART-94 · Channels</p>
          <h2 className="font-display text-3xl tracking-tight mt-1">Notification preferences</h2>
          <p className="text-sm opacity-75 mt-1">
            Essential security and transaction alerts remain enabled for account safety.
          </p>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b rule text-left label opacity-65">
                <th className="py-3 pr-4">Category</th>
                <th className="py-3 px-4">In-App</th>
                <th className="py-3 px-4">Email</th>
                <th className="py-3 pl-4">Rule</th>
              </tr>
            </thead>
            <tbody className="divide-y rule">
              {notifPrefs.map((item) => (
                <tr key={item.category}>
                  <td className="py-3.5 pr-4 font-medium">{item.category.replaceAll("_", " ")}</td>
                  <td className="py-3.5 px-4">
                    <input
                      type="checkbox"
                      checked={item.inAppEnabled}
                      disabled={item.essential}
                      onChange={() => toggleNotif(item.category, "inAppEnabled")}
                      className="w-4 h-4 accent-amber-400"
                    />
                  </td>
                  <td className="py-3.5 px-4">
                    <input
                      type="checkbox"
                      checked={item.emailEnabled}
                      disabled={item.essential}
                      onChange={() => toggleNotif(item.category, "emailEnabled")}
                      className="w-4 h-4 accent-amber-400"
                    />
                  </td>
                  <td className="py-3.5 pl-4 text-xs opacity-65">
                    {item.essential ? "Essential (locked)" : "Optional"}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="flex justify-end">
          <button type="button" disabled={busy} onClick={saveNotifPrefs} className="btn btn-ink">
            Save notification preferences
          </button>
        </div>
      </section>

      <form
        onSubmit={saveDiscoveryPrefs}
        className="glass rounded-3xl border rule p-7 md:p-9 space-y-5"
      >
        <div>
          <p className="label text-accent">ART-75 · Discovery</p>
          <h2 className="font-display text-3xl tracking-tight mt-1">Recommendation preferences</h2>
          <p className="text-sm opacity-75 mt-1">
            Comma-separated tastes that help personalize discovery suggestions.
          </p>
        </div>

        <div className="grid gap-5 md:grid-cols-2">
          <label className="space-y-2 text-sm">
            <span className="label opacity-70">Preferred categories</span>
            <input
              type="text"
              value={categoriesText}
              onChange={(e) => setCategoriesText(e.target.value)}
              placeholder="Painting, Sculpture, Photography"
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
          <label className="space-y-2 text-sm">
            <span className="label opacity-70">Preferred mediums</span>
            <input
              type="text"
              value={mediumsText}
              onChange={(e) => setMediumsText(e.target.value)}
              placeholder="Oil on Linen, Acrylic, Bronze"
              className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
            />
          </label>
        </div>

        <div className="flex flex-wrap justify-end gap-3">
          <button
            type="button"
            disabled={busy}
            onClick={resetDiscoveryPrefs}
            className="btn btn-line inline-flex items-center gap-1.5"
          >
            <RotateCcw className="w-4 h-4" aria-hidden="true" />
            Reset defaults
          </button>
          <button type="submit" disabled={busy} className="btn btn-ink">
            Save discovery preferences
          </button>
        </div>
      </form>
    </div>
  );
}
