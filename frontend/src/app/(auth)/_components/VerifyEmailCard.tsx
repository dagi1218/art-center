"use client";

import { Mail, CheckCircle2 } from "lucide-react";
import { StatusBanner } from "@/components/ui";

interface VerifyEmailCardProps {
  email: string;
  onEmailChange: (value: string) => void;
  verified: boolean;
  isVerifying: boolean;
  isResending: boolean;
  error: string;
  success: string;
  onResend: () => void;
}

export function VerifyEmailCard({
  email,
  onEmailChange,
  verified,
  isVerifying,
  isResending,
  error,
  success,
  onResend,
}: VerifyEmailCardProps) {
  return (
    <section className="space-y-4">
      <div className="flex flex-col items-center text-center">
        <div className="w-14 h-14 rounded-full bg-accent/15 text-accent grid place-items-center shadow-[0_0_36px_rgb(var(--accent)/0.32)]">
          {verified ? <CheckCircle2 className="w-6 h-6" /> : <Mail className="w-6 h-6" />}
        </div>
        <h2 className="font-display text-3xl font-light mt-4">
          {verified ? (
            <>
              Email <em>verified</em>
            </>
          ) : (
            <>
              Check your <em>inbox</em>
            </>
          )}
        </h2>
        <p className="mt-1.5 text-xs opacity-70 max-w-xs">
          {verified
            ? "Your email address is confirmed."
            : "Open the verification link sent to your email address (check Mailpit on localhost:8025 in local dev)."}
        </p>
      </div>

      {isVerifying && <StatusBanner tone="info">Verifying your email link...</StatusBanner>}
      {success && <StatusBanner tone="success">{success}</StatusBanner>}
      {error && <StatusBanner tone="error">{error}</StatusBanner>}

      {!verified && (
        <div className="space-y-3">
          <div className="block text-sm">
            <label htmlFor="verify-email" className="opacity-70">
              Email address
            </label>
            <input
              id="verify-email"
              type="email"
              value={email}
              onChange={(e) => onEmailChange(e.target.value)}
              placeholder="you@example.com"
              autoComplete="email"
              className="field"
            />
          </div>
          <button
            type="button"
            onClick={onResend}
            disabled={isResending || !email.trim()}
            className="btn btn-line w-full justify-center !py-3 disabled:opacity-50"
          >
            {isResending ? "Sending..." : "Resend verification email"}
          </button>
        </div>
      )}
    </section>
  );
}
