// 날짜는 "2026-12-15" 글자로 다룬다. 시간대와 상관없이 달력 계산만 한다 (UTC 기준 일수)

const DAY_MS = 86_400_000;

export function toDays(date: string): number {
  const [y, m, d] = date.split("-").map(Number);
  return Math.round(Date.UTC(y, m - 1, d) / DAY_MS);
}

export function fromDays(days: number): string {
  const t = new Date(days * DAY_MS);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${t.getUTCFullYear()}-${p(t.getUTCMonth() + 1)}-${p(t.getUTCDate())}`;
}

export const addDays = (date: string, n: number) => fromDays(toDays(date) + n);
export const diffDays = (from: string, to: string) => toDays(to) - toDays(from);

export const isDate = (s: unknown): s is string => typeof s === "string" && /^\d{4}-\d{2}-\d{2}$/.test(s);

// 월요일=1 … 일요일=7
export function weekday(date: string): number {
  const w = new Date(toDays(date) * DAY_MS).getUTCDay();
  return w === 0 ? 7 : w;
}

export const monthOf = (date: string) => Number(date.slice(5, 7));
export const dayOf = (date: string) => Number(date.slice(8, 10));

export function lengthOfMonth(date: string): number {
  const [y, m] = date.split("-").map(Number);
  return new Date(Date.UTC(y, m, 0)).getUTCDate();
}

export const mondayOf = (date: string) => addDays(date, 1 - weekday(date));

// 기록한 시각(ms)이 사용자 시간대로 며칠인지. tzOffsetMin 은 UTC 와의 차이(한국 = 540)
export function dateOfMillis(ms: number, tzOffsetMin: number): string {
  return fromDays(Math.floor((ms + tzOffsetMin * 60_000) / DAY_MS));
}

export function clock(minutes: number): string {
  return `${String(Math.floor(minutes / 60)).padStart(2, "0")}:${String(minutes % 60).padStart(2, "0")}`;
}

// ---- 한국 음력 (dangi). 중국 음력과 하루 다른 해가 있어 dangi 를 쓴다
export interface Lunar {
  month: number;
  day: number;
  leap: boolean;
  monthLength: number;
}

const lunarFormat = new Intl.DateTimeFormat("en-u-ca-dangi", { timeZone: "UTC", month: "numeric", day: "numeric" });
const lunarCache = new Map<string, Lunar>();

function lunarParts(date: string) {
  const parts = lunarFormat.formatToParts(new Date(toDays(date) * DAY_MS + DAY_MS / 2));
  const m = parts.find((p) => p.type === "month")!.value;
  return { month: parseInt(m, 10), leap: m.includes("bis"), day: Number(parts.find((p) => p.type === "day")!.value) };
}

export function toLunar(date: string): Lunar {
  const hit = lunarCache.get(date);
  if (hit) return hit;
  const now = lunarParts(date);
  // 이 달의 마지막 날 = 다음 달이 시작하기 전 날
  let monthLength = now.day;
  for (let i = 1; i <= 31; i++) {
    const next = lunarParts(addDays(date, i));
    if (next.day === 1) break;
    monthLength = next.day;
  }
  const lunar = { ...now, monthLength };
  lunarCache.set(date, lunar);
  return lunar;
}
