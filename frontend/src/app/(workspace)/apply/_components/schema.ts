import { z } from "zod";

export const DRAFT_STORAGE_KEY = "artcenter.apply.artistDraft.v1";

export const MEDIUM_OPTIONS = [
  "Painting",
  "Printmaking",
  "Iconography",
  "Sculpture",
  "Photography",
  "Digital",
  "Textile",
] as const;

export const applicationSchema = z.object({
  displayName: z
    .string()
    .trim()
    .min(2, "Display name must be at least 2 characters.")
    .max(120, "Display name must not exceed 120 characters."),
  location: z.string().trim().max(120, "Location must not exceed 120 characters.").optional(),
  primaryMedium: z.string().trim().min(2, "Primary discipline is required.").max(80),
  websiteUrl: z
    .string()
    .trim()
    .max(500, "Website URL must not exceed 500 characters.")
    .refine(
      (val) => !val || /^https?:\/\/.+/i.test(val),
      "Website URL must begin with http:// or https://.",
    )
    .optional(),
  statement: z
    .string()
    .trim()
    .min(30, "Artist statement must be at least 30 characters.")
    .max(2000, "Artist statement must not exceed 2,000 characters."),
  portfolioUrls: z
    .array(z.string())
    .min(1, "Add at least one portfolio URL or artwork sample link.")
    .max(10, "You can attach at most 10 portfolio links."),
  declarationsConfirmed: z.boolean().refine((v) => v === true, {
    message: "Please confirm both authenticity and marketplace declarations.",
  }),
});

export type ApplicationFormValues = z.infer<typeof applicationSchema>;

export const DEFAULT_APPLICATION_VALUES: ApplicationFormValues = {
  displayName: "",
  location: "Addis Ababa, Ethiopia",
  primaryMedium: "Painting",
  websiteUrl: "",
  statement: "",
  portfolioUrls: [],
  declarationsConfirmed: false,
};

export function readArtistDraft(): Partial<ApplicationFormValues> | null {
  if (typeof window === "undefined") return null;
  const saved = window.localStorage.getItem(DRAFT_STORAGE_KEY);
  if (!saved) return null;
  try {
    return JSON.parse(saved) as Partial<ApplicationFormValues>;
  } catch {
    return null;
  }
}

export function saveArtistDraft(values: ApplicationFormValues): void {
  if (typeof window === "undefined") return;
  window.localStorage.setItem(
    DRAFT_STORAGE_KEY,
    JSON.stringify({
      displayName: values.displayName,
      location: values.location,
      primaryMedium: values.primaryMedium,
      websiteUrl: values.websiteUrl,
      statement: values.statement,
      portfolioUrls: values.portfolioUrls,
    }),
  );
}

export function clearArtistDraft(): void {
  if (typeof window === "undefined") return;
  window.localStorage.removeItem(DRAFT_STORAGE_KEY);
}
