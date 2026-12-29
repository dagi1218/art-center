"use client";

import Link from "next/link";
import { useState } from "react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import { StatusBanner } from "@/components/ui";

export function ResetPasswordForm({ initialToken }: { initialToken?: string }) {
  const [mode, setMode] = useState<"reset" | "forgot">(initialToken ? "reset" : "forgot");
  const [email, setEmail] = useState("");
  const [token, setToken] = useState(initialToken ?? "");
  const [newPassword, setNewPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState("");
  const [errorMsg, setErrorMsg] = useState("");

  async function handleForgot(e: React.FormEvent) {
    e.preventDefault();
    setErrorMsg("");
    setMessage("");
    setSubmitting(true);
    try {
      await apiFetch("/api/v1/auth/password/forgot", {
        method: "POST",
        body: JSON.stringify({ email: email.trim() }),
      });
      setMessage(
        "If an account exists for that email, a single-use password reset link has been sent.",
      );
    } catch (err) {
      setErrorMsg(
        err instanceof ApiClientError ? err.message : "Could not send password reset request.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  async function handleReset(e: React.FormEvent) {
    e.preventDefault();
    setErrorMsg("");
    setMessage("");
    if (newPassword.length < 10) {
      setErrorMsg("Password must contain at least 10 characters.");
      return;
    }
    setSubmitting(true);
    try {
      await apiFetch("/api/v1/auth/password/reset", {
        method: "POST",
        body: JSON.stringify({ token: token.trim(), newPassword }),
      });
      setMessage("Password updated and existing sessions revoked. You can now sign in.");
      setNewPassword("");
    } catch (err) {
      setErrorMsg(
        err instanceof ApiClientError ? err.message : "Invalid or expired reset token.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="text-center">
        <p className="label text-accent">Account Recovery</p>
        <h1 className="font-display text-5xl font-light mt-3">
          Reset <em>password</em>
        </h1>
      </div>

      <div className="flex gap-2 justify-center">
        <button
          type="button"
          onClick={() => {
            setMode("forgot");
            setMessage("");
            setErrorMsg("");
          }}
          className={`chip ${mode === "forgot" ? "is-on" : ""}`}
        >
          Request link
        </button>
        <button
          type="button"
          onClick={() => {
            setMode("reset");
            setMessage("");
            setErrorMsg("");
          }}
          className={`chip ${mode === "reset" ? "is-on" : ""}`}
        >
          Use token
        </button>
      </div>

      {message ? <StatusBanner tone="success">{message}</StatusBanner> : null}
      {errorMsg ? <StatusBanner tone="error">{errorMsg}</StatusBanner> : null}

      {mode === "forgot" ? (
        <form onSubmit={handleForgot} className="space-y-4">
          <label className="block space-y-2">
            <span className="label">Email address</span>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="you@example.com"
              className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
            />
          </label>
          <button type="submit" disabled={submitting} className="btn btn-ink w-full justify-center !py-3.5">
            {submitting ? "Sending..." : "Send reset link"}
          </button>
        </form>
      ) : (
        <form onSubmit={handleReset} className="space-y-4">
          <label className="block space-y-2">
            <span className="label">Reset token</span>
            <input
              type="text"
              required
              value={token}
              onChange={(e) => setToken(e.target.value)}
              placeholder="Paste token from email link"
              className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
            />
          </label>
          <label className="block space-y-2">
            <span className="label">New password (10+ characters)</span>
            <input
              type="password"
              required
              minLength={10}
              maxLength={128}
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder="Enter a strong new password"
              className="w-full bg-transparent border rule rounded-xl px-4 py-3 text-sm"
            />
          </label>
          <button type="submit" disabled={submitting} className="btn btn-ink w-full justify-center !py-3.5">
            {submitting ? "Updating..." : "Update password"}
          </button>
        </form>
      )}

      <div className="pt-2">
        <Link href="/login" className="btn btn-line w-full justify-center !py-3.5">
          Back to sign in
        </Link>
      </div>
    </div>
  );
}
