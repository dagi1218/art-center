"use client";

import { useState, useSyncExternalStore } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";

import { login } from "@/lib/api/auth";
import { ApiClientError } from "@/lib/api/client";
import { MagneticButton } from "@/components/motion";
import { PasswordField, StatusBanner } from "@/components/ui";
import { loginSchema, type LoginFormValues } from "./authSchema";

export function LoginForm() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [serverError, setServerError] = useState("");

  const verifiedNotice = useSyncExternalStore(
    () => () => {},
    () => new URLSearchParams(window.location.search).get("verified") === "1",
    () => false,
  );

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: "", password: "" },
  });

  async function onSubmit(values: LoginFormValues) {
    setServerError("");
    try {
      const user = await login(values);
      queryClient.setQueryData(["auth", "me"], user);
      router.replace("/feed");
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
      <p className="label text-accent text-center">Welcome back</p>
      <h1 className="font-display text-5xl font-light text-center mt-3">
        Sign <em>in</em>
      </h1>

      {verifiedNotice && (
        <StatusBanner tone="success" className="mt-6">
          Your email and phone are verified. Sign in to continue.
        </StatusBanner>
      )}

      <form onSubmit={handleSubmit(onSubmit)} noValidate className="mt-7 space-y-4">
        <div className="block text-sm">
          <label htmlFor="login-email" className="opacity-70">
            Email
          </label>
          <input
            id="login-email"
            type="email"
            autoComplete="email"
            placeholder="you@example.com"
            className="field"
            {...register("email")}
          />
          {errors.email && (
            <p role="alert" className="mt-1.5 text-xs text-red-400">
              {errors.email.message}
            </p>
          )}
        </div>

        <PasswordField
          id="login-password"
          label="Password"
          autoComplete="current-password"
          placeholder="Enter your password"
          labelAside={
            <Link href="/reset-password" className="text-accent ulink text-xs">
              Forgot?
            </Link>
          }
          error={errors.password?.message}
          {...register("password")}
        />

        {serverError && <StatusBanner tone="error">{serverError}</StatusBanner>}

        <div className="pt-2">
          <MagneticButton className="w-full" strength={0.12}>
            <button
              type="submit"
              disabled={isSubmitting}
              data-cursor="Enter"
              className="btn btn-ink w-full justify-center !py-4 disabled:opacity-50"
            >
              {isSubmitting ? "Signing in..." : "Sign in"}
            </button>
          </MagneticButton>
        </div>
      </form>

      <div className="mt-6 flex items-center justify-between text-xs opacity-70">
        <Link href="/verify" className="ulink">
          Pending verification?
        </Link>
        <span>
          New here?{" "}
          <Link href="/signup" className="text-accent ulink">
            Request entry
          </Link>
        </span>
      </div>
    </div>
  );
}
