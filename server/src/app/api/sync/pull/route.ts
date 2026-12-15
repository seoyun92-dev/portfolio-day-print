import { authenticate } from "@/lib/auth";
import { getDb } from "@/lib/db";
import { DEFAULT_PULL_LIMIT, pullRows } from "@/lib/sync";

export async function GET(req: Request) {
  const userId = authenticate(req);
  if (!userId) return Response.json({ error: "unauthorized" }, { status: 401 });

  const url = new URL(req.url);
  const since = Number(url.searchParams.get("since") ?? "0");
  const limit = Number(url.searchParams.get("limit") ?? DEFAULT_PULL_LIMIT);
  if (!Number.isInteger(since) || since < 0 || !Number.isInteger(limit) || limit < 1 || limit > 1000) {
    return Response.json({ error: "invalid since/limit" }, { status: 400 });
  }

  return Response.json(await pullRows(await getDb(), userId, since, limit));
}
