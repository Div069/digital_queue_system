"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";
import { type QueueBoard } from "@/lib/api";
import { streamUrl } from "@/lib/config";

export default function TvPage() {
  const { queueId } = useParams<{ queueId: string }>();
  const [board, setBoard] = useState<QueueBoard | null>(null);
  const [clock, setClock] = useState("");

  useEffect(() => {
    const tick = () =>
      setClock(
        new Date().toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" })
      );
    tick();
    const c = setInterval(tick, 30_000);
    return () => clearInterval(c);
  }, []);

  useEffect(() => {
    const es = new EventSource(streamUrl(queueId));
    es.addEventListener("board", (ev) => {
      try {
        setBoard(JSON.parse(ev.data));
      } catch {
        /* ignore */
      }
    });
    return () => es.close();
  }, [queueId]);

  const nowServing = board?.called?.[0]?.displayNumber ?? "—";
  const upNext = board?.waiting?.slice(0, 5) ?? [];

  return (
    <main className="fixed inset-0 flex flex-col bg-slate-950 text-white">
      <div className="flex items-center justify-between px-8 py-4 text-slate-400">
        <span className="text-sm">Digital Queue · TV</span>
        <span className="text-2xl font-mono">{clock}</span>
        <Link href="/" className="text-sm hover:text-white">
          Exit
        </Link>
      </div>

      <div className="flex flex-1 flex-col items-center justify-center gap-12 px-8 pb-16">
        <section className="text-center">
          <p className="text-2xl uppercase tracking-[0.3em] text-emerald-400">Now serving</p>
          <p className="mt-4 text-[8rem] font-black leading-none text-white">{nowServing}</p>
        </section>

        <section className="w-full max-w-3xl">
          <p className="mb-4 text-center text-lg uppercase tracking-widest text-slate-500">
            Up next
          </p>
          <div className="flex flex-wrap justify-center gap-4">
            {upNext.map((t) => (
              <span
                key={t.tokenId}
                className="rounded-2xl bg-slate-800 px-8 py-4 text-4xl font-bold"
              >
                {t.displayNumber}
              </span>
            ))}
            {upNext.length === 0 && (
              <span className="text-2xl text-slate-600">No one waiting</span>
            )}
          </div>
        </section>
      </div>
    </main>
  );
}