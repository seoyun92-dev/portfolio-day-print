import { randomUUID } from "node:crypto";
import { z } from "zod";
import type { Db } from "./db";
import { isDate } from "./dates";
import {
  addRow, blockData, emptySnapshot, occurrenceData, subtaskData, taskData,
  type Occurrence, type Subtask, type Task, type TimeBlock,
} from "./model";
import { repeats } from "./repeat";
import { checkedIds, newOccurrence, occurrenceId } from "./today";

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

export const actionSchema = z.discriminatedUnion("type", [
  z.object({ type: z.literal("toggle"), taskId: id, occDate: day.nullable() }),
  z.object({ type: z.literal("subtask"), taskId: id, occDate: day.nullable(), subtaskId: id }),
  z.object({ type: z.literal("save"), draft: draftSchema }),
  z.object({ type: z.literal("skip"), taskId: id, occDate: day }),
  z.object({ type: z.literal("delete"), taskId: id }),
]);

export type Action = z.infer<typeof actionSchema>;
export type Draft = z.infer<typeof draftSchema>;

export class NotFoundError extends Error {}

type Tbl = "tasks" | "subtasks" | "occurrences" | "time_blocks";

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
        allDay: !someday && (d.allDay || d.startMin == null),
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

  if (!isRepeating) {
    // 계획 시간: 하루 할일은 그날, 기간·따라오는 할일은 오늘 것
    const plans = d.id ? await w.plans(base.id) : [];
    const oldAnchor = base.dateType === "DAY" ? (base.startDate ?? today) : today;
    const block = plans.filter((b) => b.date === oldAnchor).sort((a, b) => a.startMin - b.startMin)[0];
    if (d.startMin != null && !someday && !d.allDay) {
      const anchor = d.dateType === "DAY" || !d.id ? d.date : today;
      const next: TimeBlock = block ?? { id: randomUUID(), updatedAt: 0, deleted: false, kind: "PLAN", date: anchor, startMin: d.startMin, endMin: null, taskId: task.id, categoryId: null };
      await w.put("time_blocks", next.id, blockData({ ...next, date: anchor, startMin: d.startMin, endMin: d.endMin }));
    } else if (block) {
      await w.put("time_blocks", block.id, blockData(block), true);
    }
  }
}
