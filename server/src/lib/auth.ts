import { createHash, timingSafeEqual } from "node:crypto";

// SYNC_TOKENS="토큰1:사용자1,토큰2:사용자2" — 기기마다 토큰을 하나씩 만들어 둔다
function digest(s: string): Buffer {
  return createHash("sha256").update(s).digest();
}

export function userIdForToken(token: string, env: string | undefined = process.env.SYNC_TOKENS): string | null {
  if (!env || !token) return null;
  const given = digest(token);
  let found: string | null = null;
  for (const pair of env.split(",")) {
    const i = pair.indexOf(":");
    if (i <= 0) continue;
    const t = pair.slice(0, i).trim();
    const user = pair.slice(i + 1).trim();
    if (!t || !user) continue;
    if (timingSafeEqual(given, digest(t))) found = user; // 끝까지 돌아 시간 차이를 줄임
  }
  return found;
}

// "Authorization: Bearer <토큰>" 에서 사용자 ID 를 찾는다. 없거나 틀리면 null
export function authenticate(req: Request): string | null {
  const h = req.headers.get("authorization") ?? "";
  const m = /^Bearer\s+(.+)$/i.exec(h);
  return m ? userIdForToken(m[1].trim()) : null;
}
