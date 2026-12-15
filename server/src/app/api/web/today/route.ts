import { z } from "zod";
import { getDb } from "@/lib/db";
import { addDays, isDate, mondayOf } from "@/lib/dates";
import { loadSnapshot } from "@/lib/model";
import { webUser } from "@/lib/session";
import { buildToday } from "@/lib/today";

// GET ?date=2026-12-15&real=2026-12-15&tz=540
//   date: 보려는 날, real: 브라우저의 오늘, tz: UTC 와의 차이(분)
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
  const monday = mondayOf(q.data.date);
  const snapshot = await loadSnapshot(await getDb(), userId, monday, addDays(monday, 6));
  return Response.json(buildToday(snapshot, q.data.date, q.data.real, q.data.tz), { headers: { "Cache-Control": "no-store" } });
}
