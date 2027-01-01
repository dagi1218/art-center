"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQueryClient } from "@tanstack/react-query";
import { useForm, useWatch } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";

import { register as createAccount } from "@/lib/api/auth";
import { ApiClientError } from "@/lib/api/client";
import { MagneticButton } from "@/components/motion";
import { PasswordField, StatusBanner, StepProgress } from "@/components/ui";
import { E164_PHONE_REGEX, signupSchema, type SignupFormValues } from "./authSchema";

const COUNTRY_CODES = ["+251", "+254", "+255", "+44", "+1"] as const;
const INTENTS = ["Collect", "Show my art", "Curate", "Represent an institution"] as const;

export function SignupForm() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [serverError, setServerError] = useState("");
  const [selectedIntents, setSelectedIntents] = useState<string[]>(["Collect"]);

  const {
    register,
    control,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<SignupFormValues>({
    resolver: zodResolver(signupSchema),
    defaultValues: {
      firstName: "",
      lastName: "",
      email: "",
      countryCode: "+251",
      localPhone: "",
      password: "",
      termsAccepted: true,
    },
  });

  const passwordValue = useWatch({ control, name: "password" }) ?? "";

  function toggleIntent(intent: string) {
    setSelectedIntents((prev) =>
      prev.includes(intent) ? prev.filter((item) => item !== intent) : [...prev, intent],
    );
  }

  async function onSubmit(values: SignupFormValues) {
    setServerError("");
    const phoneNumber = `${values.countryCode}${values.localPhone.replace(/^0+/, "")}`;
    if (!E164_PHONE_REGEX.test(phoneNumber)) {
      setError("localPhone", {
        message: "Phone number must be valid international format (e.g. +251912345678).",
      });
      return;
    }

    try {
      const user = await createAccount({
        firstName: values.firstName,
        lastName: values.lastName,
        email: values.email,
        phoneNumber,
        password: values.password,
      });

      queryClient.setQueryData(["auth", "registration"], user);
      router.push("/verify");
    } catch (err) {
      setServerError(
        err instanceof ApiClientError
          ? err.message
          : "Something went wrong. Please try again.",
      );
    }
  }

  return (
    <div>
      <p className="label text-accent text-center">Step 1 of 3</p>
      <h1 className="font-display text-5xl font-light text-center mt-3">
        Request <em>entry</em>
      </h1>
      <StepProgress total={3} current={1} className="mt-6" />

      <form onSubmit={handleSubmit(onSubmit)} noValidate className="mt-7 space-y-4">
        <div className="grid grid-cols-2 gap-3">
          <div className="text-sm">
            <label htmlFor="signup-first" className="opacity-70">
              First name
            </label>
            <input
              id="signup-first"
              type="text"
              autoComplete="given-name"
              placeholder="Abebe"
              className="field"
              {...register("firstName")}
            />
            {errors.firstName && (
              <p role="alert" className="mt-1 text-xs text-red-400">
                {errors.firstName.message}
              </p>
            )}
          </div>
          <div className="text-sm">
            <label htmlFor="signup-last" className="opacity-70">
              Last name
            </label>
            <input
              id="signup-last"
              type="text"
              autoComplete="family-name"
              placeholder="Bikila"
              className="field"
              {...register("lastName")}
            />
            {errors.lastName && (
              <p role="alert" className="mt-1 text-xs text-red-400">
                {errors.lastName.message}
              </p>
            )}
          </div>
        </div>

        <div className="block text-sm">
          <label htmlFor="signup-email" className="opacity-70">
            Email
          </label>
          <input
            id="signup-email"
            type="email"
            autoComplete="email"
            placeholder="you@example.com"
            className="field"
            {...register("email")}
          />
          {errors.email && (
            <p role="alert" className="mt-1 text-xs text-red-400">
              {errors.email.message}
            </p>
          )}
        </div>

        <div className="block text-sm">
          <label htmlFor="signup-phone" className="opacity-70">
            Mobile
          </label>
          <div className="flex gap-2">
            <select
              aria-label="Country code"
              className="field !w-28 shrink-0"
              {...register("countryCode")}
            >
              {COUNTRY_CODES.map((code) => (
                <option key={code} value={code}>
                  {code}
                </option>
              ))}
            </select>
            <input
              id="signup-phone"
              type="tel"
              autoComplete="tel-national"
              placeholder="91 234 5678"
              className="field"
              {...register("localPhone")}
            />
          </div>
          {errors.localPhone && (
            <p role="alert" className="mt-1 text-xs text-red-400">
              {errors.localPhone.message}
            </p>
          )}
        </div>

        <PasswordField
          id="signup-password"
          label="Password"
          autoComplete="new-password"
          placeholder="Minimum 10 characters"
          showStrength
          strengthValue={passwordValue}
          error={errors.password?.message}
          {...register("password")}
        />

        <div>
          <p className="text-sm opacity-70 mb-2">I&apos;m here to</p>
          <div className="flex flex-wrap gap-2">
            {INTENTS.map((intent) => {
              const active = selectedIntents.includes(intent);
              return (
                <button
                  key={intent}
                  type="button"
                  onClick={() => toggleIntent(intent)}
                  aria-pressed={active}
                  className={`chip ${active ? "is-on" : ""}`}
                >
                  {intent}
                </button>
              );
            })}
          </div>
        </div>

        <label className="flex gap-3 text-xs opacity-80 cursor-pointer">
          <input
            type="checkbox"
            className="mt-0.5 accent-[rgb(var(--accent))]"
            {...register("termsAccepted")}
          />
          <span>
            I agree to the Terms and Privacy notice. Payments happen outside ArtCenter.
          </span>
        </label>
        {errors.termsAccepted && (
          <p role="alert" className="text-xs text-red-400">
            {errors.termsAccepted.message}
          </p>
        )}

        {serverError && <StatusBanner tone="error">{serverError}</StatusBanner>}

        <MagneticButton className="w-full" strength={0.12}>
          <button
            type="submit"
            disabled={isSubmitting}
            data-cursor="Join"
            className="btn btn-ink w-full justify-center !py-4 disabled:opacity-50"
          >
            {isSubmitting ? "Creating account..." : "Continue to verification"}
          </button>
        </MagneticButton>
      </form>

      <p className="mt-6 text-center text-sm opacity-70">
        Have an account?{" "}
        <Link href="/login" className="text-accent ulink">
          Sign in
        </Link>
      </p>
    </div>
  );
}
