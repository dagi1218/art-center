import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";

const appDir = path.resolve(import.meta.dirname, "..", "src", "app");

const requiredRoutes = [
  "(public)/page.tsx",
  "(public)/explore/page.tsx",
  "(public)/auctions/page.tsx",
  "(public)/auctions/[id]/page.tsx",
  "(public)/exhibitions/page.tsx",
  "(public)/exhibitions/[id]/page.tsx",
  "(public)/artists/[id]/page.tsx",
  "(public)/curators/[id]/page.tsx",
  "(auth)/login/page.tsx",
  "(auth)/signup/page.tsx",
  "(auth)/reset-password/page.tsx",
  "(workspace)/dashboard/page.tsx",
  "(workspace)/feed/page.tsx",
  "(workspace)/messages/page.tsx",
  "(workspace)/studio/page.tsx",
];

test("all required Next.js App Router pages exist", () => {
  for (const rel of requiredRoutes) {
    assert.equal(fs.existsSync(path.join(appDir, rel)), true, `Missing route: ${rel}`);
  }
});

test("no PageScaffold stub placeholders remain in implemented pages", () => {
  for (const rel of requiredRoutes) {
    const content = fs.readFileSync(path.join(appDir, rel), "utf8");
    assert.equal(
      content.includes("PageScaffold"),
      false,
      `Route still uses PageScaffold stub: ${rel}`,
    );
    assert.equal(
      content.includes("will be wired in Sprint 2"),
      false,
      `Route still contains stale Sprint 2 notice: ${rel}`,
    );
  }
});
