import Link from "next/link";
import { NavCard } from "@/components/NavCard";
import { DEMO_BUSINESS_NAME, DEMO_QUEUE_ID } from "@/lib/config";

export default function HomePage() {
  return (
    <main className="space-y-8">
      <header className="space-y-2">
        <p className="text-sm font-medium uppercase tracking-wider text-brand-600">
          Digital Queue System
        </p>
        <h1 className="text-3xl font-bold text-slate-900">{DEMO_BUSINESS_NAME}</h1>
        <p className="text-slate-600">
          Full-stack MVP — backend on :8080, this UI on :3000. Pick a role:
        </p>
      </header>

      <div className="grid gap-4 sm:grid-cols-2">
        <NavCard
          href={`/join/${DEMO_QUEUE_ID}`}
          title="Customer — Join queue"
          desc="Scan or open link, enter name & phone, wait live."
        />
        <NavCard
          href="/staff"
          title="Staff console"
          desc="Call next, verify, mark served. Login: staff / staff-dev"
        />
        <NavCard
          href={`/tv/${DEMO_QUEUE_ID}`}
          title="TV display"
          desc="Large board for now serving + waiting."
          accent="bg-slate-900 text-white border-slate-800"
        />
        <NavCard
          href="/admin"
          title="Admin / setup"
          desc="Entrance QR, IDs, quick links for demo."
        />
      </div>

      <p className="text-center text-sm text-slate-500">
        <Link href="/admin" className="underline hover:text-brand-600">
          View demo configuration
        </Link>
      </p>
    </main>
  );
}