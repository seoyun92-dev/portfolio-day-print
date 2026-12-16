import { z } from "zod";
import { getDb } from "@/lib/db";
import { addDays, isDate, lengthOfMonth, weekday } from "@/lib/dates";
import { loadSnapshot } from "@/lib/model";
import { buildMonth } from "@/lib/month";
import { webUser } from "@/lib/session";

// GET ?date=2026-12-15&real=2026-12-15&tz=540
//   date: 보려는 달 안의 아무 날, real: 브라우저의 오늘, tz: UTC 와의 차이(분)
const query = z.object({
  date: z.string().refine(isDate),
  real: z.string().refine(isDate),
  tz: z.coerce.number().int().min(-840).max(840),
});

export async function GET(req: Request) {
  const userId = webUser(req);
  if (!userId) return Response.json({ error: "unauthorized" }, { status: 401 });
  const q = query.safeParse(Object.fromEntries(new URL(req.url).searchParams));
  if (!q.success) return Response.json({ error: "invalid query" }, { status: 400 });
  const first = `${q.data.date.slice(0, 7)}-01`;
  const gridStart = addDays(first, -(weekday(first) % 7));
  const last = `${q.data.date.slice(0, 7)}-${String(lengthOfMonth(first)).padStart(2, "0")}`;
  const gridEnd = addDays(last, 6 - (weekday(last) % 7));
  const snapshot = await loadSnapshot(await getDb(), userId, gridStart, gridEnd);
  return Response.json(buildMonth(snapshot, q.data.date, q.data.real, q.data.tz), { headers: { "Cache-Control": "no-store" } });
}
