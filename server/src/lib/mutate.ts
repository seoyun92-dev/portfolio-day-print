import { randomUUID } from "node:crypto";
import { z } from "zod";
import type { Db } from "./db";
import { isDate } from "./dates";
import {
  addRow, blockData, categoryData, emptySnapshot, groupData, occurrenceData, subtaskData, taskData,
  type Category, type Group, type Occurrence, type Subtask, type Task, type TimeBlock,
} from "./model";
import { repeats } from "./repeat";
import { checkedIds, newOccurrence, occurrenceId, repeatBlockId } from "./today";

// PC 웹에서 하는 일: 체크, 세부할일 체크, 할일 저장(추가·수정), 삭제.
// 폰 TodayViewModel / EditViewModel 과 같은 규칙으로 행을 만들어 sync_rows 에 쓴다.
// 폰은 pull 로 받아가므로, 같은 칸을 폰에서 동시에 고치면 updatedAt 이 큰 쪽이 이긴다

const day = z.string().refine(isDate, "날짜는 YYYY-MM-DD");
const id = z.string().min(1).max(200);

export const draftSchema = z.object({
  id: id.optional(), // 없으면 새 할일
  title: z.string().trim().min(1).max(200),
  categoryId: id.nullable(),
  groupId: id.nullable().optional(), // 카테고리 없이 그룹만 고른 경우
  dateType: z.enum(["DAY", "RANGE", "FOLLOW", "KEEP"]),
  date: day,
  endDate: day,
  allDay: z.boolean(),
  startMin: z.number().int().min(0).max(1440).nullable(),
  endMin: z.number().int().min(0).max(1440).nullable(),
  isDday: z.boolean(),
  memo: z.string().max(5000),
  subtasks: z.array(z.object({ id: id.optional(), title: z.string().max(200), done: z.boolean() })).max(100),
  occDate: day.nullable().optional(), // 반복 할일을 고칠 때 눌렀던 회차
});

// 타임테이블 칠하기: 폰 Paint.kt 의 결과(저장할 블록들)를 그대로 받아 쓴다. deleted 가 true 면 지움
export const blockSchema = z.object({
  id,
  kind: z.enum(["PLAN", "DONE"]),
  date: day,
  startMin: z.number().int().min(0).max(1440),
  endMin: z.number().int().min(0).max(1440).nullable(),
  taskId: id.nullable(),
  categoryId: id.nullable(),
  deleted: z.boolean(),
});

