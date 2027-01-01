import { z } from "zod";

export const E164_PHONE_REGEX = /^\+[1-9][0-9]{7,14}$/;

export const loginSchema = z.object({
  email: z.string().trim().email("Enter a valid email address."),
  password: z.string().min(1, "Password is required."),
});

export type LoginFormValues = z.infer<typeof loginSchema>;

export const signupSchema = z.object({
  firstName: z.string().trim().min(1, "First name is required.").max(100),
  lastName: z.string().trim().min(1, "Last name is required.").max(100),
  email: z.string().trim().email("Enter a valid email address.").max(255),
  countryCode: z.string().min(2),
  localPhone: z
    .string()
    .trim()
    .min(6, "Enter a valid mobile number.")
    .transform((v) => v.replace(/[\s\-()]/g, "")),
  password: z
    .string()
    .min(10, "Use at least 10 characters for your password.")
    .max(128),
  termsAccepted: z.boolean().refine((v) => v, {
    message: "Please confirm the terms and privacy notice.",
  }),
});

export type SignupFormValues = z.infer<typeof signupSchema>;

export const emailResendSchema = z.object({
  email: z.string().trim().email("Enter a valid email address."),
});

export const phoneSchema = z.object({
  phoneNumber: z
    .string()
    .trim()
    .regex(
      E164_PHONE_REGEX,
      "Use international format, for example +251912345678.",
    ),
});
