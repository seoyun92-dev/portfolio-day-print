import { z } from "zod";
import { userIdForToken } from "@/lib/auth";
import { sameOrigin, setSessionCookie, tooManyTries } from "@/lib/session";

export async function POST(req: Request) {
  if (!sameOrigin(req)) return Response.json({ error: "forbidden" }, { status: 403 });
  if (tooManyTries(req)) return Response.json({ error: "too many tries" }, { status: 429 });
  const body = z.object({ token: z.string().min(1).max(500) }).safeParse(await req.json().catch(() => null));
  if (!body.success) return Response.json({ error: "invalid body" }, { status: 400 });
  const token = body.data.token.trim();
  if (!userIdForToken(token)) return Response.json({ error: "unauthorized" }, { status: 401 });
  return Response.json({ ok: true }, { headers: { "Set-Cookie": setSessionCookie(req, token) } });
}
