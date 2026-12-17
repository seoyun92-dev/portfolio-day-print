import { PGlite } from "@electric-sql/pglite";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { type Db, ensureSchema } from "./db";
import { addDays, mondayOf, toLunar, weekday } from "./dates";
import { applyAction, type Draft } from "./mutate";
import { loadSnapshot } from "./model";
import { LAST_DAY_BIT, matches } from "./repeat";
import { pullRows, pushRows, type SyncRow } from "./sync";
import { buildToday } from "./today";
import { buildMonth } from "./month";

function pgliteDb(pg: PGlite): Db {
  return {
    query: (sql, params) => pg.query(sql, params as unknown[]) as never,
    transaction: (fn) =>
      pg.transaction((t) => {
        const tx: Db = { query: (sql, params) => t.query(sql, params as unknown[]) as never, transaction: (f) => f(tx) };
        return fn(tx);
      }),
  };
}

const TODAY = "2026-12-15"; // 화요일
const NOW = Date.UTC(2026, 11, 15, 3, 0, 0); // 한국 시각 12:00
const TZ = 540;
const U = "me";

const taskBase = {
  categoryId: null, groupId: null, extraCategoryIds: "", title: "", memo: "", dateType: "DAY", startDate: null, endDate: null, followSince: null,
  allDay: false, remindAt: null, isDday: false, isPinned: false, doneAt: null, repeatUnit: "NONE", repeatDays: 0,
  lunar: false, repeatFrom: null, repeatUntil: null, repeatStartMin: null, repeatEndMin: null,
};
const row = (table: SyncRow["table"], id: string, data: object, updatedAt = 1000): SyncRow => ({ table, id, updatedAt, deleted: false, data: data as never });
const task = (id: string, data: object, updatedAt = 1000) => row("tasks", id, { ...taskBase, title: id, ...data }, updatedAt);

// PGlite 는 메모리를 많이 써서 파일당 한 번만 만들고, 테스트마다 표만 비운다
const pg = new PGlite();
let db: Db;
beforeAll(async () => {
  db = pgliteDb(pg);
  await ensureSchema(db);
});
afterAll(() => pg.close());
beforeEach(async () => {
  await pg.query("DELETE FROM sync_rows");
});

const view = async (date = TODAY, real = TODAY) => {
  const monday = mondayOf(date);
  return buildToday(await loadSnapshot(db, U, monday, addDays(monday, 6)), date, real, TZ);
};
const act = (a: Parameters<typeof applyAction>[2]) => applyAction(db, U, a, TODAY, NOW);
const seed = (...rows: SyncRow[]) => pushRows(db, U, rows);

const draft = (extra: Partial<Draft> = {}): Draft => ({
  title: "새 할일", categoryId: null, dateType: "DAY", date: TODAY, endDate: TODAY, allDay: true,
  startMin: null, endMin: null, isDday: false, memo: "", subtasks: [], ...extra,
});

describe("날짜 계산", () => {
  it("요일·주 시작", () => {
    expect(weekday(TODAY)).toBe(2);
    expect(mondayOf(TODAY)).toBe("2026-12-14");
    expect(mondayOf("2026-12-20")).toBe("2026-12-14");
    expect(addDays("2026-12-31", 1)).toBe("2027-01-01");
  });
  it("한국 음력: 2027년 설날은 2월 7일 (중국과 하루 다름)", () => {
    expect(toLunar("2027-02-07")).toMatchObject({ month: 1, day: 1, leap: false });
    expect(toLunar("2027-02-06")).toMatchObject({ month: 12, day: 30 });
  });
});

