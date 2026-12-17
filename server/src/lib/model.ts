import type { Db } from "./db";
import { isDate } from "./dates";

// 폰 SyncJson.kt 의 data 칸과 같은 모양. 서버는 JSON 그대로 저장하고, 웹은 여기서 읽는다

export type DateType = "DAY" | "RANGE" | "FOLLOW" | "KEEP";
export type RepeatUnit = "NONE" | "DAILY" | "WEEKLY" | "MONTHLY" | "YEARLY";
export type BlockKind = "PLAN" | "DONE";

export interface Meta {
  id: string;
  updatedAt: number;
  deleted: boolean;
}

export interface Group extends Meta { name: string; parentId: string | null; isRoutine: boolean; position: number; color: string | null }
export interface Category extends Meta { groupId: string; name: string; color: string; position: number; bucketId: string | null; paintable?: boolean; icon?: string }
export interface Task extends Meta {
  categoryId: string | null;
  groupId: string | null; // 카테고리 없이 그룹까지만 고른 할일. 카테고리가 있으면 쓰지 않음
  extraCategoryIds: string; // 폰에서 붙이는 보조 카테고리(태그). 웹앱은 화면 없이 그대로 보존만 함
  title: string;
  memo: string;
  dateType: DateType;
  startDate: string | null;
  endDate: string | null;
  followSince: string | null;
  allDay: boolean;
  remindAt: number | null;
  isDday: boolean;
  isPinned: boolean;
  doneAt: number | null;
  canceled: boolean;
  repeatUnit: RepeatUnit;
  repeatDays: number;
  lunar: boolean;
  repeatFrom: string | null;
  repeatUntil: string | null;
  repeatStartMin: number | null;
  repeatEndMin: number | null;
}
export interface Subtask extends Meta { taskId: string; title: string; done: boolean; position: number }
export interface Occurrence extends Meta {
  taskId: string;
  date: string;
  movedTo: string | null;
  doneAt: number | null;
  doneSubtasks: string;
  skipped: boolean;
  canceled: boolean;
}
export interface TimeBlock extends Meta {
  kind: BlockKind;
  date: string;
  startMin: number;
  endMin: number | null;
  taskId: string | null;
  categoryId: string | null;
  title?: string; // 카테고리만으로 칠한 블록의 제목
}

export interface Snapshot {
  groups: Group[];
  categories: Category[]; // 삭제한 것 포함 (지난 기록의 색)
  tasks: Task[];
  subtasks: Subtask[];
  occurrences: Occurrence[];
  blocks: TimeBlock[]; // 삭제한 것 포함 (반복 할일의 시간을 정할 때 필요)
}

export const emptySnapshot = (): Snapshot => ({ groups: [], categories: [], tasks: [], subtasks: [], occurrences: [], blocks: [] });

const str = (v: unknown): string | null => (typeof v === "string" ? v : null);
const date = (v: unknown): string | null => (isDate(v) ? v : null);
const num = (v: unknown): number | null => (typeof v === "number" ? v : null);
const bool = (v: unknown, fallback = false): boolean => (typeof v === "boolean" ? v : fallback);
const int = (v: unknown, fallback = 0): number => (typeof v === "number" ? v : fallback);

