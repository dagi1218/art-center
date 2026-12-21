"use client";

import { Smartphone, CheckCircle2 } from "lucide-react";
import { MagneticButton } from "@/components/motion";
import { OtpInput, StatusBanner } from "@/components/ui";

interface VerifyPhoneCardProps {
  phoneNumber: string;
  onPhoneChange: (value: string) => void;
  code: string;
  onCodeChange: (value: string) => void;
  verified: boolean;
  isSending: boolean;
  isVerifying: boolean;
  error: string;
  success: string;
  onSendCode: () => void;
  onSubmitCode: (e: React.FormEvent<HTMLFormElement>) => void;
}

export function VerifyPhoneCard({
  phoneNumber,
  onPhoneChange,
  code,
  onCodeChange,
  verified,
  isSending,
  isVerifying,
  error,
  success,
  onSendCode,
  onSubmitCode,
}: VerifyPhoneCardProps) {
  return (
    <section className="space-y-4">
      <div className="flex flex-col items-center text-center">
        <div className="w-14 h-14 rounded-full bg-accent/15 text-accent grid place-items-center shadow-[0_0_36px_rgb(var(--accent)/0.32)]">
          {verified ? (
            <CheckCircle2 className="w-6 h-6" />
          ) : (
            <Smartphone className="w-6 h-6" />
          )}
        </div>
        <h2 className="font-display text-3xl font-light mt-4">
          {verified ? (
            <>
              Phone <em>verified</em>
            </>
          ) : (
            <>
              Confirm your <em>mobile</em>
            </>
          )}
        </h2>
        <p className="mt-1.5 text-xs opacity-70 max-w-xs">
          {verified
            ? "Your phone number is confirmed."
            : "Enter the 6-digit SMS OTP code (printed in backend logs in local dev)."}
        </p>
      </div>

      {success && <StatusBanner tone="success">{success}</StatusBanner>}
      {error && <StatusBanner tone="error">{error}</StatusBanner>}

      {!verified && (
        <div className="space-y-4">
          <div className="block text-sm">
            <label htmlFor="verify-phone" className="opacity-70">
              Mobile number
            </label>
            <div className="flex gap-2 items-end">
              <input
                id="verify-phone"
                type="tel"
                value={phoneNumber}
                onChange={(e) => onPhoneChange(e.target.value)}
                placeholder="+251912345678"
                autoComplete="tel"
                className="field"
              />
              <button
                type="button"
                onClick={onSendCode}
                disabled={isSending || !phoneNumber.trim()}
                className="btn btn-line shrink-0 !py-3.5 !px-4 text-xs disabled:opacity-50"
              >
                {isSending ? "Sending..." : "Send code"}
              </button>
            </div>
          </div>

          <form onSubmit={onSubmitCode} className="space-y-4">
            <OtpInput
              value={code}
              onChange={onCodeChange}
              disabled={isVerifying}
              label="Six-digit SMS verification code"
            />
            <MagneticButton className="w-full" strength={0.12}>
              <button
                type="submit"
                disabled={isVerifying || code.length !== 6}
                data-cursor="Verify"
                className="btn btn-ink w-full justify-center !py-3.5 disabled:opacity-50"
              >
                {isVerifying ? "Verifying..." : "Verify phone number"}
              </button>
            </MagneticButton>
          </form>
        </div>
      )}
    </section>
  );
}
