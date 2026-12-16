import { addDays, clock, dateOfMillis, diffDays, mondayOf, monthOf, dayOf } from "./dates";
import type { Category, Group, Occurrence, Snapshot, Subtask, Task, TimeBlock } from "./model";
import { matches, nextDate, repeatName, repeats } from "./repeat";

// 폰 TodayViewModel.build 를 옮긴 것. 오늘(또는 고른 날)의 카드 목록과 머리말을 계산한다

export interface ViewSubtask { id: string; title: string; done: boolean }

export interface ViewItem {
  key: string;
  taskId: string;
  occDate: string | null; // 반복 할일이면 이 카드의 회차(원래 날짜)
  title: string;
  memo: string;
  categoryId: string | null;
  groupId: string | null; // 카테고리 없이 고른 그룹
  categoryName: string | null;
  color: string | null;
  tags: string[]; // #그룹 #그룹
  groupIds: string[]; // 탭 필터용: 카테고리의 그룹과 그 위 그룹
  done: boolean;
  progress: number; // 0~1
  subtasks: ViewSubtask[];
  strong: string; // 오른쪽 위 글자: 시간 / 기간 / n일째
  light: string;
  repeat: string | null;
  dday: string | null; // D-3 같은 글자
  dateType: Task["dateType"];
  repeating: boolean;
  // 수정 창에 채울 값
  edit: { startDate: string | null; endDate: string | null; allDay: boolean; startMin: number | null; endMin: number | null; isDday: boolean };
}

export interface ViewCategory { id: string; label: string; color: string; name: string }
export interface ViewGroup { id: string; label: string } // 그룹 전체 경로 (고르는 목록용)
export interface ViewTab { id: string; name: string; children: { id: string; name: string }[] }

export interface TodayView {
  date: string;
  realToday: string;
  tabs: ViewTab[];
  categories: ViewCategory[];
  groupChoices: ViewGroup[];
  week: { date: string; colors: string[] }[];
  dday: { days: number; title: string } | null;
  open: ViewItem[];
  finished: ViewItem[];
}

export function ddayText(days: number): string {
  return days === 0 ? "D-DAY" : days > 0 ? `D-${days}` : `D+${-days}`;
}

const md = (d: string) => `${monthOf(d)}.${dayOf(d)}`;
export const occurrenceId = (taskId: string, date: string) => `${taskId}:${date}`;
export const repeatBlockId = (taskId: string, date: string) => `rep:${taskId}:${date}`;
export const checkedIds = (o: Occurrence | null) => new Set((o?.doneSubtasks ?? "").split(",").filter(Boolean));

export function newOccurrence(taskId: string, date: string): Occurrence {
  return { id: occurrenceId(taskId, date), updatedAt: 0, deleted: false, taskId, date, movedTo: null, doneAt: null, doneSubtasks: "", skipped: false };
}

// 탭으로 고른 그룹(1차면 그 아래 2차까지)에 속하는지
export const withinTab = (item: ViewItem, tab: string) => item.groupIds.includes(tab);

export function percentOf(items: ViewItem[]): number {
  if (items.length === 0) return 0;
  return Math.round((items.reduce((n, i) => n + i.progress, 0) / items.length) * 100);
}

export function categoryChoices(groups: Group[], categories: Category[]): ViewCategory[] {
  const live = categories.filter((c) => !c.deleted);
  const choices = (path: Group[]): ViewCategory[] =>
    live
      .filter((c) => c.groupId === path[path.length - 1].id)
      .map((c) => ({ id: c.id, label: [...path.map((g) => g.name), c.name].join(" › "), color: c.color, name: c.name }));
  const top = groups.filter((g) => !g.parentId);
  return top.flatMap((g) => [
    ...groups.filter((x) => x.parentId === g.id).flatMap((sub) => choices([g, sub])),
    ...choices([g]),
  ]);
}