describe("오늘 화면", () => {
  beforeEach(async () => {
    await seed(
      row("groups", "g1", { name: "이직준비", parentId: null, isRoutine: false, position: 0 }),
      row("groups", "g2", { name: "개인 프로젝트", parentId: "g1", isRoutine: false, position: 1 }),
      row("categories", "c1", { groupId: "g2", name: "DayPrint", color: "#6d4fd6", position: 0, bucketId: null }),
      task("하루종일", { categoryId: "c1", startDate: TODAY, allDay: true }),
      task("저녁", { startDate: TODAY }),
      task("아침", { startDate: TODAY }),
      task("내일", { startDate: addDays(TODAY, 1) }),
      row("time_blocks", "p1", { kind: "PLAN", date: TODAY, startMin: 19 * 60, endMin: 20 * 60 + 30, taskId: "저녁", categoryId: null }),
      row("time_blocks", "p2", { kind: "PLAN", date: TODAY, startMin: 9 * 60, endMin: null, taskId: "아침", categoryId: null }),
    );
  });

  it("그날 할일만, 하루종일 → 시간순", async () => {
    const v = await view();
    expect(v.open.map((i) => i.title)).toEqual(["하루종일", "아침", "저녁"]);
    expect(v.open.map((i) => [i.strong, i.light])).toEqual([["오늘", "하루종일"], ["09:00", ""], ["19:00", "– 20:30"]]);
  });

  it("카테고리·그룹 태그·탭", async () => {
    const v = await view();
    const item = v.open[0];
    expect(item).toMatchObject({ categoryName: "DayPrint", color: "#6d4fd6", tags: ["#이직준비", "#개인프로젝트"] });
    expect(item.groupIds).toContain("g1");
    expect(v.tabs).toEqual([{ id: "g1", name: "이직준비", children: [{ id: "g2", name: "개인 프로젝트" }] }]);
    expect(v.categories).toEqual([{ id: "c1", label: "이직준비 › 개인 프로젝트 › DayPrint", color: "#6d4fd6", name: "DayPrint" }]);
  });

  it("다른 날을 보면 그날 것", async () => {
    expect((await view(addDays(TODAY, 1))).open.map((i) => i.title)).toEqual(["내일"]);
  });

  it("삭제한 할일은 안 보임", async () => {
    await pushRows(db, U, [{ ...task("하루종일", { startDate: TODAY }, 2000), deleted: true }]);
    expect((await view()).open.map((i) => i.title)).toEqual(["아침", "저녁"]);
  });

  it("핀 꽂은 디데이", async () => {
    await seed(task("이직", { startDate: "2027-05-05", isDday: true, isPinned: true }));
    expect((await view()).dday).toEqual({ days: 141, title: "이직" });
  });

  it("주간 하트: 그날 실행한 카테고리 색", async () => {
    await seed(row("time_blocks", "d1", { kind: "DONE", date: "2026-12-14", startMin: 600, endMin: 660, taskId: null, categoryId: "c1" }));
    const v = await view();
    expect(v.week.map((w) => w.date)[0]).toBe("2026-12-14");
    expect(v.week[0].colors).toEqual(["#6d4fd6"]);
  });
});

describe("체크", () => {
  beforeEach(async () => {
    await seed(
      task("t", { startDate: TODAY }),
      row("subtasks", "s1", { taskId: "t", title: "하나", done: false, position: 0 }),
      row("subtasks", "s2", { taskId: "t", title: "둘", done: false, position: 1 }),
    );
  });

  it("할일을 체크하면 세부할일도 모두 따라가고, 다시 누르면 풀림", async () => {
    await act({ type: "toggle", taskId: "t", occDate: null });
    let v = await view();
    expect(v.finished[0]).toMatchObject({ title: "t", done: true, progress: 1 });
    expect(v.finished[0].subtasks.every((s) => s.done)).toBe(true);
    await act({ type: "toggle", taskId: "t", occDate: null });
    v = await view();
    expect(v.open[0].subtasks.some((s) => s.done)).toBe(false);
  });

  it("세부할일을 모두 체크하면 할일도 완료", async () => {
    await act({ type: "subtask", taskId: "t", occDate: null, subtaskId: "s1" });
    let v = await view();
    expect(v.open[0].progress).toBe(0.5);
    await act({ type: "subtask", taskId: "t", occDate: null, subtaskId: "s2" });
    v = await view();
    expect(v.finished.map((i) => i.title)).toEqual(["t"]);
    await act({ type: "subtask", taskId: "t", occDate: null, subtaskId: "s2" });
    expect((await view()).open.map((i) => i.title)).toEqual(["t"]);
  });

  it("서버에 더 미래 시각이 있어도 웹의 수정이 이기고, 폰이 받아갈 수 있음", async () => {
    await seed(task("t", { startDate: TODAY, title: "미래" }, NOW + 10 * 86_400_000));
    const { nextSince } = await pullRows(db, U, 0);
    await act({ type: "toggle", taskId: "t", occDate: null });
    const p = await pullRows(db, U, nextSince);
    const t = p.rows.find((r) => r.table === "tasks" && r.id === "t")!;
    expect(t.updatedAt).toBeGreaterThan(NOW + 10 * 86_400_000);
    expect(t.data.doneAt).toBe(NOW);
  });

  it("없는 할일은 NotFound", async () => {
    await expect(act({ type: "toggle", taskId: "없음", occDate: null })).rejects.toThrow("찾을 수 없어요");
  });
});

