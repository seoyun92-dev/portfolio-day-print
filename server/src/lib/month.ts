import { addDays, dateOfMillis, diffDays, lengthOfMonth, weekday } from "./dates";
import type { Occurrence, Snapshot, Task } from "./model";
import { matches, repeats } from "./repeat";
import { checkedIds, newOccurrence } from "./today";

// 폰 MonthScreen / CalendarEvents 를 옮긴 것. 월 보기 격자(일요일 시작)에 그릴 막대와 날짜별 하트를 계산한다

export type BarKind = "P" | "A" | "T" | "F"; // 기간 · 하루종일 · 시간 일정 · 따라오는 할일

export interface MonthBar {
  key: string;
  taskId: string;
  occDate: string | null; // 반복 회차의 원래 날짜
  start: string; // 막대 전체의 시작일 (주가 바뀌어도 같음)
  title: string;
  color: string | null;
  kind: BarKind;
  done: boolean;
  past: boolean;
  outside: boolean; // 보는 달에 하루도 걸치지 않음
  col: number; // 이 주 안에서 시작 칸 (0=일)
  span: number;
  lane: number;
  cutL: boolean;
  cutR: boolean;
  tip: string;
}

export interface MonthWeek {
  start: string;
  lanes: number;
  days: { date: string; colors: string[] }[];
  bars: MonthBar[];
}

export interface MonthView {
  month: string; // YYYY-MM
  realToday: string;
  weeks: MonthWeek[];
  percent: number; // 이 달 진행률
}

interface Ev {
  task: Task;
  occ: Occurrence | null;
  start: string;
  end: string;
  done: boolean;
  timeStart: number | null;
  timeEnd: number | null;
  kind: BarKind;
}

const sundayOf = (date: string) => addDays(date, -(weekday(date) % 7));
const monthKey = (date: string) => date.slice(0, 7);

