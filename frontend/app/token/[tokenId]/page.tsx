"use client";

import { QRCodeSVG } from "qrcode.react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { StatusBadge } from "@/components/StatusBadge";
import { cancelToken, getToken, type TokenView } from "@/lib/api";
import { TOKEN_SECRET_PREFIX } from "@/lib/config";

export default function TokenPage() {
  const { tokenId } = useParams<{ tokenId: string }>();
  const [token, setToken] = useState<TokenView | null>(null);
  const [error, setError] = useState<string | null>(null);

  const secret =
    typeof window !== "undefined"
      ? sessionStorage.getItem(TOKEN_SECRET_PREFIX + tokenId)
      : null;

  const refresh = useCallback(async () => {
    if (!secret) {
      setError("Missing access key — re-join from the entrance link.");
      return;
    }
    try {
      setToken(await getToken(tokenId, secret));
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load token");
    }
  }, [secret, tokenId]);

  useEffect(() => {
    refresh();
    const id = setInterval(refresh, 5000);
    return () => clearInterval(id);
  }, [refresh]);

  async function onCancel() {
    if (!secret || !confirm("Leave the queue?")) return;
    await cancelToken(tokenId, secret);
    sessionStorage.removeItem(TOKEN_SECRET_PREFIX + tokenId);
    setToken(null);
    setError("You left the queue.");
  }

  if (!secret && !error) {
    return <p className="text-slate-600">Loading…</p>;
  }

  return (
    <main className="mx-auto max-w-md space-y-6">
      <Link href="/" className="text-sm text-brand-600 hover:underline">
        ← Home
      </Link>

      {error && (
        <p className="rounded-xl bg-amber-50 px-4 py-3 text-sm text-amber-900">{error}</p>
      )}

      {token && (
        <>
          <div className="rounded-2xl border border-slate-200 bg-white p-6 text-center shadow-sm">
            <p className="text-sm uppercase tracking-wide text-slate-500">Your number</p>
            <p className="mt-1 text-5xl font-bold text-brand-900">{token.displayNumber}</p>
            <div className="mt-3 flex justify-center">
              <StatusBadge status={token.status} />
            </div>
            {token.status === "WAITING" && token.peopleAhead !== null && (
              <p className="mt-4 text-lg text-slate-700">
                <span className="font-semibold">{token.peopleAhead}</span> people ahead of you
              </p>
            )}
            {token.status === "CALLED" && (
              <p className="mt-4 text-lg font-medium text-emerald-800">
                Proceed to the counter now
              </p>
            )}
          </div>

          {token.activeClaim && (
            <div className="rounded-2xl border border-emerald-200 bg-emerald-50 p-6 text-center">
              <p className="font-semibold text-emerald-900">Show this at the counter</p>
              <div className="mt-4 flex justify-center">
                <QRCodeSVG
                  value={`${token.activeClaim.claimId}:${token.activeClaim.hmacTag}`}
                  size={180}
                  level="M"
                />
              </div>
              <p className="mt-3 text-xs text-emerald-800/80">
                Claim valid until{" "}
                {new Date(token.activeClaim.expiresAt).toLocaleTimeString()}
              </p>
            </div>
          )}

          {token.status === "WAITING" && (
            <button
              type="button"
              onClick={onCancel}
              className="w-full rounded-xl border border-slate-300 py-2 text-sm text-slate-600 hover:bg-slate-100"
            >
              Leave queue
            </button>
          )}
        </>
      )}
    </main>
  );
}