describe("반복 할일", () => {
  // 매주 월·화·수 (1+2+4)
  const weekly = () => task("운동", { startDate: "2026-12-07", repeatUnit: "WEEKLY", repeatDays: 7, repeatFrom: "2026-12-07", repeatStartMin: 7 * 60, repeatEndMin: 8 * 60 });

  it("규칙에 맞는 날만, 시간은 할일에서", async () => {
    await seed(weekly());
    expect(matches((await loadSnapshot(db, U, "2026-12-01", "2026-12-31")).tasks[0], "2026-12-16")).toBe(true);
    const v = await view();
    // 이번 주 화요일 회차 + 아직 안 한 앞선 회차(월 12/7, 화 12/8, 수 12/9, 월 12/14) 가 오늘로 따라옴
    expect(v.open.map((i) => i.occDate)).toEqual(["2026-12-07", "2026-12-08", "2026-12-09", "2026-12-14", "2026-12-15"]);
    const today = v.open.find((i) => i.occDate === TODAY)!;
    expect([today.strong, today.light, today.repeat]).toEqual(["07:00", "– 08:00", "매주"]);
    expect(v.open[0]).toMatchObject({ strong: "12.7 회차", light: "8일 밀림" });
  });

  it("체크하면 그 회차만 끝남", async () => {
    await seed(weekly());
    await act({ type: "toggle", taskId: "운동", occDate: TODAY });
    const v = await view();
    expect(v.finished.map((i) => i.occDate)).toEqual([TODAY]);
    expect(v.open).toHaveLength(4);
    const p = await pullRows(db, U, 0);
    expect(p.rows.find((r) => r.table === "occurrences")!.id).toBe(`운동:${TODAY}`);
  });

  it("이번 회차만 삭제", async () => {
    await seed(weekly());
    await act({ type: "skip", taskId: "운동", occDate: "2026-12-07" });
    expect((await view()).open.map((i) => i.occDate)).not.toContain("2026-12-07");
  });

  it("매년 음력", async () => {
    await seed(task("설날", { startDate: "2026-02-17", repeatUnit: "YEARLY", lunar: true }));
    const t = (await loadSnapshot(db, U, "2027-01-01", "2027-12-31")).tasks[0];
    expect(matches(t, "2027-02-07")).toBe(true);
    expect(matches(t, "2027-02-06")).toBe(false);
  });
});