export function buildMonth(snap: Snapshot, anyDay: string, realToday: string, tzOffsetMin: number): MonthView {
  const month = monthKey(anyDay);
  const first = `${month}-01`;
  const last = `${month}-${String(lengthOfMonth(first)).padStart(2, "0")}`;
  const gridStart = sundayOf(first);
  const weekCount = Math.floor(diffDays(gridStart, last) / 7) + 1;
  const gridEnd = addDays(gridStart, weekCount * 7 - 1);

  const categories = snap.categories.filter((c) => !c.deleted);
  const colorOf = new Map(categories.map((c) => [c.id, c.color]));
  const recorded = new Map(snap.categories.map((c) => [c.id, c.color]));
  const tasks = snap.tasks.filter((t) => !t.deleted);
  const occurrences = snap.occurrences.filter((o) => !o.deleted);
  const blocks = snap.blocks.filter((b) => !b.deleted);
  const occByTask = new Map<string, Occurrence[]>();
  for (const o of occurrences) occByTask.set(o.taskId, [...(occByTask.get(o.taskId) ?? []), o]);
  const localDate = (ms: number) => dateOfMillis(ms, tzOffsetMin);
  const subs = new Map<string, { id: string; done: boolean }[]>();
  for (const s of snap.subtasks.filter((x) => !x.deleted)) subs.set(s.taskId, [...(subs.get(s.taskId) ?? []), s]);

  const planOn = (taskId: string, date: string) => blocks.find((b) => b.kind === "PLAN" && b.taskId === taskId && b.date === date);

  const events: Ev[] = [];
  const push = (task: Task, start: string, end: string, occ: Occurrence | null) => {
    if (end < gridStart || start > gridEnd) return;
    const done = occ ? occ.doneAt != null : task.doneAt != null;
    const block = planOn(task.id, start);
    // 반복 할일은 그 회차의 실제 계획 블록이 있으면 하루종일이 아님 (규칙의 하루종일보다 회차 시간이 우선)
    const allDay = task.allDay && !(occ && block);
    const period = allDay || task.dateType === "RANGE" || start !== end;
    const timed = !period && (task.repeatStartMin != null || !!block);
    const filled = period || (task.dateType === "DAY" && !timed);
    const kind: BarKind = filled ? (start !== end ? "P" : "A") : timed ? "T" : "F";
    const timeStart = block?.startMin ?? task.repeatStartMin;
    const timeEnd = block ? block.endMin : task.repeatEndMin;
    events.push({ task, occ, start, end, done, timeStart: timed ? timeStart : null, timeEnd: timed ? timeEnd : null, kind });
  };

  for (const task of tasks) {
    if (repeats(task)) {
      const saved = new Map((occByTask.get(task.id) ?? []).map((o) => [o.date, o]));
      const from = task.repeatFrom ?? task.startDate;
      for (let d = gridStart; d <= gridEnd; d = addDays(d, 1)) {
        if (!from || d < from || !matches(task, d)) continue;
        const o = saved.get(d) ?? newOccurrence(task.id, d);
        if (!o.skipped && !o.movedTo) push(task, o.date, o.date, o);
      }
      // 날짜를 옮긴 회차는 옮긴 날에
      for (const o of saved.values()) if (!o.skipped && o.movedTo) push(task, o.movedTo, o.movedTo, o);
    } else if (task.dateType === "DAY") {
      if (task.startDate) push(task, task.startDate, task.startDate, null);
    } else if (task.dateType === "RANGE") {
      if (task.startDate) push(task, task.startDate, task.endDate ?? task.startDate, null);
    } else if (task.dateType === "FOLLOW") {
      // 따라오는 할일: 오늘에, 끝냈으면 끝낸 날에
      const day = task.doneAt != null ? localDate(task.doneAt) : realToday;
      push(task, day, day, null);
    }
  }

  const rank = (e: Ev) => (e.kind === "P" || e.kind === "A" ? 0 : e.kind === "T" ? 1 : 2);
  const tipOf = (e: Ev) => {
    const clock = (m: number) => `${String(Math.floor(m / 60)).padStart(2, "0")}:${String(m % 60).padStart(2, "0")}`;
    const md = (d: string) => `${Number(d.slice(5, 7))}.${Number(d.slice(8, 10))}`;
    const cat = categories.find((c) => c.id === e.task.categoryId)?.name;
    const when =
      e.kind === "P" ? `${md(e.start)} – ${md(e.end)}`
      : e.kind === "A" ? "하루종일"
      : e.kind === "T" && e.timeStart != null ? `${clock(e.timeStart)}${e.timeEnd != null ? `–${clock(e.timeEnd)}` : ""}`
      : "따라오는 할일";
    return [when, cat, e.done ? "완료" : null].filter(Boolean).join(" · ");
  };

  const weeks: MonthWeek[] = [];
  for (let w = 0; w < weekCount; w++) {
    const start = addDays(gridStart, w * 7);
    const end = addDays(start, 6);
    const inWeek = events
      .filter((e) => e.end >= start && e.start <= end)
      .sort((a, b) => {
        const as = a.start < start ? start : a.start;
        const bs = b.start < start ? start : b.start;
        return (
          (as < bs ? -1 : as > bs ? 1 : 0) ||
          (a.end < b.end ? 1 : a.end > b.end ? -1 : 0) ||
          rank(a) - rank(b) ||
          (a.timeStart ?? 0) - (b.timeStart ?? 0) ||
          a.task.title.localeCompare(b.task.title, "ko")
        );
      });
    const laneEnd: string[] = []; // 줄마다 마지막으로 차 있는 날
    const bars: MonthBar[] = inWeek.map((e) => {
      const from = e.start < start ? start : e.start;
      const to = e.end > end ? end : e.end;
      let lane = laneEnd.findIndex((x) => x < from);
      if (lane < 0) lane = laneEnd.length;
      laneEnd[lane] = to;
      return {
        key: `${e.occ ? e.occ.id : e.task.id}@${e.start}`,
        taskId: e.task.id,
        occDate: e.occ ? e.occ.date : null,
        start: e.start,
        title: e.task.title,
        color: colorOf.get(e.task.categoryId ?? "") ?? null,
        kind: e.kind,
        done: e.done,
        past: e.end < realToday,
        outside: monthKey(e.end) < month || monthKey(e.start) > month,
        col: diffDays(start, from),
        span: diffDays(from, to) + 1,
        lane,
        cutL: e.start < start,
        cutR: e.end > end,
        tip: tipOf(e),
      };
    });
    const days = Array.from({ length: 7 }, (_, i) => {
      const date = addDays(start, i);
      // 지난 날(이 달 안)만 그날 실행한 카테고리 색
      const colors =
        monthKey(date) === month && date < realToday
          ? [...new Set(
              blocks
                .filter((b) => b.kind === "DONE" && b.date === date)
                .map((b) => recorded.get(b.categoryId ?? tasks.find((t) => t.id === b.taskId)?.categoryId ?? ""))
                .filter((c): c is string => !!c),
            )].slice(0, 4)
          : [];
      return { date, colors };
    });
    weeks.push({ start, lanes: laneEnd.length, days, bars });
  }

  // 이 달에 걸친 할일의 진행률 (완료=1, 아니면 세부할일 비율)
  const inMonth = events.filter((e) => e.end >= first && e.start <= last);
  const part = (e: Ev) => {
    if (e.done) return 1;
    const own = subs.get(e.task.id) ?? [];
    if (own.length === 0) return 0;
    const checked = e.occ ? checkedIds(e.occ) : null;
    return own.filter((s) => (checked ? checked.has(s.id) : s.done)).length / own.length;
  };
  const percent = inMonth.length === 0 ? 0 : Math.round((inMonth.reduce((n, e) => n + part(e), 0) / inMonth.length) * 100);

  return { month, realToday, weeks, percent };
}
