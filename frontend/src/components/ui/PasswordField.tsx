"use client";

import type { InputHTMLAttributes } from "react";
import { forwardRef, useState } from "react";

const STRENGTH_LABELS = ["Too short", "Fair", "Good", "Strong", "Excellent"] as const;

export function scorePasswordStrength(password: string): number {
  let score = 0;
  if (password.length >= 10) score += 1;
  if (/[A-Z]/.test(password) || /[-_!@#$%^&*]/.test(password)) score += 1;
  if (/\d/.test(password)) score += 1;
  if (password.length >= 14) score += 1;
  return score;
}

interface PasswordFieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, "type"> {
  label: string;
  labelAside?: React.ReactNode;
  error?: string;
  showStrength?: boolean;
  strengthValue?: string;
}

/**
 * Frosted `.field` password input with Show/Hide toggle and optional 4-bar Nocturne strength meter.
 */
export const PasswordField = forwardRef<HTMLInputElement, PasswordFieldProps>(
  function PasswordField(
    { label, labelAside, error, showStrength = false, strengthValue = "", id, className = "", ...props },
    ref,
  ) {
    const [visible, setVisible] = useState(false);
    const strength = showStrength ? scorePasswordStrength(strengthValue) : 0;

    return (
      <div className="block text-sm">
        <div className="flex items-center justify-between gap-2">
          <label htmlFor={id} className="opacity-70">
            {label}
          </label>
          {labelAside}
        </div>
        <div className="relative">
          <input
            ref={ref}
            id={id}
            type={visible ? "text" : "password"}
            className={`field pr-16 ${className}`}
            {...props}
          />
          <button
            type="button"
            onClick={() => setVisible((prev) => !prev)}
            className="absolute right-4 top-1/2 -translate-y-[38%] text-xs opacity-70 hover:text-accent transition"
            aria-label={visible ? "Hide password" : "Show password"}
          >
            {visible ? "Hide" : "Show"}
          </button>
        </div>
        {showStrength && (
          <div className="mt-2">
            <div className="grid grid-cols-4 gap-1.5" aria-hidden="true">
              {[0, 1, 2, 3].map((bar) => (
                <span
                  key={bar}
                  className={`h-1 rounded transition-colors duration-300 ${
                    bar < strength ? "bg-accent" : "bg-ink/15"
                  }`}
                />
              ))}
            </div>
            <span className="text-xs opacity-60 mt-1 block">
              {STRENGTH_LABELS[strength]}
            </span>
          </div>
        )}
        {error && (
          <p role="alert" className="mt-1.5 text-xs text-red-400">
            {error}
          </p>
        )}
      </div>
    );
  },
);
