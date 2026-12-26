"use client";

import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { FormEvent, useState } from "react";
import { enroll } from "@/lib/api";
import { TOKEN_SECRET_PREFIX } from "@/lib/config";

export default function JoinPage() {
  const { queueId } = useParams<{ queueId: string }>();
  const router = useRouter();
  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await enroll(queueId, name.trim(), phone.trim());
      sessionStorage.setItem(TOKEN_SECRET_PREFIX + res.tokenId, res.accessSecret);
      router.push(`/token/${res.tokenId}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Join failed");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="mx-auto max-w-md space-y-6">
      <div>
        <Link href="/" className="text-sm text-brand-600 hover:underline">
          ← Home
        </Link>
        <h1 className="mt-2 text-2xl font-bold">Join the queue</h1>
        <p className="text-sm text-slate-600">No app install — keep this tab for updates.</p>
      </div>

      <form
        onSubmit={onSubmit}
        className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm"
      >
        <label className="block text-sm font-medium">
          Your name
          <input
            required
            maxLength={256}
            value={name}
            onChange={(e) => setName(e.target.value)}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2"
            placeholder="Alex"
          />
        </label>
        <label className="block text-sm font-medium">
          Mobile number
          <input
            required
            inputMode="tel"
            pattern="[0-9+]{10,15}"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2"
            placeholder="9876543210"
          />
        </label>
        {error && (
          <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-800">{error}</p>
        )}
        <button
          type="submit"
          disabled={loading}
          className="w-full rounded-xl bg-brand-600 py-3 font-semibold text-white hover:bg-brand-700 disabled:opacity-60"
        >
          {loading ? "Joining…" : "Get my token"}
        </button>
      </form>
    </main>
  );
}