import { authenticate } from "@/lib/auth";
import { getDb } from "@/lib/db";
import { pushBodySchema, pushRows } from "@/lib/sync";

export async function POST(req: Request) {
  const userId = authenticate(req);
  if (!userId) return Response.json({ error: "unauthorized" }, { status: 401 });

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return Response.json({ error: "invalid json" }, { status: 400 });
  }
  const parsed = pushBodySchema.safeParse(body);
  if (!parsed.success) {
    return Response.json({ error: "invalid body", detail: parsed.error.issues.slice(0, 5) }, { status: 400 });
  }

  const result = await pushRows(await getDb(), userId, parsed.data.rows);
  return Response.json(result);
}
