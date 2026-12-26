"use client";

import Link from "next/link";
import { FormEvent, useCallback, useEffect, useState } from "react";
import { StatusBadge } from "@/components/StatusBadge";
import {
  callNext,
  getBoard,
  servedToken,
  staffAuthHeader,
  verifyToken,
  type QueueBoard,
} from "@/lib/api";
import {
  DEMO_COUNTER_ID,
  DEMO_QUEUE_ID,
  STAFF_STORAGE_KEY,
  streamUrl,
} from "@/lib/config";

export default function StaffPage() {
  const [user, setUser] = useState("staff");
  const [pass, setPass] = useState("staff-dev");
  const [auth, setAuth] = useState<string | null>(null);
  const [board, setBoard] = useState<QueueBoard | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const saved = sessionStorage.getItem(STAFF_STORAGE_KEY);
    if (saved) {
      setAuth(saved);
    }
  }, []);

  const refresh = useCallback(async () => {
    if (!auth) return;
    try {
      setBoard(await getBoard(DEMO_QUEUE_ID, auth));
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Board load failed");
    }
  }, [auth]);

  useEffect(() => {
    refresh();
    const t = setInterval(refresh, 4000);
    return () => clearInterval(t);
  }, [refresh]);

  useEffect(() => {
    if (!auth) return;
    const es = new EventSource(streamUrl(DEMO_QUEUE_ID));
    es.addEventListener("board", (ev) => {
      try {
        setBoard(JSON.parse(ev.data));
      } catch {
        /* ignore */
      }
    });
    return () => es.close();
  }, [auth]);

  function login(e: FormEvent) {
    e.preventDefault();
    const h = staffAuthHeader(user, pass);
    sessionStorage.setItem(STAFF_STORAGE_KEY, h);
    setAuth(h);
  }

  function logout() {
    sessionStorage.removeItem(STAFF_STORAGE_KEY);
    setAuth(null);
    setBoard(null);
  }

  async function onCallNext() {
    if (!auth) return;
    setMessage(null);
    try {
      const res = await callNext(DEMO_QUEUE_ID, DEMO_COUNTER_ID, auth);
      setMessage(`Called ${res.displayNumber}`);
      refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Call failed");
    }
  }

  async function onVerify(tokenId: string) {
    if (!auth) return;
    await verifyToken(tokenId, auth);
    refresh();
  }

  async function onServed(tokenId: string) {
    if (!auth) return;
    await servedToken(tokenId, auth);
    refresh();
  }

  if (!auth) {
    return (
      <main className="mx-auto max-w-sm space-y-4">
        <Link href="/" className="text-sm text-brand-600 hover:underline">
          ← Home
        </Link>
        <h1 className="text-2xl font-bold">Staff login</h1>
        <form onSubmit={login} className="space-y-3 rounded-2xl border bg-white p-6">
          <input
            className="w-full rounded-lg border px-3 py-2"
            value={user}
            onChange={(e) => setUser(e.target.value)}
            placeholder="Username"
          />
          <input
            type="password"
            className="w-full rounded-lg border px-3 py-2"
            value={pass}
            onChange={(e) => setPass(e.target.value)}
            placeholder="Password"
          />
          <button
            type="submit"
            className="w-full rounded-xl bg-brand-600 py-2 font-semibold text-white"
          >
            Sign in
          </button>
        </form>
      </main>
    );
  }

  return (
    <main className="space-y-6">
      <p className="flex items-center justify-between">
        <Link href="/" className="text-sm text-brand-600 hover:underline">
          ← Home
        </Link>
        <button type="button" onClick={logout} className="text-sm text-slate-500">
          Log out
        </button>
      </p>
      <header className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold">Staff board</h1>
          <p className="text-sm text-slate-600">
            Queue {board?.queueStatus ?? "…"} · v{board?.queueVersion ?? 0}
          </p>
        </div>
        <button
          type="button"
          onClick={onCallNext}
          className="rounded-xl bg-emerald-600 px-6 py-3 text-lg font-bold text-white shadow hover:bg-emerald-700"
        >
          Call next → Counter 1
        </button>
      </header>

      {message && <p className="rounded-lg bg-emerald-50 px-3 py-2 text-emerald-900">{message}</p>}
      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-red-800">{error}</p>}

      <section className="grid gap-6 md:grid-cols-2">
        <BoardColumn title="Waiting" tokens={board?.waiting ?? []} />
        <BoardColumn
          title="Called"
          tokens={board?.called ?? []}
          onVerify={onVerify}
          onServed={onServed}
        />
      </section>
    </main>
  );
}

function BoardColumn({
  title,
  tokens,
  onVerify,
  onServed,
}: {
  title: string;
  tokens: QueueBoard["waiting"];
  onVerify?: (id: string) => void;
  onServed?: (id: string) => void;
}) {
  return (
    <div className="rounded-2xl border bg-white p-4 shadow-sm">
      <h2 className="mb-3 font-semibold text-slate-800">
        {title} ({tokens.length})
      </h2>
      <ul className="space-y-2">
        {tokens.length === 0 && (
          <li className="text-sm text-slate-400">No one here</li>
        )}
        {tokens.map((t) => (
          <li
            key={t.tokenId}
            className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2"
          >
            <span className="text-lg font-bold">{t.displayNumber}</span>
            <StatusBadge status={t.status} />
            {onVerify && onServed && (
              <span className="flex gap-2 text-xs">
                <button
                  type="button"
                  className="rounded bg-white px-2 py-1 shadow"
                  onClick={() => onVerify(t.tokenId)}
                >
                  Verify
                </button>
                <button
                  type="button"
                  className="rounded bg-brand-600 px-2 py-1 text-white"
                  onClick={() => onServed(t.tokenId)}
                >
                  Served
                </button>
              </span>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}