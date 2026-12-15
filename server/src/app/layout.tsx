import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "DayPrint",
  description: "DayPrint 서버",
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="ko">
      <body>{children}</body>
    </html>
  );
}
