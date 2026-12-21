"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQueryClient } from "@tanstack/react-query";

import {
  resendEmailVerification,
  sendSmsVerification,
  verifyEmail,
  verifySms,
} from "@/lib/api/auth";
import { ApiClientError } from "@/lib/api/client";
import type { UserProfile } from "@/types/api";
import { StepProgress } from "@/components/ui";
import { emailResendSchema, phoneSchema } from "./authSchema";
import { VerifyEmailCard } from "./VerifyEmailCard";
import { VerifyPhoneCard } from "./VerifyPhoneCard";

export function VerifyWorkspace() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const tokenAttemptedRef = useRef(false);

  const cachedUser = queryClient.getQueryData<UserProfile>(["auth", "registration"]);
  const [user, setUser] = useState<UserProfile | undefined>(cachedUser);
  const [email, setEmail] = useState(cachedUser?.email ?? "");
  const [phoneNumber, setPhoneNumber] = useState(cachedUser?.phoneNumber ?? "");
  const [code, setCode] = useState("");

  const [emailError, setEmailError] = useState("");
  const [emailSuccess, setEmailSuccess] = useState("");
  const [phoneError, setPhoneError] = useState("");
  const [phoneSuccess, setPhoneSuccess] = useState("");

  const [isVerifyingEmail, setIsVerifyingEmail] = useState(false);
  const [isResendingEmail, setIsResendingEmail] = useState(false);
  const [isSendingCode, setIsSendingCode] = useState(false);
  const [isVerifyingPhone, setIsVerifyingPhone] = useState(false);

  const emailVerified = user?.emailVerified ?? false;
  const phoneVerified = user?.phoneVerified ?? false;
  const currentStep = emailVerified ? 3 : 2;

  useEffect(() => {
    if (tokenAttemptedRef.current) return;
    const token = new URLSearchParams(window.location.search).get("token")?.trim();
    if (!token) return;

    tokenAttemptedRef.current = true;
    async function confirmEmailToken(verificationToken: string) {
      setEmailError("");
      setIsVerifyingEmail(true);
      try {
        const updated = await verifyEmail({ token: verificationToken });
        setUser(updated);
        queryClient.setQueryData(["auth", "registration"], updated);

        if (updated.emailVerified && updated.phoneVerified) {
          queryClient.removeQueries({ queryKey: ["auth", "registration"], exact: true });
          router.replace("/login?verified=1");
        } else {
          setEmailSuccess("Your email has been verified. Complete phone verification below.");
        }
      } catch (err) {
        setEmailError(
          err instanceof ApiClientError
            ? err.message
            : "Email verification failed. Request a fresh link below.",
        );
      } finally {
        setIsVerifyingEmail(false);
      }
    }

    confirmEmailToken(token);
  }, [queryClient, router]);

  async function handleResendEmail() {
    setEmailError("");
    setEmailSuccess("");
    const parsed = emailResendSchema.safeParse({ email });
    if (!parsed.success) {
      setEmailError(parsed.error.issues[0]?.message ?? "Enter a valid email address.");
      return;
    }

    setIsResendingEmail(true);
    try {
      await resendEmailVerification({ email: parsed.data.email });
      setEmailSuccess(
        "If an unverified account matches this email, a fresh link has been sent.",
      );
    } catch (err) {
      setEmailError(
        err instanceof ApiClientError
          ? err.message
          : "Unable to resend verification email. Please try again.",
      );
    } finally {
      setIsResendingEmail(false);
    }
  }

  async function handleSendCode() {
    setPhoneError("");
    setPhoneSuccess("");
    const parsed = phoneSchema.safeParse({ phoneNumber });
    if (!parsed.success) {
      setPhoneError(parsed.error.issues[0]?.message ?? "Enter a valid phone number.");
      return;
    }

    setIsSendingCode(true);
    try {
      await sendSmsVerification({ phoneNumber: parsed.data.phoneNumber });
      setPhoneSuccess("Verification code dispatched. Check backend logs in local dev.");
    } catch (err) {
      setPhoneError(
        err instanceof ApiClientError
          ? err.message
          : "Unable to send verification code. Please try again.",
      );
    } finally {
      setIsSendingCode(false);
    }
  }

  async function handleVerifyPhone(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setPhoneError("");
    setPhoneSuccess("");
    const parsed = phoneSchema.safeParse({ phoneNumber });
    if (!parsed.success) {
      setPhoneError(parsed.error.issues[0]?.message ?? "Enter a valid phone number.");
      return;
    }

    setIsVerifyingPhone(true);
    try {
      const updated = await verifySms({
        phoneNumber: parsed.data.phoneNumber,
        code,
      });
      setUser(updated);
      queryClient.setQueryData(["auth", "registration"], updated);

      if (updated.emailVerified && updated.phoneVerified) {
        queryClient.removeQueries({ queryKey: ["auth", "registration"], exact: true });
        router.replace("/login?verified=1");
      } else {
        setPhoneSuccess(
          "Your phone is verified. Complete email verification to activate your account.",
        );
      }
    } catch (err) {
      setPhoneError(
        err instanceof ApiClientError
          ? err.message
          : "Phone verification failed. Please check the code and try again.",
      );
    } finally {
      setIsVerifyingPhone(false);
    }
  }

  return (
    <div>
      <p className="label text-accent text-center">Step {currentStep} of 3</p>
      <StepProgress
        total={3}
        current={currentStep}
        labels={["✓ Account", emailVerified ? "✓ Email" : "Verify email", phoneVerified ? "✓ Phone" : "Verify phone"]}
        className="mt-5"
      />

      <div className="mt-7 space-y-7">
        <VerifyEmailCard
          email={email}
          onEmailChange={setEmail}
          verified={emailVerified}
          isVerifying={isVerifyingEmail}
          isResending={isResendingEmail}
          error={emailError}
          success={emailSuccess}
          onResend={handleResendEmail}
        />

        <div className="border-t rule" />

        <VerifyPhoneCard
          phoneNumber={phoneNumber}
          onPhoneChange={setPhoneNumber}
          code={code}
          onCodeChange={setCode}
          verified={phoneVerified}
          isSending={isSendingCode}
          isVerifying={isVerifyingPhone}
          error={phoneError}
          success={phoneSuccess}
          onSendCode={handleSendCode}
          onSubmitCode={handleVerifyPhone}
        />
      </div>

      <div className="mt-7 text-center">
        {emailVerified && phoneVerified ? (
          <Link href="/login?verified=1" className="btn btn-ink w-full justify-center !py-3.5">
            Log in to continue
          </Link>
        ) : (
          <p className="text-xs opacity-60">
            Complete both steps to activate your account.{" "}
            <Link href="/login" className="text-accent ulink">
              Back to sign in
            </Link>
          </p>
        )}
      </div>
    </div>
  );
}
