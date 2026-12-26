"use client";

import { QRCodeSVG } from "qrcode.react";
import Link from "next/link";
import { useMemo } from "react";
import {
  API_BASE,
  DEMO_BUSINESS_NAME,
  DEMO_COUNTER_ID,
  DEMO_QUEUE_ID,
} from "@/lib/config";

export default function AdminPage() {
  const joinUrl = useMemo(() => {
    if (typeof window === "undefined") return "";
    return `${window.location.origin}/join/${DEMO_QUEUE_ID}`;
  }, []);

  return (
    <main className="space-y-8">
      <Link href="/" className="text-sm text-brand-600 hover:underline">
        ← Home
      </Link>
      <header>
        <h1 className="text-2xl font-bold">Admin — demo setup</h1>
        <p className="text-slate-600">{DEMO_BUSINESS_NAME} (single-queue MVP)</p>
      </header>

      <section className="grid gap-6 md:grid-cols-2">
        <div className="rounded-2xl border bg-white p-6">
          <h2 className="font-semibold">Entrance QR</h2>
          <p className="mt-1 text-sm text-slate-600">Print or display for walk-in customers.</p>
          {joinUrl && (
            <div className="mt-4 flex flex-col items-center gap-3">
              <QRCodeSVG value={joinUrl} size={200} level="M" />
              <code className="break-all text-xs text-slate-500">{joinUrl}</code>
            </div>
          )}
        </div>

        <div className="rounded-2xl border bg-white p-6 text-sm">
          <h2 className="font-semibold">IDs (local seed)</h2>
          <dl className="mt-3 space-y-2">
            <Logic dt="Queue ID" dd={DEMO_QUEUE_ID} />
            <Logic dt="Counter ID" dd={DEMO_COUNTER_ID} />
            <Logic dt="API" dd={API_BASE} />
            <Logic dt="Staff login" dd="staff / staff-dev" />
          </dl>
          <p className="mt-4 text-slate-500">
            TV:{" "}
            <Link href={`/tv/${DEMO_QUEUE_ID}`} className="text-brand-600 underline">
              Open display
            </Link>
          </p>
        </div>
      </section>
    </main>
  );
}

function Logic({ dt, dd }: { dt: string; dd: string }) {
  return (
    <div>
      <dt className="text-slate-500">{dt}</dt>
      <dd className="font-mono text-xs">{dd}</dd>
    </div>
  );
}