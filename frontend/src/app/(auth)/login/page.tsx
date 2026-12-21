"use client";

import { useState, useSyncExternalStore } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useQueryClient } from "@tanstack/react-query";

import { login } from "@/lib/api/auth";
import { ApiClientError } from "@/lib/api/client";

export default function LoginPage() {
  const router = useRouter();
  const queryClient = useQueryClient();

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [isLoading, setIsLoading] = useState(false);

  const verifiedNotice = useSyncExternalStore(
    () => () => {},
    () => new URLSearchParams(window.location.search).get("verified") === "1",
    () => false,
  );

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();

    setError("");
    setIsLoading(true);

    try {
      const user = await login({ email, password });

      queryClient.setQueryData(["auth", "me"], user);

      router.replace("/feed");
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else {
        setError("Something went wrong. Please try again.");
      }
    } finally {
      setIsLoading(false);
    }
  }

  return (
    <div className="max-w-md w-full mx-auto">
      <p className="label text-accent">Welcome back</p>

      <h1 className="font-display text-5xl mt-3">
        Log <em>in</em>
      </h1>

      <p className="mt-3 text-sm opacity-70">
        New to ArtCenter?{" "}
        <Link href="/signup" className="ulink text-accent">
          Create an account
        </Link>
      </p>

      {verifiedNotice && (
        <p role="status" className="mt-6 text-sm text-green-600">
          Your email and phone are verified. Log in to continue.
        </p>
      )}

      <form onSubmit={handleSubmit} className="mt-8 space-y-4">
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
            required
            className="w-full mt-2"
          />
        </div>

        <div>
          <label htmlFor="password" className="label">
            Password
          </label>

          <input
            id="password"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="Enter your password"
            autoComplete="current-password"
            required
            className="w-full mt-2"
          />
        </div>

        {error && (
          <p role="alert" className="text-sm text-red-600">
            {error}
          </p>
        )}

        <div className="flex justify-end">
          <Link href="/reset-password" className="ulink text-accent text-sm">
            Forgot password?
          </Link>
        </div>

        <button
          type="submit"
          disabled={isLoading}
          className="btn btn-ink w-full disabled:opacity-50"
        >
          {isLoading ? "Logging in..." : "Log in"}
        </button>
      </form>

      <div className="mt-6 flex flex-wrap gap-3">
        <Link href="/verify" className="btn btn-line">
          Go to verification
        </Link>
      </div>

      <p className="mt-6 text-sm opacity-75">
        Authentication powered by ART-16 (Email &amp; password) and ART-23 (Google Sign-In).
      </p>
    </div>
  );
}
