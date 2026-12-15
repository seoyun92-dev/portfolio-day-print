import { addDays, dayOf, lengthOfMonth, monthOf, toLunar, weekday } from "./dates";
import type { Task } from "./model";

// 폰 Repeat.kt 와 같은 규칙. 회차는 미리 만들지 않고 날짜를 보고 판단한다

export const LAST_DAY_BIT = 1 << 31; // 매월: '마지막 날'. JS 비트 연산에서는 음수가 됨

// repeatDays: 월요일이 1번 비트, 화요일이 2번 비트 ...
export const weekdayBit = (date: string) => 1 << (weekday(date) - 1);
export const monthDayBit = (day: number) => 1 << (day - 1);

export const repeats = (t: Task) => t.repeatUnit !== "NONE";

function matchesMonthDay(t: Task, date: string): boolean {
  const last = lengthOfMonth(date);
  if (dayOf(date) === last) {
    if ((t.repeatDays & LAST_DAY_BIT) !== 0) return true;
    // 고른 날이 이 달에 없으면(31일 등) 마지막 날에
    for (let d = last; d <= 31; d++) if ((t.repeatDays & monthDayBit(d)) !== 0) return true;
  }
  return (t.repeatDays & monthDayBit(dayOf(date))) !== 0;
}

// 윤달에 태어났어도 평달에 챙김. 30일이 없는 해에는 29일에
function matchesLunar(start: string, date: string): boolean {
  const anchor = toLunar(start);
  const day = toLunar(date);
  return (
    !day.leap &&
    day.month === anchor.month &&
    (day.day === anchor.day || (anchor.day === 30 && day.day === 29 && day.monthLength === 29))
  );
}

export function matches(t: Task, date: string): boolean {
  const start = t.startDate;
  if (!start || date < start) return false;
  if (t.repeatUntil && date > t.repeatUntil) return false;
  // 매년: 2월 29일처럼 그 해에 없는 날은 마지막 날에
  const sameDay = dayOf(date) === Math.min(dayOf(start), lengthOfMonth(date));
  switch (t.repeatUnit) {
    case "NONE":
      return false;
    case "DAILY":
      return true;
    case "WEEKLY":
      return (t.repeatDays & weekdayBit(date)) !== 0;
    case "MONTHLY":
      return matchesMonthDay(t, date);
    case "YEARLY":
      return t.lunar ? matchesLunar(start, date) : monthOf(date) === monthOf(start) && sameDay;
  }
}

// from 부터 가장 가까운 회차 (음력은 1년이 385일까지라 넉넉히 800일)
export function nextDate(t: Task, from: string): string | null {
  for (let i = 0; i <= 800; i++) {
    const d = addDays(from, i);
    if (matches(t, d)) return d;
  }
  return null;
}

export function repeatName(unit: Task["repeatUnit"], lunar: boolean): string {
  switch (unit) {
    case "NONE": return "안 함";
    case "DAILY": return "매일";
    case "WEEKLY": return "매주";
    case "MONTHLY": return "매월";
    case "YEARLY": return lunar ? "매년(음)" : "매년";
  }
}
