import Link from "next/link";

export function NavCard({
  href,
  title,
  desc,
  accent = "bg-white",
}: {
  href: string;
  title: string;
  desc: string;
  accent?: string;
}) {
  return (
    <Link
      href={href}
      className={`block rounded-2xl border border-slate-200 p-5 shadow-sm transition hover:border-brand-600 hover:shadow-md ${accent}`}
    >
      <h2 className="text-lg font-semibold text-brand-900">{title}</h2>
      <p className="mt-1 text-sm text-slate-600">{desc}</p>
    </Link>
  );
}