"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { AlertCircle, CheckCircle2, Lock, ShieldCheck } from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type { UserProfile } from "@/types/api";

export function AccountProfilePanel() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [firstName, setFirstName] = useState("");
  const [lastName, setLastName] = useState("");
  const [bio, setBio] = useState("");
  const [isLoading, setIsLoading] = useState(true);
  const [authNeeded, setAuthNeeded] = useState(false);
  const [isSaving, setIsSaving] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    apiFetch<UserProfile>("/api/v1/auth/me")
      .then((data) => {
        if (!active) return;
        setProfile(data);
        setFirstName(data.firstName);
        setLastName(data.lastName);
        setBio(data.bio ?? "");
      })
      .catch((err: unknown) => {
        if (!active) return;
        if (err instanceof ApiClientError && err.status === 401) {
          setAuthNeeded(true);
        } else {
          setError(err instanceof ApiClientError ? err.message : "Unable to load account profile.");
        }
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  async function handleSave(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setNotice(null);
    setError(null);
    setIsSaving(true);
    try {
      const updated = await apiFetch<UserProfile>("/api/v1/users/me", {
        method: "PATCH",
        body: JSON.stringify({
          firstName: firstName.trim(),
          lastName: lastName.trim(),
          bio: bio.trim(),
        }),
      });
      setProfile(updated);
      setFirstName(updated.firstName);
      setLastName(updated.lastName);
      setBio(updated.bio ?? "");
      setNotice("Account profile updated.");
    } catch (err: unknown) {
      setError(err instanceof ApiClientError ? err.message : "Unable to update account profile.");
    } finally {
      setIsSaving(false);
    }
  }

  if (isLoading) {
    return <div className="glass rounded-3xl border rule p-8 h-56 animate-pulse" />;
  }

  if (authNeeded || !profile) {
    return (
      <div className="glass rounded-3xl border rule p-8 space-y-4">
        <div className="inline-flex items-center gap-2 text-accent label">
          <Lock className="w-4 h-4" aria-hidden="true" />
          Authentication required
        </div>
        <p className="opacity-75">Sign in to view and update your ArtCenter account profile.</p>
        <Link href="/login" className="btn btn-ink">
          Sign in
        </Link>
      </div>
    );
  }

  return (
    <form onSubmit={handleSave} className="glass glow-border rounded-3xl border rule p-7 md:p-9 space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="label text-accent">ART-120 · Account</p>
          <h2 className="font-display text-3xl md:text-4xl tracking-tight mt-1">
            Basic account profile
          </h2>
          <p className="text-sm opacity-75 mt-1">
            Your email, phone verification, and roles are read-only and managed through security
            workflows.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {profile.roles.map((role) => (
            <span key={role} className="pill border-accent/40 text-accent bg-accent/10">
              {role}
            </span>
          ))}
        </div>
      </div>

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

      <div className="grid gap-5 md:grid-cols-2">
        <label className="space-y-2 text-sm">
          <span className="label opacity-70">First name</span>
          <input
            type="text"
            required
            maxLength={100}
            value={firstName}
            onChange={(e) => setFirstName(e.target.value)}
            className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
          />
        </label>
        <label className="space-y-2 text-sm">
          <span className="label opacity-70">Last name</span>
          <input
            type="text"
            required
            maxLength={100}
            value={lastName}
            onChange={(e) => setLastName(e.target.value)}
            className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
          />
        </label>
      </div>

      <label className="block space-y-2 text-sm">
        <span className="label opacity-70">Short bio (max 500 chars)</span>
        <textarea
          rows={3}
          maxLength={500}
          value={bio}
          onChange={(e) => setBio(e.target.value)}
          className="w-full rounded-2xl border rule bg-transparent px-4 py-3 outline-none focus:border-accent"
        />
      </label>

      <div className="grid gap-4 md:grid-cols-2 pt-4 border-t rule text-sm">
        <div className="rounded-2xl border rule p-4 space-y-1">
          <p className="label opacity-60">Email</p>
          <p>{profile.email}</p>
          <p className="text-xs inline-flex items-center gap-1 opacity-75">
            <ShieldCheck className="w-3.5 h-3.5 text-emerald-300" aria-hidden="true" />
            {profile.emailVerified ? "Verified" : "Unverified"}
          </p>
        </div>
        <div className="rounded-2xl border rule p-4 space-y-1">
          <p className="label opacity-60">Phone</p>
          <p>{profile.phoneNumber ?? "Not provided"}</p>
          <p className="text-xs inline-flex items-center gap-1 opacity-75">
            <ShieldCheck className="w-3.5 h-3.5 text-emerald-300" aria-hidden="true" />
            {profile.phoneVerified ? "Verified" : "Unverified"}
          </p>
        </div>
      </div>

      <div className="flex justify-end">
        <button type="submit" disabled={isSaving} className="btn btn-ink">
          {isSaving ? "Saving…" : "Save account profile"}
        </button>
      </div>
    </form>
  );
}
