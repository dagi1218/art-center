import { apiFetch } from "@/lib/api/client";
import type {
  EmailResendRequest,
  ForgotPasswordRequest,
  LoginRequest,
  RegisterRequest,
  ResetPasswordRequest,
  SmsSendRequest,
  SmsVerifyRequest,
  TokenRequest,
  UserProfile,
} from "@/types/api";

const AUTH_BASE = "/api/v1/auth";

export function register(request: RegisterRequest): Promise<UserProfile> {
  return apiFetch<UserProfile>(`${AUTH_BASE}/register`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function verifyEmail(request: TokenRequest): Promise<UserProfile> {
  return apiFetch<UserProfile>(`${AUTH_BASE}/verify-email`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function resendEmailVerification(request: EmailResendRequest): Promise<void> {
  return apiFetch<void>(`${AUTH_BASE}/verify-email/resend`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function sendSmsVerification(request: SmsSendRequest): Promise<void> {
  return apiFetch<void>(`${AUTH_BASE}/sms/send`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function verifySms(request: SmsVerifyRequest): Promise<UserProfile> {
  return apiFetch<UserProfile>(`${AUTH_BASE}/sms/verify`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function login(request: LoginRequest): Promise<UserProfile> {
  return apiFetch<UserProfile>(`${AUTH_BASE}/login`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function refreshSession(): Promise<UserProfile> {
  return apiFetch<UserProfile>(`${AUTH_BASE}/refresh`, {
    method: "POST",
  });
}

export function logout(): Promise<void> {
  return apiFetch<void>(`${AUTH_BASE}/logout`, {
    method: "POST",
  });
}

export function getCurrentUser(): Promise<UserProfile> {
  return apiFetch<UserProfile>(`${AUTH_BASE}/me`);
}

export function forgotPassword(request: ForgotPasswordRequest): Promise<void> {
  return apiFetch<void>(`${AUTH_BASE}/password/forgot`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}

export function resetPassword(request: ResetPasswordRequest): Promise<void> {
  return apiFetch<void>(`${AUTH_BASE}/password/reset`, {
    method: "POST",
    body: JSON.stringify(request),
  });
}
