import { PGlite } from "@electric-sql/pglite";
import { beforeEach, describe, expect, it } from "vitest";
import { type Db, ensureSchema } from "./db";
import { pullRows, pushRows, type SyncRow } from "./sync";
import { userIdForToken } from "./auth";

// 진짜 PostgreSQL 과 같은 SQL 을 메모리에서 돌린다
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

const task = (id: string, updatedAt: number, extra: Partial<SyncRow> = {}): SyncRow => ({
  table: "tasks",
  id,
  updatedAt,
  deleted: false,
  data: { title: `할일 ${id}`, dateType: "DAY", startDate: "2026-12-15" },
  ...extra,
});

let db: Db;
beforeEach(async () => {
  db = pgliteDb(new PGlite());
  await ensureSchema(db);
});

describe("push / pull", () => {
  it("올린 행을 올린 순서대로 받는다", async () => {
    const r = await pushRows(db, "me", [task("a", 100), task("b", 100), task("c", 100)]);
    expect(r).toEqual({ accepted: 3, ignored: 0 });
    const p = await pullRows(db, "me", 0);
    expect(p.rows.map((x) => x.id)).toEqual(["a", "b", "c"]);
    expect(p.rows[0].data).toMatchObject({ title: "할일 a", startDate: "2026-12-15" });
    expect(p.hasMore).toBe(false);
    expect(p.nextSince).toBe(p.rows[2].seq);
  });

  it("더 최근에 고친 쪽이 이긴다", async () => {
    await pushRows(db, "me", [task("a", 200, { data: { title: "새" } })]);
    const old = await pushRows(db, "me", [task("a", 100, { data: { title: "옛" } })]);
    expect(old).toEqual({ accepted: 0, ignored: 1 });
    const same = await pushRows(db, "me", [task("a", 200, { data: { title: "같은 시각" } })]);
    expect(same).toEqual({ accepted: 0, ignored: 1 });
    const newer = await pushRows(db, "me", [task("a", 300, { data: { title: "최신" } })]);
    expect(newer).toEqual({ accepted: 1, ignored: 0 });
    const p = await pullRows(db, "me", 0);
    expect(p.rows).toHaveLength(1);
    expect(p.rows[0].data).toEqual({ title: "최신" });
    expect(p.rows[0].updatedAt).toBe(300);
  });

  it("고친 행은 seq 가 새로 붙어서 다음 pull 에 나온다", async () => {
    await pushRows(db, "me", [task("a", 100), task("b", 100)]);
    const first = await pullRows(db, "me", 0);
    await pushRows(db, "me", [task("a", 200)]);
    const next = await pullRows(db, "me", first.nextSince);
    expect(next.rows.map((x) => x.id)).toEqual(["a"]);
    expect((await pullRows(db, "me", next.nextSince)).rows).toEqual([]);
  });

  it("삭제 표시도 전달된다", async () => {
    await pushRows(db, "me", [task("a", 100)]);
    await pushRows(db, "me", [task("a", 200, { deleted: true })]);
    const p = await pullRows(db, "me", 0);
    expect(p.rows[0].deleted).toBe(true);
  });

  it("사용자마다 데이터가 나뉜다", async () => {
    await pushRows(db, "me", [task("a", 100)]);
    await pushRows(db, "other", [task("a", 100, { data: { title: "남의 것" } })]);
    expect((await pullRows(db, "me", 0)).rows[0].data).toMatchObject({ title: "할일 a" });
    expect((await pullRows(db, "other", 0)).rows[0].data).toEqual({ title: "남의 것" });
  });

  it("많으면 나눠서 받는다", async () => {
    await pushRows(db, "me", Array.from({ length: 5 }, (_, i) => task(`t${i}`, 100)));
    const p1 = await pullRows(db, "me", 0, 2);
    expect(p1.rows).toHaveLength(2);
    expect(p1.hasMore).toBe(true);
    const p2 = await pullRows(db, "me", p1.nextSince, 2);
    const p3 = await pullRows(db, "me", p2.nextSince, 2);
    expect([...p1.rows, ...p2.rows, ...p3.rows].map((x) => x.id)).toEqual(["t0", "t1", "t2", "t3", "t4"]);
    expect(p3.hasMore).toBe(false);
  });

  it("아무것도 없으면 since 를 그대로 돌려준다", async () => {
    const p = await pullRows(db, "me", 7);
    expect(p).toEqual({ rows: [], nextSince: 7, hasMore: false });
  });
});

describe("토큰", () => {
  const env = "tokenA:me,tokenB:other";
  it("맞는 토큰은 사용자 ID 를 준다", () => {
    expect(userIdForToken("tokenA", env)).toBe("me");
    expect(userIdForToken("tokenB", env)).toBe("other");
  });
  it("틀리거나 없으면 null", () => {
    expect(userIdForToken("nope", env)).toBeNull();
    expect(userIdForToken("", env)).toBeNull();
    expect(userIdForToken("tokenA", undefined)).toBeNull();
  });
});