export const actionSchema = z.discriminatedUnion("type", [
  z.object({ type: z.literal("blocks"), blocks: z.array(blockSchema).min(1).max(60) }),
  // 칠하기의 '기타'(식사·수면 등)에 항목 추가
  z.object({ type: z.literal("routine"), id, name: z.string().trim().min(1).max(40), color: z.string().regex(/^#[0-9a-fA-F]{6}$/) }),
  z.object({ type: z.literal("toggle"), taskId: id, occDate: day.nullable() }),
  z.object({ type: z.literal("subtask"), taskId: id, occDate: day.nullable(), subtaskId: id }),
  z.object({ type: z.literal("save"), draft: draftSchema }),
  z.object({ type: z.literal("skip"), taskId: id, occDate: day }),
  z.object({ type: z.literal("delete"), taskId: id }),
]);

export type Action = z.infer<typeof actionSchema>;
export type Draft = z.infer<typeof draftSchema>;

export class NotFoundError extends Error {}

type Tbl = "tasks" | "subtasks" | "occurrences" | "time_blocks" | "groups" | "categories";

// 한 번의 작업 안에서 읽고 쓰는 도구. 같은 사용자의 쓰기는 advisory lock 으로 한 줄로 세운다
export class Writer {
  constructor(private tx: Db, private userId: string, readonly now: number) {}

  private async load(sql: string, params: unknown[]) {
    const res = await this.tx.query<{ tbl: string; id: string; data: Record<string, unknown>; updated_at: string | number; deleted: boolean }>(
      `SELECT tbl, id, data, updated_at, deleted FROM sync_rows WHERE user_id = $1 AND ${sql}`,
      [this.userId, ...params],
    );
    const s = emptySnapshot();
    for (const r of res.rows) addRow(s, r.tbl, { id: r.id, updatedAt: Number(r.updated_at), deleted: r.deleted }, r.data);
    return s;
  }

  async task(taskId: string): Promise<Task | null> {
    const s = await this.load(`tbl = 'tasks' AND id = $2 AND NOT deleted`, [taskId]);
    return s.tasks[0] ?? null;
  }

  async subtasks(taskId: string): Promise<Subtask[]> {
    const s = await this.load(`tbl = 'subtasks' AND data->>'taskId' = $2 AND NOT deleted`, [taskId]);
    return s.subtasks.sort((a, b) => a.position - b.position);
  }

  async occurrence(taskId: string, date: string): Promise<Occurrence | null> {
    const s = await this.load(`tbl = 'occurrences' AND id = $2 AND NOT deleted`, [occurrenceId(taskId, date)]);
    return s.occurrences[0] ?? null;
  }

  async plans(taskId: string): Promise<TimeBlock[]> {
    const s = await this.load(`tbl = 'time_blocks' AND data->>'taskId' = $2 AND data->>'kind' = 'PLAN' AND NOT deleted`, [taskId]);
    return s.blocks;
  }

  async groupsAndCategories(): Promise<{ groups: Group[]; categories: Category[] }> {
    const s = await this.load(`tbl IN ('groups', 'categories') AND NOT deleted`, []);
    return { groups: s.groups, categories: s.categories };
  }

  // 삭제한 것까지 (반복 할일 회차에서 시간을 '지운' 표식을 보려고)
  async block(rowId: string): Promise<TimeBlock | null> {
    const s = await this.load(`tbl = 'time_blocks' AND id = $2`, [rowId]);
    return s.blocks[0] ?? null;
  }

  // updatedAt 은 항상 지금 시각, 단 서버에 있던 값보다는 반드시 크게 (폰의 시계가 앞서 있어도 웹의 수정이 이김)
  async put(tbl: Tbl, rowId: string, data: object, deleted = false): Promise<void> {
    await this.tx.query(
      `INSERT INTO sync_rows (user_id, tbl, id, data, updated_at, deleted, seq)
       VALUES ($1, $2, $3, $4::jsonb, $5, $6, nextval('sync_seq'))
       ON CONFLICT (user_id, tbl, id) DO UPDATE
         SET data = EXCLUDED.data, deleted = EXCLUDED.deleted, seq = EXCLUDED.seq,
             updated_at = GREATEST(EXCLUDED.updated_at, sync_rows.updated_at + 1)`,
      [this.userId, tbl, rowId, JSON.stringify(data), this.now, deleted],
    );
  }
}

export async function applyAction(db: Db, userId: string, action: Action, today: string, now = Date.now()): Promise<void> {
  await db.transaction(async (tx) => {
    await tx.query("SELECT pg_advisory_xact_lock(hashtext($1))", [userId]);
    const w = new Writer(tx, userId, now);
    switch (action.type) {
      case "blocks": return paintBlocks(w, action.blocks);
      case "routine": return addRoutine(w, action.id, action.name, action.color);
      case "toggle": return toggle(w, action.taskId, action.occDate);
      case "subtask": return toggleSubtask(w, action.taskId, action.occDate, action.subtaskId);
      case "save": return save(w, action.draft, today);
      case "skip": return skip(w, action.taskId, action.occDate);
      case "delete": return remove(w, action.taskId);
    }
  });
}

async function mustTask(w: Writer, taskId: string): Promise<Task> {
  const t = await w.task(taskId);
  if (!t) throw new NotFoundError("할일을 찾을 수 없어요");
  return t;
}

const withOcc = async (w: Writer, taskId: string, date: string) => (await w.occurrence(taskId, date)) ?? newOccurrence(taskId, date);

async function paintBlocks(w: Writer, blocks: z.infer<typeof blockSchema>[]) {
  for (const b of blocks) {
    if (b.endMin != null && b.endMin <= b.startMin && !b.deleted) continue;
    await w.put("time_blocks", b.id, blockData({
      id: b.id, updatedAt: 0, deleted: b.deleted, kind: b.kind, date: b.date, startMin: b.startMin, endMin: b.endMin,
      taskId: b.taskId, categoryId: b.categoryId,
    }), b.deleted);
  }
}

// 폰 DayViewModel.addRoutine 과 같음: '기타' 그룹(없으면 만듦) 아래에 카테고리 추가
async function addRoutine(w: Writer, categoryId: string, name: string, color: string) {
  const { groups, categories } = await w.groupsAndCategories();
  let group = groups.find((g) => g.isRoutine && !g.parentId);
  if (!group) {
    group = { id: randomUUID(), updatedAt: 0, deleted: false, name: "기타", parentId: null, isRoutine: true, position: groups.length };
    await w.put("groups", group.id, groupData(group));
  }
  const category: Category = {
    id: categoryId, updatedAt: 0, deleted: false, groupId: group.id, name: name.trim(), color,
    position: categories.filter((c) => c.groupId === group!.id).length, bucketId: null,
  };
  await w.put("categories", category.id, categoryData(category));
}

// 카드의 체크 버튼. 세부할일도 모두 따라간다
async function toggle(w: Writer, taskId: string, occDate: string | null) {
  const task = await mustTask(w, taskId);
  const subs = await w.subtasks(taskId);
  if (occDate) {
    const occ = await withOcc(w, taskId, occDate);
    const finish = occ.doneAt == null;
    await w.put("occurrences", occ.id, occurrenceData({
      ...occ, doneAt: finish ? w.now : null, doneSubtasks: finish ? subs.map((s) => s.id).join(",") : "",
    }));
    return;
  }
  const finish = task.doneAt == null;
  await w.put("tasks", task.id, taskData({ ...task, doneAt: finish ? w.now : null }));
  for (const s of subs) await w.put("subtasks", s.id, subtaskData({ ...s, done: finish }));
}

// 세부할일을 모두 체크하면 할일도 완료
async function toggleSubtask(w: Writer, taskId: string, occDate: string | null, subtaskId: string) {
  const task = await mustTask(w, taskId);
  const subs = await w.subtasks(taskId);
  if (!subs.some((s) => s.id === subtaskId)) throw new NotFoundError("세부할일을 찾을 수 없어요");
  if (occDate) {
    const occ = await withOcc(w, taskId, occDate);
    const checked = checkedIds(occ);
    if (checked.has(subtaskId)) checked.delete(subtaskId);
    else checked.add(subtaskId);
    const kept = subs.filter((s) => checked.has(s.id));
    const allDone = kept.length === subs.length;
    await w.put("occurrences", occ.id, occurrenceData({
      ...occ, doneAt: allDone ? (occ.doneAt ?? w.now) : null, doneSubtasks: kept.map((s) => s.id).join(","),
    }));
    return;
  }
  const changed = subs.map((s) => (s.id === subtaskId ? { ...s, done: !s.done } : s));
  const allDone = changed.every((s) => s.done);
  await w.put("subtasks", subtaskId, subtaskData(changed.find((s) => s.id === subtaskId)!));
  if (allDone !== (task.doneAt != null)) {
    await w.put("tasks", task.id, taskData({ ...task, doneAt: allDone ? w.now : null }));
  }
}

async function skip(w: Writer, taskId: string, occDate: string) {
  await mustTask(w, taskId);
  const occ = await withOcc(w, taskId, occDate);
  await w.put("occurrences", occ.id, occurrenceData({ ...occ, skipped: true }));
  // 지운 회차에 칠한 계획 블록이 남지 않게
  const on = occ.movedTo ?? occ.date;
  for (const b of (await w.plans(taskId)).filter((x) => x.date === on)) await w.put("time_blocks", b.id, blockData(b), true);
}

// 실제로 지우지 않고 삭제 표시. 세부할일과 계획 시간도 함께
async function remove(w: Writer, taskId: string) {
  const task = await mustTask(w, taskId);
  await w.put("tasks", task.id, taskData(task), true);
  for (const s of await w.subtasks(taskId)) await w.put("subtasks", s.id, subtaskData(s), true);
  for (const b of await w.plans(taskId)) await w.put("time_blocks", b.id, blockData(b), true);
}

const newTask = (title: string, dateType: Task["dateType"]): Task => ({
  id: randomUUID(), updatedAt: 0, deleted: false, categoryId: null, groupId: null, title, memo: "", dateType,
  startDate: null, endDate: null, followSince: null, allDay: false, remindAt: null, isDday: false, isPinned: false,
  doneAt: null, repeatUnit: "NONE", repeatDays: 0, lunar: false, repeatFrom: null, repeatUntil: null,
  repeatStartMin: null, repeatEndMin: null,
});

// 폰 EditViewModel.save 와 같은 저장. 반복 규칙은 웹에서 바꾸지 않고 그대로 둔다 (폰에서 수정)
async function save(w: Writer, d: Draft, today: string) {
  const base = d.id ? await mustTask(w, d.id) : newTask(d.title, d.dateType);
  const isRepeating = repeats(base);
  const someday = d.dateType === "FOLLOW" || d.dateType === "KEEP";
  const oldSubs = d.id ? await w.subtasks(base.id) : [];
  const kept = d.subtasks.filter((s) => s.title.trim() !== "");

  const occDate = isRepeating ? (d.occDate ?? null) : null;
  const occ = occDate ? await withOcc(w, base.id, occDate) : null;
  const wasDone = occ ? occ.doneAt != null : base.doneAt != null;
  // 세부할일이 있으면 모두 체크 = 완료, 없으면 그대로
  const done = kept.length > 0 ? kept.every((s) => s.done) : wasDone;
  const doneAt = done ? ((occ ? occ.doneAt : base.doneAt) ?? w.now) : null;

  // 계획 시간: 하루 할일은 그날, 기간·따라오는 할일은 오늘 것. 반복 할일은 그 회차 날. 칠하다 쪼개진 계획(블록 여러 개)도 있음
  const plans = d.id ? await w.plans(base.id) : [];
  const oldAnchor = base.dateType === "DAY" ? (base.startDate ?? today) : today;
  const planDate = isRepeating ? (occ ? (occ.movedTo ?? occ.date) : null) : oldAnchor;
  const dayPlans = planDate ? plans.filter((b) => b.date === planDate).sort((a, b) => a.startMin - b.startMin) : [];
  const block = dayPlans[0];
  // 반복 할일: 그 회차에 칠한 블록이 있으면 그것, 지웠으면 시간 없음, 아니면 반복 규칙의 시간 (폰·카드와 같은 우선순위)
  const erased = isRepeating && planDate != null && !block && (await w.block(repeatBlockId(base.id, planDate)))?.deleted === true;
  const shownStart = block ? block.startMin : isRepeating && !erased ? base.repeatStartMin : null;
  const shownEnd = block ? block.endMin : isRepeating && !erased ? base.repeatEndMin : null;
  // 시간(시작·끝·하루종일)을 직접 바꿨을 때만 allDay 와 계획 블록을 건드림 (폰 EditViewModel.save 와 같음)
  // 웹 화면은 시간이 없으면 allDay 를 켠 채로 보내므로 '시간이 없는 상태'끼리 비교
  // 반복 회차는 규칙의 allDay 가 아니라 그 회차에 보이는 시간으로 '시간 없음'을 판단 (today.ts 의 edit.allDay 와 같음)
  const wasUntimed = isRepeating && occ ? shownStart == null : base.allDay || shownStart == null;
  const timeTouched = !d.id || d.startMin !== (shownStart ?? null) || d.endMin !== (shownEnd ?? null) ||
    (d.allDay || d.startMin == null) !== wasUntimed;

  const task: Task = isRepeating
    ? { ...base, title: d.title.trim(), categoryId: d.categoryId, groupId: d.categoryId ? null : (d.groupId ?? null), memo: d.memo.trim(), isDday: d.isDday, isPinned: d.isDday && base.isPinned }
    : {
        ...base,
        title: d.title.trim(),
        categoryId: d.categoryId,
        groupId: d.categoryId ? null : (d.groupId ?? null),
        memo: d.memo.trim(),
        dateType: d.dateType,
        startDate: someday ? null : d.date,
        endDate: d.dateType === "RANGE" ? d.endDate : null,
        followSince: d.dateType === "FOLLOW" ? (base.followSince ?? today) : null,
        allDay: someday ? false : timeTouched ? d.allDay || d.startMin == null : base.allDay,
        isDday: !someday && d.isDday,
        isPinned: !someday && d.isDday && base.isPinned,
        doneAt,
      };
  await w.put("tasks", task.id, taskData(task));

  const finalSubs = kept.map((s, position) => ({
    sid: s.id && oldSubs.some((o) => o.id === s.id) ? s.id : randomUUID(),
    title: s.title.trim(),
    done: s.done,
    position,
  }));
  for (const f of finalSubs) {
    await w.put("subtasks", f.sid, subtaskData({
      id: f.sid, updatedAt: 0, deleted: false, taskId: task.id, title: f.title, done: !isRepeating && f.done, position: f.position,
    }));
  }
  // 지운 것 + 제목을 비운 기존 세부할일
  const used = new Set(finalSubs.map((f) => f.sid));
  for (const o of oldSubs) if (!used.has(o.id)) await w.put("subtasks", o.id, subtaskData(o), true);

  if (occ) {
    const ids = finalSubs.filter((f) => f.done).map((f) => f.sid);
    await w.put("occurrences", occ.id, occurrenceData({ ...occ, doneAt, doneSubtasks: ids.join(",") }));
  }

  if (isRepeating) {
    // 반복 규칙의 시간은 반복 설정을 만들거나 고칠 때(폰)만 바뀜. 웹에서 바꾼 시간은 그 회차의 계획 블록에 저장
    if (planDate && timeTouched) {
      if (d.startMin != null && !d.allDay) {
        const next: TimeBlock = block ?? { id: repeatBlockId(base.id, planDate), updatedAt: 0, deleted: false, kind: "PLAN", date: planDate, startMin: d.startMin, endMin: null, taskId: task.id, categoryId: null };
        await w.put("time_blocks", next.id, blockData({ ...next, date: planDate, startMin: d.startMin, endMin: d.endMin }));
      } else {
        // 그 회차만 시간 없음. 규칙에 시간이 있으면 '지움' 표식을 남겨야 규칙 시간이 다시 안 나옴
        for (const b of dayPlans) await w.put("time_blocks", b.id, blockData(b), true);
        if (base.repeatStartMin != null) {
          const markerId = repeatBlockId(base.id, planDate);
          await w.put("time_blocks", markerId, blockData({
            id: markerId, updatedAt: 0, deleted: true, kind: "PLAN", date: planDate,
            startMin: base.repeatStartMin, endMin: base.repeatEndMin, taskId: base.id, categoryId: null,
          }), true);
        }
      }
    }
  } else {
    const anchor = d.dateType === "DAY" || !d.id ? d.date : today;
    if (!timeTouched) {
      // 시간은 그대로. 하루 할일의 날짜를 옮겼으면 계획 블록도 같이 옮김
      if (d.dateType === "DAY" && !someday) {
        for (const b of dayPlans.filter((x) => x.date !== anchor)) await w.put("time_blocks", b.id, blockData({ ...b, date: anchor }));
      }
    } else if (d.startMin != null && !someday && !d.allDay) {
      const next: TimeBlock = block ?? { id: randomUUID(), updatedAt: 0, deleted: false, kind: "PLAN", date: anchor, startMin: d.startMin, endMin: null, taskId: task.id, categoryId: null };
      await w.put("time_blocks", next.id, blockData({ ...next, date: anchor, startMin: d.startMin, endMin: d.endMin }));
    } else {
      // 시간을 비우거나 하루종일로 바꾸면 그날 계획 블록 전체를 정리
      for (const b of dayPlans) await w.put("time_blocks", b.id, blockData(b), true);
    }
  }
}