describe("추가·수정·삭제", () => {
  it("빠른 추가: 날짜만 있는 하루종일 할일", async () => {
    await act({ type: "save", draft: draft({ title: "  이력서 마무리 " }) });
    const v = await view();
    expect(v.open[0]).toMatchObject({ title: "이력서 마무리", strong: "오늘", light: "하루종일" });
  });

  it("카테고리·시간·세부할일·메모를 넣어 추가", async () => {
    await seed(
      row("groups", "g1", { name: "이직준비", parentId: null, isRoutine: false, position: 0 }),
      row("categories", "c1", { groupId: "g1", name: "알고리즘", color: "#2f9e6b", position: 0, bucketId: null }),
    );
    await act({
      type: "save",
      draft: draft({
        title: "문제 풀기", categoryId: "c1", allDay: false, startMin: 14 * 60, endMin: 16 * 60, memo: "3문제",
        subtasks: [{ title: "하나", done: true }, { title: "", done: false }, { title: "둘", done: false }],
      }),
    });
    const i = (await view()).open[0];
    expect(i).toMatchObject({ title: "문제 풀기", categoryName: "알고리즘", strong: "14:00", light: "– 16:00", memo: "3문제", progress: 0.5 });
    expect(i.subtasks.map((s) => s.title)).toEqual(["하나", "둘"]);
  });

  it("카테고리 없이 그룹만 골라 추가: 그 그룹 탭에 보이고, 카테고리를 고르면 그룹 값은 지워짐", async () => {
    await seed(
      row("groups", "g1", { name: "이직준비", parentId: null, isRoutine: false, position: 0 }),
      row("categories", "c1", { groupId: "g1", name: "알고리즘", color: "#2f9e6b", position: 0, bucketId: null }),
    );
    await act({ type: "save", draft: draft({ title: "그룹만", groupId: "g1" }) });
    const i = (await view()).open[0];
    expect(i).toMatchObject({ title: "그룹만", categoryId: null, groupId: "g1", tags: ["#이직준비"] });
    expect(i.groupIds).toContain("g1");
    await act({ type: "save", draft: draft({ id: i.taskId, title: "그룹만", groupId: "g1", categoryId: "c1" }) });
    expect((await view()).open[0]).toMatchObject({ categoryId: "c1", groupId: null });
  });

  it("수정: 제목·날짜·시간 해제·세부할일 삭제", async () => {
    await act({ type: "save", draft: draft({ title: "A", allDay: false, startMin: 600, endMin: null, subtasks: [{ title: "x", done: false }, { title: "y", done: false }] }) });
    const first = (await view()).open[0];
    const snap = await loadSnapshot(db, U, TODAY, TODAY);
    const sx = snap.subtasks.find((s) => s.title === "x")!;
    await act({
      type: "save",
      draft: draft({
        id: first.taskId, title: "B", date: addDays(TODAY, 2), endDate: addDays(TODAY, 2), allDay: true,
        subtasks: [{ id: sx.id, title: "x", done: false }],
      }),
    });
    expect((await view()).open).toHaveLength(0);
    const v2 = await view(addDays(TODAY, 2));
    expect(v2.open[0]).toMatchObject({ title: "B", light: "하루종일" });
    expect(v2.open[0].subtasks.map((s) => s.title)).toEqual(["x"]);
    // 시간 블록은 삭제 표시됨 → 다시 읽어도 시간 없음
    const rows = (await pullRows(db, U, 0)).rows.filter((r) => r.table === "time_blocks");
    expect(rows.every((r) => r.deleted)).toBe(true);
  });

  it("세부할일을 모두 체크한 채로 저장하면 완료", async () => {
    await act({ type: "save", draft: draft({ subtasks: [{ title: "x", done: true }] }) });
    expect((await view()).finished).toHaveLength(1);
  });

  it("기간 할일", async () => {
    await act({ type: "save", draft: draft({ title: "휴가", dateType: "RANGE", date: "2026-12-14", endDate: "2026-12-18" }) });
    expect((await view()).open[0]).toMatchObject({ title: "휴가", strong: "12.14 – 12.18" });
    expect((await view("2026-12-19")).open).toHaveLength(0);
  });

  it("언젠가(따라오는 할일)는 끝낼 때까지 오늘에 따라옴", async () => {
    await act({ type: "save", draft: draft({ title: "정리", dateType: "FOLLOW" }) });
    expect((await view()).open[0]).toMatchObject({ title: "정리", strong: "1일째", light: "따라오는 중" });
    expect((await view("2026-12-17", "2026-12-17")).open[0].strong).toBe("3일째");
  });

  it("반복 할일 수정: 규칙 값을 안 보내거나 그대로면 규칙 유지", async () => {
    await seed(task("운동", { startDate: "2026-12-07", repeatUnit: "WEEKLY", repeatDays: 7, repeatFrom: "2026-12-07" }));
    await act({ type: "save", draft: draft({ id: "운동", title: "운동 2", date: "2026-12-07", occDate: TODAY, subtasks: [] }) });
    const t = (await loadSnapshot(db, U, TODAY, TODAY)).tasks[0];
    expect(t).toMatchObject({ title: "운동 2", repeatUnit: "WEEKLY", repeatDays: 7, startDate: "2026-12-07", repeatFrom: "2026-12-07" });
  });

  it("반복 규칙을 바꾸면 기준일부터 새로 시작하고, 안 끝낸 옛 회차 기록은 버림", async () => {
    const occ = (date: string, doneAt: number | null) =>
      row("occurrences", `운동:${date}`, { taskId: "운동", date, movedTo: null, doneAt, doneSubtasks: "", skipped: false, canceled: false });
    await seed(
      task("운동", { startDate: "2026-12-07", repeatUnit: "WEEKLY", repeatDays: 7, repeatFrom: "2026-12-07" }),
      occ("2026-12-14", null),
      occ("2026-12-08", 5000),
    );
    await act({
      type: "save",
      draft: draft({ id: "운동", title: "운동", date: "2026-12-07", repeatUnit: "MONTHLY", repeatDays: 1 << 16, occDate: TODAY }),
    });
    const t = (await loadSnapshot(db, U, TODAY, TODAY)).tasks[0];
    expect(t).toMatchObject({ repeatUnit: "MONTHLY", repeatDays: 1 << 16, repeatFrom: TODAY, lunar: false });
    const rows = (await pullRows(db, U, 0)).rows.filter((r) => r.table === "occurrences");
    expect(rows.find((r) => r.id === "운동:2026-12-14")!.deleted).toBe(true);
    expect(rows.find((r) => r.id === "운동:2026-12-08")!.deleted).toBe(false);
  });

  it("이번 회차 날짜: 그 회차만 다른 날로 옮기고, 원래 날짜로 돌리면 옮김 해제", async () => {
    await seed(task("운동", { startDate: "2026-12-07", repeatUnit: "WEEKLY", repeatDays: 7, repeatFrom: "2026-12-07" }));
    const same = { id: "운동", title: "운동", date: "2026-12-07", repeatUnit: "WEEKLY" as const, repeatDays: 7, occDate: TODAY };
    await act({ type: "save", draft: draft({ ...same, occMoveTo: "2026-12-17" }) });
    const find = async () => (await pullRows(db, U, 0)).rows.find((r) => r.table === "occurrences" && r.id === `운동:${TODAY}`)!;
    expect((await find()).data).toMatchObject({ movedTo: "2026-12-17" });
    await act({ type: "save", draft: draft({ ...same, occMoveTo: TODAY }) });
    expect((await find()).data).toMatchObject({ movedTo: null });
  });

  it("새 반복 할일: 매월 마지막 날, 끝나는 날, 규칙 시간", async () => {
    await act({
      type: "save",
      draft: draft({
        title: "월말 정리", repeatUnit: "MONTHLY", repeatDays: LAST_DAY_BIT, repeatUntil: "2027-12-31",
        allDay: false, startMin: 600, endMin: 660,
      }),
    });
    const t = (await loadSnapshot(db, U, TODAY, TODAY)).tasks.find((x) => x.title === "월말 정리")!;
    expect(t).toMatchObject({ repeatUnit: "MONTHLY", repeatDays: LAST_DAY_BIT, repeatUntil: "2027-12-31", repeatFrom: TODAY, repeatStartMin: 600, repeatEndMin: 660, doneAt: null });
    expect(matches(t, "2026-12-31")).toBe(true);
    expect(matches(t, "2026-12-30")).toBe(false);
    expect(matches(t, "2028-01-31")).toBe(false);
  });

  it("반복을 '안 함'으로 바꾸면 일반 하루 할일", async () => {
    await seed(task("운동", { startDate: "2026-12-07", repeatUnit: "WEEKLY", repeatDays: 7, repeatFrom: "2026-12-07", repeatStartMin: 420, repeatEndMin: 480 }));
    await act({ type: "save", draft: draft({ id: "운동", title: "운동", date: TODAY, repeatUnit: "NONE", occDate: TODAY }) });
    const t = (await loadSnapshot(db, U, TODAY, TODAY)).tasks[0];
    expect(t).toMatchObject({ repeatUnit: "NONE", repeatDays: 0, repeatFrom: null, repeatUntil: null, repeatStartMin: null, repeatEndMin: null, startDate: TODAY });
  });

  it("삭제하면 세부할일과 계획 시간도 삭제 표시", async () => {
    await act({ type: "save", draft: draft({ allDay: false, startMin: 600, endMin: 660, subtasks: [{ title: "x", done: false }] }) });
    const id = (await view()).open[0].taskId;
    await act({ type: "delete", taskId: id });
    expect((await view()).open).toHaveLength(0);
    const rows = (await pullRows(db, U, 0)).rows;
    expect(rows.filter((r) => r.deleted).map((r) => r.table).sort()).toEqual(["subtasks", "tasks", "time_blocks"]);
  });
});

