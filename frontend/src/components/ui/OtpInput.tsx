"use client";

import { useRef } from "react";

interface OtpInputProps {
  value: string;
  onChange: (next: string) => void;
  length?: number;
  disabled?: boolean;
  label?: string;
}

/**
 * Six-box segmented display-serif OTP code input matching Nocturne / Atelier `verify.html`.
 */
export function OtpInput({
  value,
  onChange,
  length = 6,
  disabled = false,
  label = "Six-digit verification code",
}: OtpInputProps) {
  const inputsRef = useRef<Array<HTMLInputElement | null>>([]);
  const digits = Array.from({ length }, (_, idx) => value[idx] ?? "");
  const isComplete = value.length === length;

  function setDigitAt(index: number, raw: string) {
    const cleaned = raw.replace(/\D/g, "");
    const nextChars = Array.from({ length }, (_, i) => value[i] ?? "");

    if (!cleaned) {
      nextChars[index] = "";
      onChange(nextChars.join(""));
      return;
    }

    if (cleaned.length > 1) {
      const sliced = cleaned.slice(0, length);
      onChange(sliced);
      inputsRef.current[Math.min(sliced.length, length - 1)]?.focus();
      return;
    }

    nextChars[index] = cleaned;
    onChange(nextChars.join("").slice(0, length));
    if (index < length - 1) {
      inputsRef.current[index + 1]?.focus();
    }
  }

  function handleKeyDown(index: number, e: React.KeyboardEvent<HTMLInputElement>) {
    if (e.key === "Backspace" && !digits[index] && index > 0) {
      inputsRef.current[index - 1]?.focus();
    } else if (e.key === "ArrowLeft" && index > 0) {
      e.preventDefault();
      inputsRef.current[index - 1]?.focus();
    } else if (e.key === "ArrowRight" && index < length - 1) {
      e.preventDefault();
      inputsRef.current[index + 1]?.focus();
    }
  }

  function handlePaste(e: React.ClipboardEvent<HTMLInputElement>) {
    const pasted = e.clipboardData.getData("text").replace(/\D/g, "").slice(0, length);
    if (!pasted) return;
    e.preventDefault();
    onChange(pasted);
    inputsRef.current[Math.min(pasted.length, length - 1)]?.focus();
  }

  return (
    <div
      className={`otp flex justify-center gap-2 ${isComplete ? "is-complete" : ""}`}
      role="group"
      aria-label={label}
    >
      {digits.map((digit, index) => (
        <input
          key={index}
          ref={(node) => {
            inputsRef.current[index] = node;
          }}
          type="text"
          inputMode="numeric"
          autoComplete={index === 0 ? "one-time-code" : "off"}
          maxLength={length}
          value={digit}
          disabled={disabled}
          aria-label={`Digit ${index + 1} of ${length}`}
          onChange={(e) => setDigitAt(index, e.target.value)}
          onKeyDown={(e) => handleKeyDown(index, e)}
          onPaste={handlePaste}
        />
      ))}
    </div>
  );
}
