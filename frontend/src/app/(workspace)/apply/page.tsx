import { ApplyWorkspace } from "./_components/ApplyWorkspace";

export default async function ApplyPage({
  searchParams,
}: {
  searchParams: Promise<{ invitation?: string | string[] }>;
}) {
  const resolved = await searchParams;
  const rawToken = Array.isArray(resolved.invitation)
    ? resolved.invitation[0]
    : resolved.invitation;

  return <ApplyWorkspace initialInvitationToken={rawToken?.trim() || undefined} />;
}