describe("타임테이블 칠하기와 월 보기", () => {
  const weeklyRule = () => task("운동", { startDate: "2026-12-07", repeatUnit: "WEEKLY", repeatDays: 7, repeatFrom: "2026-12-07", repeatStartMin: 7 * 60, repeatEndMin: 8 * 60 });
  const blk = (id: string, extra: object = {}) => ({ id, kind: "PLAN" as const, date: TODAY, startMin: 600, endMin: 660, taskId: "A", categoryId: null, deleted: false, ...extra });

  it("패널: 반복 할일의 규칙 시간은 화면용 블록으로 나오고, 칠한 적 있으면 규칙 블록은 빠진다", async () => {
    await seed(weeklyRule());
    let v = await view();
    expect(v.panel.plan).toEqual([expect.objectContaining({ id: `rep:운동:${TODAY}`, startMin: 420, endMin: 480, taskId: "운동" })]);
    expect(v.panel.looks["t:운동"].name).toBe("운동");
    await act({ type: "blocks", blocks: [blk(`rep:운동:${TODAY}`, { startMin: 420, endMin: 450, taskId: "운동" })] });
    v = await view();
    expect(v.panel.plan).toEqual([expect.objectContaining({ id: `rep:운동:${TODAY}`, endMin: 450 })]);
  });

  it("blocks 액션: 칠한 블록이 계획에 나오고, deleted 로 지우면 사라진다", async () => {
    await seed(task("A", { startDate: TODAY }));
    await act({ type: "blocks", blocks: [blk("b1"), blk("b2", { kind: "DONE", startMin: 540, endMin: 570 })] });
    let v = await view();
    expect(v.panel.plan.map((b) => b.id)).toEqual(["b1"]);
    expect(v.panel.done.map((b) => b.id)).toEqual(["b2"]);
    expect(v.open[0].strong).toBe("10:00");
    await act({ type: "blocks", blocks: [blk("b1", { deleted: true })] });
    v = await view();
    expect(v.panel.plan).toEqual([]);
  });

  it("월 보기: 기간·하루종일·시간·따라오는 할일 막대와 줄 배치, 주가 바뀌면 끊김", async () => {
    await seed(
      task("기간", { dateType: "RANGE", startDate: "2026-12-10", endDate: "2026-12-16", allDay: true }),
      task("종일", { startDate: TODAY, allDay: true }),
      task("시간", { startDate: TODAY, allDay: false }),
      task("따라", { dateType: "FOLLOW", followSince: "2026-12-10" }),
    );
    await act({ type: "blocks", blocks: [blk("t1", { taskId: "시간", startMin: 540, endMin: 600 })] });
    const snap = await loadSnapshot(db, U, "2026-11-29", "2027-01-02");
    const m = buildMonth(snap, TODAY, TODAY, TZ);
    expect(m.month).toBe("2026-12");
    expect(m.weeks).toHaveLength(5);
    expect(m.weeks[0].start).toBe("2026-11-29");
    const w2 = m.weeks[1]; // 12.6~12.12
    const w3 = m.weeks[2]; // 12.13~12.19
    const range1 = w2.bars.find((b) => b.taskId === "기간")!;
    const range2 = w3.bars.find((b) => b.taskId === "기간")!;
    expect([range1.col, range1.span, range1.cutR, range1.kind]).toEqual([4, 3, true, "P"]);
    expect([range2.col, range2.span, range2.cutL]).toEqual([0, 4, true]);
    const day = w3.bars.filter((b) => b.taskId !== "기간").map((b) => [b.taskId, b.kind, b.col]);
    expect(day).toEqual([["종일", "A", 2], ["시간", "T", 2], ["따라", "F", 2]]);
    expect(Math.max(...w3.bars.map((b) => b.lane))).toBe(3);
    expect(w3.lanes).toBe(4);
  });
});
