import { z } from "zod";
import { getDb } from "@/lib/db";
import { isDate } from "@/lib/dates";
import { actionSchema, applyAction, NotFoundError } from "@/lib/mutate";
import { sameOrigin, webUser } from "@/lib/session";

const body = z.object({ action: actionSchema, today: z.string().refine(isDate) });

// 체크·저장·삭제. 결과는 화면이 /api/web/today 를 다시 읽어서 확인한다
export async function POST(req: Request) {
  if (!sameOrigin(req)) return Response.json({ error: "forbidden" }, { status: 403 });
  const userId = webUser(req);
  if (!userId) return Response.json({ error: "unauthorized" }, { status: 401 });
  const parsed = body.safeParse(await req.json().catch(() => null));
  if (!parsed.success) {
    return Response.json({ error: "invalid body", detail: parsed.error.issues.slice(0, 5) }, { status: 400 });
  }
  try {
    await applyAction(await getDb(), userId, parsed.data.action, parsed.data.today);
  } catch (e) {
    if (e instanceof NotFoundError) return Response.json({ error: e.message }, { status: 404 });
    throw e;
  }
  return Response.json({ ok: true });
}
