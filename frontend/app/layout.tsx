import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Digital Queue",
  description: "Walk-in queue — join from your phone",
};

export default function RootLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en">
      <body>
        <div className="mx-auto max-w-5xl px-4 py-6">{children}</div>
      </body>
    </html>
  );
}