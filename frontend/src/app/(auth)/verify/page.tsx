"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQueryClient } from "@tanstack/react-query";

import {
  verifyEmail,
  resendEmailVerification,
  sendSmsVerification,
  verifySms,
} from "@/lib/api/auth";

import { ApiClientError } from "@/lib/api/client";
import type { UserProfile } from "@/types/api";

export default function VerifyPage() {
  const router = useRouter();
  const queryClient = useQueryClient();

  const emailTokenAttempted = useRef(false);

  const registeredUser = queryClient.getQueryData<UserProfile>(["auth", "registration"]);

  const [user, setUser] = useState<UserProfile | undefined>(registeredUser);

  const [email, setEmail] = useState(registeredUser?.email ?? "");
  const [phoneNumber, setPhoneNumber] = useState(registeredUser?.phoneNumber ?? "");

  const [code, setCode] = useState("");

  const [emailError, setEmailError] = useState("");
  const [phoneError, setPhoneError] = useState("");

  const [emailSuccess, setEmailSuccess] = useState("");
  const [phoneSuccess, setPhoneSuccess] = useState("");

  const [isVerifyingEmail, setIsVerifyingEmail] = useState(false);
  const [isResendingEmail, setIsResendingEmail] = useState(false);
  const [isSendingCode, setIsSendingCode] = useState(false);
  const [isVerifyingPhone, setIsVerifyingPhone] = useState(false);

  const emailVerified = user?.emailVerified ?? false;
  const phoneVerified = user?.phoneVerified ?? false;

  // Verify email automatically when the user opens
  // the verification link containing the token.
  useEffect(() => {
    if (emailTokenAttempted.current) return;

    const searchParams = new URLSearchParams(window.location.search);
    const token = searchParams.get("token");

    if (!token || !token.trim()) return;

    emailTokenAttempted.current = true;

    const verificationToken: string = token;

    async function handleEmailVerification() {
      setEmailError("");
      setIsVerifyingEmail(true);

      try {
        const updatedUser = await verifyEmail({
          token: verificationToken,
        });

        setUser(updatedUser);

        queryClient.setQueryData(["auth", "registration"], updatedUser);

        if (updatedUser.emailVerified && updatedUser.phoneVerified) {
          queryClient.removeQueries({
            queryKey: ["auth", "registration"],
            exact: true,
          });

          router.replace("/login?verified=1");
        } else {
          setEmailSuccess("Your email has been verified successfully.");
        }
      } catch (err) {
        if (err instanceof ApiClientError) {
          setEmailError(err.message);
        } else {
          setEmailError("Email verification failed. Please try again.");
        }
      } finally {
        setIsVerifyingEmail(false);
      }
    }

    handleEmailVerification();
  }, [queryClient, router]);
  async function handleResendEmail() {
    setEmailError("");
    setEmailSuccess("");
    setIsResendingEmail(true);

    try {
      await resendEmailVerification({ email });
      setEmailSuccess("If an unverified account matches this email, a fresh link has been sent.");
    } catch (err) {
      if (err instanceof ApiClientError) {
        setEmailError(err.message);
      } else {
        setEmailError("Unable to resend verification email. Please try again.");
      }
    } finally {
      setIsResendingEmail(false);
    }
  }

  async function handleSendCode() {
    setPhoneError("");
    setPhoneSuccess("");
    setIsSendingCode(true);

    try {
      await sendSmsVerification({ phoneNumber });

      setPhoneSuccess("Verification code sent successfully.");
    } catch (err) {
      if (err instanceof ApiClientError) {
        setPhoneError(err.message);
      } else {
        setPhoneError("Unable to send verification code. Please try again.");
      }
    } finally {
      setIsSendingCode(false);
    }
  }

  async function handleVerifyPhone(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();

    setPhoneError("");
    setPhoneSuccess("");
    setIsVerifyingPhone(true);

    try {
      const updatedUser = await verifySms({
        phoneNumber,
        code,
      });

      setUser(updatedUser);

      queryClient.setQueryData(["auth", "registration"], updatedUser);

      if (updatedUser.emailVerified && updatedUser.phoneVerified) {
        queryClient.removeQueries({
          queryKey: ["auth", "registration"],
          exact: true,
        });

        router.replace("/login?verified=1");
      } else {
        setPhoneSuccess(
          "Your phone number has been verified successfully. Complete email verification to activate your account.",
        );
      }
    } catch (err) {
      if (err instanceof ApiClientError) {
        setPhoneError(err.message);
      } else {
        setPhoneError("Phone verification failed. Please try again.");
      }
    } finally {
      setIsVerifyingPhone(false);
    }
  }

  return (
    <div className="max-w-md w-full mx-auto">
      <p className="label text-accent">Steps 2 &amp; 3 · Verify email &amp; phone</p>

      <h1 className="font-display text-5xl mt-3">
        Two quick <em>codes</em>
      </h1>

      <p className="mt-4 text-sm opacity-75 leading-relaxed">
        Account activation requires both <strong>Email Verification (ART-14)</strong> and{" "}
        <strong>Phone SMS OTP Verification (ART-15)</strong>.
      </p>

      {/* Email verification */}

      <section className="mt-8 space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="font-display text-2xl">Email verification</h2>

          <span className="text-xs">{emailVerified ? "Verified ✓" : "Pending"}</span>
        </div>

        <p className="text-sm opacity-75">
          Open the verification link sent to your registered email address.
        </p>

        {user?.email && (
          <p className="text-sm opacity-75">
            Email: <strong>{user.email}</strong>
          </p>
        )}

        {isVerifyingEmail && (
          <p role="status" className="text-sm opacity-70">
            Verifying your email...
          </p>
        )}

        {emailSuccess && (
          <p role="status" className="text-sm text-green-600">
            {emailSuccess}
          </p>
        )}

        {emailError && (
          <p role="alert" className="text-sm text-red-600">
            {emailError}
          </p>
        )}

        {!emailVerified && (
          <div className="space-y-3">
            <div>
              <label htmlFor="email" className="label">
                Email address
              </label>

              <input
                id="email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@example.com"
                autoComplete="email"
                className="w-full mt-2"
              />
            </div>

            <button
              type="button"
              onClick={handleResendEmail}
              disabled={isResendingEmail || !email.trim()}
              className="btn btn-line disabled:opacity-50"
            >
              {isResendingEmail ? "Sending..." : "Resend verification email"}
            </button>
          </div>
        )}

        {emailVerified && <p className="text-sm text-green-600">Your email address is verified.</p>}
      </section>

      <div className="border-t my-8" />

      {/* Phone verification */}

      <section className="space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="font-display text-2xl">Phone verification</h2>

          <span className="text-xs">{phoneVerified ? "Verified ✓" : "Pending"}</span>
        </div>

        <div>
          <label htmlFor="phoneNumber" className="label">
            Mobile number
          </label>

          <input
            id="phoneNumber"
            type="tel"
            value={phoneNumber}
            onChange={(e) => setPhoneNumber(e.target.value)}
            placeholder="+251912345678"
            pattern="^\+[1-9][0-9]{7,14}$"
            autoComplete="tel"
            required
            disabled={phoneVerified}
            className="w-full mt-2"
          />
        </div>

        {!phoneVerified && (
          <>
            <button
              type="button"
              onClick={handleSendCode}
              disabled={isSendingCode || !phoneNumber}
              className="btn btn-line disabled:opacity-50"
            >
              {isSendingCode ? "Sending..." : "Send SMS code"}
            </button>

            <form onSubmit={handleVerifyPhone} className="space-y-4">
              <div>
                <label htmlFor="code" className="label">
                  Six-digit verification code
                </label>

                <input
                  id="code"
                  type="text"
                  inputMode="numeric"
                  pattern="[0-9]{6}"
                  maxLength={6}
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  placeholder="000000"
                  autoComplete="one-time-code"
                  required
                  className="w-full mt-2"
                />
              </div>

              {phoneError && (
                <p role="alert" className="text-sm text-red-600">
                  {phoneError}
                </p>
              )}

              {phoneSuccess && (
                <p role="status" className="text-sm text-green-600">
                  {phoneSuccess}
                </p>
              )}

              <button
                type="submit"
                disabled={isVerifyingPhone || code.length !== 6}
                className="btn btn-ink w-full disabled:opacity-50"
              >
                {isVerifyingPhone ? "Verifying..." : "Verify phone number"}
              </button>
            </form>
          </>
        )}

        {phoneVerified && <p className="text-sm text-green-600">Your phone number is verified.</p>}
      </section>

      {/* Navigation */}

      <div className="mt-8 flex flex-wrap gap-3">
        {emailVerified && phoneVerified ? (
          <Link href="/login?verified=1" className="btn btn-ink">
            Log in to continue
          </Link>
        ) : (
          <p className="text-sm opacity-70">
            Complete both verification steps to activate your account.
          </p>
        )}
      </div>
    </div>
  );
}
