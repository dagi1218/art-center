"use client";

import { useCallback, useEffect, useState } from "react";
import type { FormEvent } from "react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  InstitutionRepresentative,
  InstitutionRepresentativeScope,
  InstitutionRepresentativeStatus,
} from "@/types/api";

const SCOPES: InstitutionRepresentativeScope[] = ["MANAGER", "CURATOR_DELEGATE", "VIEWER"];

function errorMessage(error: unknown, fallback: string): string {
  return error instanceof ApiClientError ? error.message : fallback;
}

function RepresentativeRow({
  representative,
  onSave,
  isSaving,
}: {
  representative: InstitutionRepresentative;
  onSave: (userId: string, scope: InstitutionRepresentativeScope, status: InstitutionRepresentativeStatus) => void;
  isSaving: boolean;
}) {
  const [scope, setScope] = useState(representative.permissionScope);
  const [status, setStatus] = useState(representative.status);

  return (
    <div className="grid gap-3 rounded-xl border rule p-3 sm:grid-cols-[minmax(0,1fr)_auto_auto_auto] sm:items-center">
      <div className="min-w-0">
        <p className="text-sm font-medium break-all">{representative.userId}</p>
        <p className="text-xs opacity-60">Assigned {new Date(representative.assignedAt).toLocaleDateString()}</p>
      </div>
      <label className="space-y-1 text-xs">
        <span className="block opacity-70">Permission</span>
        <select
          aria-label={`Permission for ${representative.userId}`}
          value={scope}
          onChange={(event) => setScope(event.target.value as InstitutionRepresentativeScope)}
          className="w-full rounded-lg border rule bg-transparent px-2 py-2"
        >
          {SCOPES.map((item) => <option key={item} value={item}>{item.replaceAll("_", " ")}</option>)}
        </select>
      </label>
      <label className="space-y-1 text-xs">
        <span className="block opacity-70">Status</span>
        <select
          aria-label={`Status for ${representative.userId}`}
          value={status}
          onChange={(event) => setStatus(event.target.value as InstitutionRepresentativeStatus)}
          className="w-full rounded-lg border rule bg-transparent px-2 py-2"
        >
          <option value="ACTIVE">Active</option>
          <option value="REVOKED">Revoked</option>
        </select>
      </label>
      <button
        type="button"
        disabled={isSaving || (representative.permissionScope === scope && representative.status === status)}
        onClick={() => onSave(representative.userId, scope, status)}
        className="btn btn-line text-xs"
      >
        {isSaving ? "Saving…" : "Save"}
      </button>
    </div>
  );
}

export function InstitutionRepresentativesManager({ institutionId }: { institutionId: string }) {
  const [representatives, setRepresentatives] = useState<InstitutionRepresentative[]>([]);
  const [userId, setUserId] = useState("");
  const [scope, setScope] = useState<InstitutionRepresentativeScope>("VIEWER");
  const [savingUserId, setSavingUserId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [loadedRequestKey, setLoadedRequestKey] = useState<string | null>(null);
  const requestKey = `${institutionId}:${reloadKey}`;
  const isLoading = loadedRequestKey !== requestKey;

  const reload = useCallback(() => setReloadKey((value) => value + 1), []);

  useEffect(() => {
    let active = true;
    apiFetch<InstitutionRepresentative[]>(`/api/v1/institutions/${encodeURIComponent(institutionId)}/representatives`)
      .then((data) => {
        if (active) {
          setRepresentatives(data);
          setError(null);
        }
      })
      .catch((requestError: unknown) => {
        if (active) {
          setError(errorMessage(requestError, "Could not load representative permissions."));
        }
      })
      .finally(() => {
        if (active) setLoadedRequestKey(requestKey);
      });

    return () => {
      active = false;
    };
  }, [institutionId, reloadKey, requestKey]);

  const saveRepresentative = async (
    targetUserId: string,
    permissionScope: InstitutionRepresentativeScope,
    status: InstitutionRepresentativeStatus,
  ): Promise<boolean> => {
    setSavingUserId(targetUserId);
    setError(null);
    setNotice(null);
    try {
      await apiFetch<InstitutionRepresentative>(
        `/api/v1/institutions/${encodeURIComponent(institutionId)}/representatives`,
        {
          method: "POST",
          body: JSON.stringify({ userId: targetUserId, permissionScope, status }),
        },
      );
      setNotice(status === "REVOKED" ? "Representative access revoked." : "Representative permission saved.");
      reload();
      return true;
    } catch (requestError) {
      setError(errorMessage(requestError, "Could not save representative permission."));
      return false;
    } finally {
      setSavingUserId(null);
    }
  };

  const addRepresentative = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const normalizedUserId = userId.trim();
    if (!normalizedUserId) return;
    if (await saveRepresentative(normalizedUserId, scope, "ACTIVE")) setUserId("");
  };

  return (
    <section className="border rule rounded-2xl p-4 space-y-4" aria-label="Representative permissions">
      <div>
        <p className="label text-accent">FR-GOV-005</p>
        <h5 className="font-display text-xl mt-1">Representatives &amp; permissions</h5>
        <p className="text-xs opacity-70 mt-1">Add a representative using their ArtCenter user ID. Managers can assign, adjust, or revoke institution access.</p>
      </div>

      {notice ? <p role="status" className="text-sm text-emerald-300">{notice}</p> : null}
      {error ? <p role="alert" className="text-sm text-red-300">{error}</p> : null}

      <form onSubmit={addRepresentative} className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_auto_auto]">
        <label className="sr-only" htmlFor={`representative-user-${institutionId}`}>Representative user ID</label>
        <input
          id={`representative-user-${institutionId}`}
          value={userId}
          onChange={(event) => setUserId(event.target.value)}
          placeholder="Representative user ID"
          className="min-w-0 rounded-xl border rule bg-transparent px-3 py-2.5 text-sm"
          required
        />
        <label className="sr-only" htmlFor={`representative-scope-${institutionId}`}>Permission scope</label>
        <select
          id={`representative-scope-${institutionId}`}
          value={scope}
          onChange={(event) => setScope(event.target.value as InstitutionRepresentativeScope)}
          className="rounded-xl border rule bg-transparent px-3 py-2.5 text-sm"
        >
          {SCOPES.map((item) => <option key={item} value={item}>{item.replaceAll("_", " ")}</option>)}
        </select>
        <button type="submit" disabled={!userId.trim() || savingUserId !== null} className="btn btn-ink justify-center">
          Add representative
        </button>
      </form>

      {isLoading ? (
        <p className="text-sm opacity-70">Loading representatives…</p>
      ) : representatives.length === 0 ? (
        <p className="text-sm opacity-70">No representatives have been assigned.</p>
      ) : (
        <div className="space-y-2">
          {representatives.map((representative) => (
            <RepresentativeRow
              key={`${representative.userId}:${representative.permissionScope}:${representative.status}`}
              representative={representative}
              onSave={saveRepresentative}
              isSaving={savingUserId === representative.userId}
            />
          ))}
        </div>
      )}
    </section>
  );
}
