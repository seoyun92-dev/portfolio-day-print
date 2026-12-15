import { authenticate, userIdForToken } from "./auth";

// 웹 로그인: 폰과 같은 토큰을 한 번 입력하면 httpOnly 쿠키에 담아 둔다 (자바스크립트에서는 읽을 수 없음)
export const COOKIE = "dp_session";
const MAX_AGE = 60 * 60 * 24 * 90; // 90일

function cookieValue(req: Request, name: string): string | null {
  for (const part of (req.headers.get("cookie") ?? "").split(";")) {
    const i = part.indexOf("=");
    if (i > 0 && part.slice(0, i).trim() === name) return decodeURIComponent(part.slice(i + 1).trim());
  }
  return null;
}

// 쿠키 또는 Authorization 헤더로 사용자 ID 를 찾는다
export function webUser(req: Request): string | null {
  const c = cookieValue(req, COOKIE);
  return (c ? userIdForToken(c) : null) ?? authenticate(req);
}

const secure = (req: Request) => new URL(req.url).protocol === "https:" || req.headers.get("x-forwarded-proto") === "https";

export function setSessionCookie(req: Request, token: string): string {
  return `${COOKIE}=${encodeURIComponent(token)}; Path=/; HttpOnly; SameSite=Strict; Max-Age=${MAX_AGE}${secure(req) ? "; Secure" : ""}`;
}

export function clearSessionCookie(req: Request): string {
  return `${COOKIE}=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0${secure(req) ? "; Secure" : ""}`;
}

// 다른 사이트에서 보낸 요청은 막는다 (Origin 이 있으면 우리 주소와 같아야 함)
export function sameOrigin(req: Request): boolean {
  const origin = req.headers.get("origin");
  if (!origin) return true;
  const host = req.headers.get("x-forwarded-host") ?? req.headers.get("host");
  try {
    return new URL(origin).host === host;
  } catch {
    return false;
  }
}

// 로그인 시도 제한: 같은 주소에서 1분에 10번까지
const tries = new Map<string, { n: number; reset: number }>();
export function tooManyTries(req: Request, now = Date.now()): boolean {
  const ip = req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for")?.split(",")[0].trim() ?? "local";
  const t = tries.get(ip);
  if (!t || t.reset < now) {
    tries.set(ip, { n: 1, reset: now + 60_000 });
    return false;
  }
  t.n += 1;
  return t.n > 10;
}
