"use client";

import { useId } from "react";

// 화면 공통: 날짜 계산, 아이콘, 하트, 체크

export const NO_CATEGORY = "#8c93a1";
export const DAYS = ["월", "화", "수", "목", "금", "토", "일"];

export const p2 = (n: number) => String(n).padStart(2, "0");
export const localDate = () => {
  const d = new Date();
  return `${d.getFullYear()}-${p2(d.getMonth() + 1)}-${p2(d.getDate())}`;
};
export const tzOffset = () => -new Date().getTimezoneOffset();
export const weekdayIndex = (date: string) => (new Date(`${date}T12:00:00Z`).getUTCDay() + 6) % 7; // 월=0
export const ddayText = (n: number) => (n === 0 ? "D-DAY" : n > 0 ? `D-${n}` : `D+${-n}`);
export const toClock = (m: number) => `${p2(Math.floor(m / 60))}:${p2(m % 60)}`;
export const fromClock = (s: string) => (s ? Number(s.slice(0, 2)) * 60 + Number(s.slice(3, 5)) : null);
export const addDay = (date: string, n: number) => {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
};

export const Svg = ({ d, className }: { d: string; className?: string }) => (
  <svg className={className} viewBox="0 0 24 24" aria-hidden="true"><path d={d} /></svg>
);

// 시안의 아이콘 (여러 획은 "M"으로 이어 붙임)
export const I = {
  check: "M5 12.5l4.5 4.5L19 7",
  trash: "M3 6h18 M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6 M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2 M10 11v6 M14 11v6",
  pencil: "M21.17 6.81a2.83 2.83 0 0 0-4-4L3.84 16.17a2 2 0 0 0-.5.83l-1.32 4.35a.5.5 0 0 0 .62.62l4.35-1.32a2 2 0 0 0 .83-.5z M15 5l4 4",
  right: "M9 6l6 6-6 6",
  left: "M15 6l-6 6 6 6",
  down: "M6 9l6 6 6-6",
  close: "M6 6l12 12M18 6L6 18",
  plus: "M12 5v14M5 12h14",
  enter: "M20 4v7a4 4 0 0 1-4 4H4M9 10l-5 5 5 5",
  brush: "M18.37 2.63 14 7l-1.59-1.59a2 2 0 0 0-2.82 0L8 7l9 9 1.59-1.59a2 2 0 0 0 0-2.82L17 10l4.37-4.37a2.12 2.12 0 1 0-3-3Z M9 8c-2 3-4 3.5-7 4l8 10c2-1 6-5 6-7 M14.5 17.5 4.5 15",
  undo: "M9 14 4 9l5-5 M4 9h10.5a5.5 5.5 0 0 1 0 11H11",
  eraser: "m7 21-4.3-4.3c-1-1-1-2.5 0-3.4l9.6-9.6c1-1 2.5-1 3.4 0l5.6 5.6c1 1 1 2.5 0 3.4L13 21 M22 21H7 M5 11l9 9",
  filter: "M3 5h18l-7 8.5V19l-4 2v-7.5z",
  today: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z M8 12.5l3 3 5-6",
  calendar: "M3 6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M16 2v4M8 2v4M3 10h18",
  someday: "M22 12h-6l-2 3h-4l-2-3H2 M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z",
  search: "M11 3a8 8 0 1 0 0 16 8 8 0 0 0 0-16z m10 18-4.3-4.3",
  stats: "M3 3v18h18 M18 17V9M13 17V5M8 17v-3",
  clock: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z M12 7v5l3 2",
  checkCircle: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z M8 12.5l3 3 5-6",
};

const HEART = "M2 9.5a5.5 5.5 0 0 1 9.591-3.676 .56 .56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5";

// 카테고리 색 하트. 색이 여럿이면 가로로 나눠 칠함
export function Heart({ colors, off }: { colors: string[]; off?: boolean }) {
  const id = useId().replace(/[^a-zA-Z0-9]/g, "");
  const n = colors.length;
  const fill = off ? "#eceff4" : n === 0 ? "#dfe3ec" : n === 1 ? colors[0] : `url(#h${id})`;
  return (
    <span className="hrt">
      <svg viewBox="0 0 24 24" aria-hidden="true">
        {n > 1 && !off && (
          <defs>
            <linearGradient id={`h${id}`} x1="0" y1="0" x2="1" y2="0">
              {colors.flatMap((c, i) => [
                <stop key={`a${i}`} offset={i / n} stopColor={c} />,
                <stop key={`b${i}`} offset={(i + 1) / n} stopColor={c} />,
              ])}
            </linearGradient>
          </defs>
        )}
        <path d={HEART} fill={fill} stroke={fill} />
      </svg>
    </span>
  );
}

// 폰과 같은 사분면 하트: 네 칸에 색을 나눠 담음 (지난 날 실행 색)
export function QuadHeart({ colors, size = 13 }: { colors: string[]; size?: number }) {
  const id = useId().replace(/[^a-zA-Z0-9]/g, "");
  const c = (i: number) => colors[i % colors.length];
  if (colors.length === 0) return null;
  if (colors.length === 1) {
    return <svg className="hq" width={size} height={size} viewBox="0 0 24 24" style={{ fill: colors[0], stroke: "none" }}><path d={HEART} /></svg>;
  }
  return (
    <svg className="hq" width={size} height={size} viewBox="0 0 24 24" style={{ fill: "none", stroke: "none" }}>
      <defs><clipPath id={`q${id}`}><path d={HEART} /></clipPath></defs>
      <g clipPath={`url(#q${id})`}>
        <rect x="12" y="0" width="12" height="12" fill={c(1)} />
        <rect x="0" y="0" width="12" height="12" fill={c(0)} />
        <rect x="0" y="12" width="12" height="12" fill={c(2)} />
        <rect x="12" y="12" width="12" height="12" fill={c(3)} />
      </g>
    </svg>
  );
}

// 카테고리 표시: 사용자가 입력한 아이콘, 없으면 색 하트
export function Mark({ icon, color }: { icon?: string; color: string }) {
  return icon ? <span className="hrt mk">{icon}</span> : <Heart colors={[color]} />;
}

export function Check({ done, color, size = 15, onClick }: { done: boolean; color: string; size?: 15 | 13; onClick: () => void }) {
  return (
    <button type="button" className={`ck s${size}${done ? " on" : ""}`} style={{ "--c": color } as React.CSSProperties} onClick={onClick} aria-label={done ? "완료 취소" : "완료"}>
      <i>{done && <Svg d={I.check} />}</i>
    </button>
  );
}

// 같은 날짜(일)로 n달 뒤. 그 달에 없는 날이면 마지막 날
export function shiftMonth(date: string, n: number): string {
  const y = Number(date.slice(0, 4));
  const m = Number(date.slice(5, 7)) - 1 + n;
  const ny = y + Math.floor(m / 12);
  const nm = ((m % 12) + 12) % 12;
  const last = new Date(Date.UTC(ny, nm + 1, 0)).getUTCDate();
  return `${ny}-${p2(nm + 1)}-${p2(Math.min(Number(date.slice(8, 10)), last))}`;
}
