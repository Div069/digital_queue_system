import type { TokenStatus } from "@/lib/api";

const styles: Record<TokenStatus, string> = {
  WAITING: "bg-amber-100 text-amber-900",
  CALLED: "bg-emerald-100 text-emerald-900",
  SERVED: "bg-slate-200 text-slate-800",
  CANCELLED: "bg-slate-100 text-slate-500",
  NO_SHOW: "bg-red-100 text-red-900",
};

export function StatusBadge({ status }: { status: TokenStatus }) {
  return (
    <span
      className={`inline-flex rounded-full px-3 py-1 text-xs font-semibold uppercase tracking-wide ${styles[status]}`}
    >
      {status.replace("_", " ")}
    </span>
  );
}