// 행 하나를 해당 표의 모델로 바꿔 snapshot 에 넣는다
export function addRow(s: Snapshot, tbl: string, m: Meta, d: Record<string, unknown>): void {
  switch (tbl) {
    case "groups":
      s.groups.push({ ...m, name: str(d.name) ?? "", parentId: str(d.parentId), isRoutine: bool(d.isRoutine), position: int(d.position), color: str(d.color) });
      break;
    case "categories":
      s.categories.push({ ...m, groupId: str(d.groupId) ?? "", name: str(d.name) ?? "", color: str(d.color) ?? "#8c93a1", position: int(d.position), bucketId: str(d.bucketId), paintable: d.paintable === true, icon: str(d.icon) ?? "" });
      break;
    case "tasks":
      s.tasks.push({
        ...m,
        categoryId: str(d.categoryId), groupId: str(d.groupId), extraCategoryIds: str(d.extraCategoryIds) ?? "", title: str(d.title) ?? "", memo: str(d.memo) ?? "",
        dateType: (str(d.dateType) as DateType) ?? "DAY",
        startDate: date(d.startDate), endDate: date(d.endDate), followSince: date(d.followSince),
        allDay: bool(d.allDay), remindAt: num(d.remindAt), isDday: bool(d.isDday), isPinned: bool(d.isPinned),
        doneAt: num(d.doneAt), canceled: bool(d.canceled), repeatUnit: (str(d.repeatUnit) as RepeatUnit) ?? "NONE", repeatDays: int(d.repeatDays),
        lunar: bool(d.lunar), repeatFrom: date(d.repeatFrom), repeatUntil: date(d.repeatUntil),
        repeatStartMin: num(d.repeatStartMin), repeatEndMin: num(d.repeatEndMin),
      });
      break;
    case "subtasks":
      s.subtasks.push({ ...m, taskId: str(d.taskId) ?? "", title: str(d.title) ?? "", done: bool(d.done), position: int(d.position) });
      break;
    case "occurrences":
      s.occurrences.push({
        ...m, taskId: str(d.taskId) ?? "", date: date(d.date) ?? "", movedTo: date(d.movedTo),
        doneAt: num(d.doneAt), doneSubtasks: str(d.doneSubtasks) ?? "", skipped: bool(d.skipped), canceled: bool(d.canceled),
      });
      break;
    case "time_blocks":
      s.blocks.push({
        ...m, kind: (str(d.kind) as BlockKind) ?? "PLAN", date: date(d.date) ?? "", startMin: int(d.startMin),
        endMin: num(d.endMin), taskId: str(d.taskId), categoryId: str(d.categoryId), title: str(d.title) ?? "",
      });
      break;
  }
}

interface RawRow {
  tbl: string;
  id: string;
  data: Record<string, unknown>;
  updated_at: string | number;
  deleted: boolean;
}

// 한 사용자의 모든 행을 읽어 표별로 나눈다. 시간 블록은 필요한 주만 읽는다
export async function loadSnapshot(db: Db, userId: string, blocksFrom: string, blocksTo: string): Promise<Snapshot> {
  const res = await db.query<RawRow>(
    `SELECT tbl, id, data, updated_at, deleted FROM sync_rows
     WHERE user_id = $1 AND (tbl <> 'time_blocks' OR (data->>'date' BETWEEN $2 AND $3))`,
    [userId, blocksFrom, blocksTo],
  );
  const s = emptySnapshot();
  for (const r of res.rows) addRow(s, r.tbl, { id: r.id, updatedAt: Number(r.updated_at), deleted: r.deleted }, r.data);
  s.groups.sort((a, b) => a.position - b.position);
  s.categories.sort((a, b) => a.position - b.position);
  s.subtasks.sort((a, b) => a.position - b.position);
  return s;
}

// ---- 저장: 모델 → 서버 행 (폰 SyncJson.of 와 같은 칸)
export const taskData = (t: Task) => ({
  categoryId: t.categoryId, groupId: t.groupId, extraCategoryIds: t.extraCategoryIds, title: t.title, memo: t.memo, dateType: t.dateType,
  startDate: t.startDate, endDate: t.endDate, followSince: t.followSince, allDay: t.allDay, remindAt: t.remindAt,
  isDday: t.isDday, isPinned: t.isPinned, doneAt: t.doneAt, canceled: t.canceled, repeatUnit: t.repeatUnit, repeatDays: t.repeatDays,
  lunar: t.lunar, repeatFrom: t.repeatFrom, repeatUntil: t.repeatUntil, repeatStartMin: t.repeatStartMin, repeatEndMin: t.repeatEndMin,
});
export const subtaskData = (s: Subtask) => ({ taskId: s.taskId, title: s.title, done: s.done, position: s.position });
export const occurrenceData = (o: Occurrence) => ({
  taskId: o.taskId, date: o.date, movedTo: o.movedTo, doneAt: o.doneAt, doneSubtasks: o.doneSubtasks, skipped: o.skipped, canceled: o.canceled,
});
export const blockData = (b: TimeBlock) => ({
  kind: b.kind, date: b.date, startMin: b.startMin, endMin: b.endMin, taskId: b.taskId, categoryId: b.categoryId, title: b.title ?? "",
});
export const groupData = (g: Group) => ({ name: g.name, parentId: g.parentId, isRoutine: g.isRoutine, position: g.position, color: g.color });
export const categoryData = (c: Category) => ({ groupId: c.groupId, name: c.name, color: c.color, position: c.position, bucketId: c.bucketId, paintable: c.paintable === true, icon: c.icon ?? "" });