// 그룹 줄 목록. 1차 그룹 다음에 그 아래 2차 그룹
export function groupChoices(groups: Group[]): ViewGroup[] {
  return groups
    .filter((g) => !g.parentId)
    .flatMap((g) => [
      { id: g.id, label: g.name },
      ...groups.filter((x) => x.parentId === g.id).map((x) => ({ id: x.id, label: `${g.name} › ${x.name}` })),
    ]);
}

export function buildToday(snap: Snapshot, date: string, realToday: string, tzOffsetMin: number): TodayView {
  const groups = snap.groups.filter((g) => !g.deleted);
  const categories = snap.categories.filter((c) => !c.deleted);
  const tasks = snap.tasks.filter((t) => !t.deleted);
  const subtasks = snap.subtasks.filter((s) => !s.deleted);
  const occurrences = snap.occurrences.filter((o) => !o.deleted);
  const monday = mondayOf(date);
  const sunday = addDays(monday, 6);
  const blocks = snap.blocks.filter((b) => b.date >= monday && b.date <= sunday);
  const live = blocks.filter((b) => !b.deleted);
  const rowIds = new Set(blocks.map((b) => b.id));
  const catById = new Map(categories.map((c) => [c.id, c]));
  const recordedById = new Map(snap.categories.map((c) => [c.id, c]));
  const groupById = new Map(groups.map((g) => [g.id, g]));
  const catIdByTask = new Map(tasks.map((t) => [t.id, t.categoryId]));
  const occByTask = new Map<string, Occurrence[]>();
  for (const o of occurrences) occByTask.set(o.taskId, [...(occByTask.get(o.taskId) ?? []), o]);
  const localDate = (ms: number) => dateOfMillis(ms, tzOffsetMin);

  const isOn = (t: Task): boolean => {
    switch (t.dateType) {
      case "DAY": return t.startDate === date;
      case "RANGE": return !!t.startDate && !!t.endDate && date >= t.startDate && date <= t.endDate;
      // 끝낼 때까지 따라오고, 끝낸 날까지만 보임
      case "FOLLOW": return t.doneAt == null ? date === realToday : localDate(t.doneAt) === date;
      case "KEEP": return false;
    }
  };

  // 오늘 보여 줄 회차: 안 한 것은 할 때까지 따라오고, 끝낸 것은 끝낸 날까지
  const dueOccurrences = (t: Task, saved: Occurrence[]): Occurrence[] => {
    const from = t.repeatFrom ?? t.startDate;
    if (!from) return [];
    const byDate = new Map(saved.map((o) => [o.date, o]));
    const dates: string[] = [];
    for (let d = from; d <= date; d = addDays(d, 1)) if (matches(t, d)) dates.push(d);
    // 날짜를 옮긴 회차는 원래 날짜가 앞으로의 날이어도 오늘 올 수 있음
    for (const o of saved) if (o.movedTo) dates.push(o.date);
    return [...new Set(dates)].sort().map((d) => byDate.get(d) ?? newOccurrence(t.id, d)).filter((o) => {
      if (o.skipped) return false;
      if (o.doneAt != null) return localDate(o.doneAt) === date;
      return (o.movedTo ?? o.date) <= date;
    });
  };

  const occurrencesOn = (t: Task, saved: Occurrence[]): Occurrence[] => {
    const from = t.repeatFrom ?? t.startDate;
    if (!from) return [];
    const byDate = new Map(saved.map((o) => [o.date, o]));
    const own = date >= from && matches(t, date) ? [byDate.get(date) ?? newOccurrence(t.id, date)] : [];
    const all = [...own, ...saved.filter((o) => o.movedTo === date)];
    const seen = new Set<string>();
    return all.filter((o) => !seen.has(o.id) && seen.add(o.id) && !o.skipped && (o.movedTo ?? o.date) === date);
  };

  interface Raw { task: Task; category: Category | undefined; group: Group | undefined; top: Group | undefined; subs: Subtask[]; plan: TimeBlock | undefined; planCount: number; planEnd: number | null; occ: Occurrence | null }

  const raw = (task: Task, occ: Occurrence | null): Raw => {
    const category = catById.get(task.categoryId ?? "");
    let subs = subtasks.filter((s) => s.taskId === task.id);
    const plans = live
      .filter((b) => b.kind === "PLAN" && b.date === date && b.taskId === task.id)
      .sort((a, b) => a.startMin - b.startMin);
    let plan = plans[0];
    // 색칠하다 쪼개진 계획: 구간 수와 마지막 끝 (하나라도 끝이 없으면 null)
    const planCount = Math.max(plans.length, 1);
    const planEnd = plans.length > 1 && plans.every((b) => b.endMin != null) ? Math.max(...plans.map((b) => b.endMin ?? 0)) : null;
    if (occ) {
      // 세부할일 체크는 회차마다 따로
      const checked = checkedIds(occ);
      subs = subs.map((s) => ({ ...s, done: checked.has(s.id) }));
      // 반복 할일의 시간은 할일에 있음. 일 보기에서 칠했거나 지운 게 있으면 그쪽이 우선
      if (!plan && !rowIds.has(repeatBlockId(task.id, date)) && task.repeatStartMin != null) {
        plan = { id: "", updatedAt: 0, deleted: false, kind: "PLAN", date, startMin: task.repeatStartMin, endMin: task.repeatEndMin, taskId: task.id, categoryId: null };
      }
    }
    // 카테고리가 있으면 그 그룹, 없으면 할일에 직접 담은 그룹
    const group = groupById.get(category?.groupId ?? task.groupId ?? "");
    return { task, category, group, top: groupById.get(group?.parentId ?? ""), subs, plan, planCount, planEnd, occ };
  };

  const done = (r: Raw) => (r.occ ? r.occ.doneAt != null : r.task.doneAt != null);

  const toView = (r: Raw): ViewItem => {
    const { task, plan, occ } = r;
    // 시작 뒤에 붙는 "– 끝" + (구간이 여럿이면) " · N구간". 여러 구간이면 끝은 마지막 구간의 끝
    const planTail = (p: TimeBlock) => {
      const end = r.planCount > 1 ? r.planEnd : p.endMin;
      return `${end != null ? `– ${clock(end)}` : ""}${r.planCount > 1 ? ` · ${r.planCount}구간` : ""}`.trim();
    };
    const isDone = done(r);
    const due = occ ? (occ.movedTo ?? occ.date) : null;
    // 반복 할일은 규칙의 하루종일보다 그 회차에 실제 있는 시간이 우선
    const allDay = (task.allDay && !(occ && plan)) || (!plan && (task.dateType === "DAY" || task.dateType === "RANGE"));
    let strong = "오늘";
    let light = allDay ? "하루종일" : "";
    if (due && due < date && !isDone) {
      strong = `${md(due)} 회차`;
      light = `${diffDays(due, date)}일 밀림`;
    } else if (plan) {
      strong = clock(plan.startMin);
      light = planTail(plan);
    } else if (task.dateType === "FOLLOW") {
      strong = `${task.followSince ? diffDays(task.followSince, date) + 1 : 1}일째`;
      light = "따라오는 중";
    } else if (task.dateType === "RANGE" && task.startDate && task.endDate) {
      strong = `${md(task.startDate)} – ${md(task.endDate)}`;
      light = "";
    }
    const target = due ?? task.endDate ?? task.startDate;
    const progress = isDone ? 1 : r.subs.length === 0 ? 0 : r.subs.filter((s) => s.done).length / r.subs.length;
    const names = [r.top?.name, r.group?.name].filter((n): n is string => !!n);
    return {
      key: occ ? occ.id : task.id,
      taskId: task.id,
      occDate: occ ? occ.date : null,
      title: task.title,
      memo: task.memo,
      categoryId: task.categoryId,
      groupId: task.categoryId ? null : (r.group?.id ?? null),
      categoryName: r.category?.name ?? null,
      color: r.category?.color ?? null,
      tags: names.map((n) => "#" + n.replace(/ /g, "")),
      groupIds: [r.group?.id, r.top?.id, r.group?.parentId ?? undefined].filter((x): x is string => !!x),
      done: isDone,
      progress,
      subtasks: r.subs.map((s) => ({ id: s.id, title: s.title, done: s.done })),
      strong,
      light,
      repeat: repeats(task) ? repeatName(task.repeatUnit, task.lunar) : null,
      dday: task.isDday && target ? ddayText(diffDays(date, target)) : null,
      dateType: task.dateType,
      repeating: repeats(task),
      edit: {
        startDate: task.startDate,
        endDate: task.endDate,
        // 반복 회차의 하루종일은 규칙이 아니라 그 회차의 상태 (시간이 있으면 아님)
        allDay: task.allDay && !(occ && plan),
        // 반복 할일도 그 회차에 보이는 시간(칠한 블록 > 규칙 시간). 웹에서 바꾸면 그 회차의 블록에 저장됨
        startMin: plan?.startMin ?? null,
        endMin: plan?.endMin ?? null,
        isDday: task.isDday,
      },
    };
  };

  const single = tasks.filter((t) => !repeats(t));
  const repeating = tasks.filter(repeats);
  const raws = [
    ...single.filter(isOn).map((t) => raw(t, null)),
    ...repeating.flatMap((t) => {
      const saved = occByTask.get(t.id) ?? [];
      // 밀린 회차가 따라오는 건 오늘만. 다른 날은 그날 회차만
      const shown = date === realToday ? dueOccurrences(t, saved) : occurrencesOn(t, saved);
      return shown.map((o) => raw(t, o));
    }),
  ].sort((a, b) => {
    // 기간(시간 없음) → 하루종일(시간 없음) → 시간순 → 따라오는 할일
    const rank = (r: Raw) => {
      if (r.task.dateType === "FOLLOW") return 3;
      const untimed = !r.plan || (r.task.allDay && !r.occ);
      return untimed ? (r.task.dateType === "RANGE" ? 0 : 1) : 2;
    };
    return rank(a) - rank(b) || (a.plan?.startMin ?? 0) - (b.plan?.startMin ?? 0);
  });
  const items = raws.map((r) => ({ r, v: toView(r) }));

  const week = Array.from({ length: 7 }, (_, i) => {
    const day = addDays(monday, i);
    const colors = live
      .filter((b) => b.kind === "DONE" && b.date === day)
      .map((b) => recordedById.get(b.categoryId ?? catIdByTask.get(b.taskId ?? "") ?? "")?.color)
      .filter((c): c is string => !!c);
    return { date: day, colors: [...new Set(colors)].slice(0, 4) };
  });

  // 안 끝낸 디데이 중 핀 꽂은 것. 반복 할일이면 다음 회차 기준
  let dday: TodayView["dday"] = null;
  for (const t of tasks.filter((x) => x.isDday && x.isPinned)) {
    let target: string | null = null;
    if (repeats(t)) {
      const saved = new Map((occByTask.get(t.id) ?? []).map((o) => [o.date, o]));
      let next = nextDate(t, date);
      while (next && (saved.get(next)?.doneAt != null || saved.get(next)?.skipped)) next = nextDate(t, addDays(next, 1));
      if (next) target = saved.get(next)?.movedTo ?? next;
    } else if (t.doneAt == null) {
      target = t.endDate ?? t.startDate;
    }
    if (target) {
      const days = diffDays(date, target);
      if (!dday || days < dday.days) dday = { days, title: t.title };
    }
  }

  return {
    date,
    realToday,
    tabs: groups.filter((g) => !g.parentId).map((g) => ({
      id: g.id,
      name: g.name,
      children: groups.filter((x) => x.parentId === g.id).map((x) => ({ id: x.id, name: x.name })),
    })),
    categories: categoryChoices(groups, snap.categories),
    groupChoices: groupChoices(groups),
    week,
    dday,
    open: items.filter((x) => !done(x.r)).map((x) => x.v),
    finished: items.filter((x) => done(x.r)).map((x) => x.v),
  };
}
