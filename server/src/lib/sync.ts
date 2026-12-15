import { z } from "zod";
import type { Db } from "./db";

// 폰 DB 의 표 이름과 같다
export const TABLES = [
  "groups",
  "categories",
  "stat_buckets",
  "tasks",
  "subtasks",
  "occurrences",
  "time_blocks",
] as const;

export const MAX_ROWS_PER_PUSH = 500;
export const DEFAULT_PULL_LIMIT = 500;

export const rowSchema = z.object({
  table: z.enum(TABLES),
  id: z.string().min(1).max(200),
  updatedAt: z.number().int().nonnegative(),
  deleted: z.boolean(),
  data: z.record(z.string(), z.unknown()),
});

export const pushBodySchema = z.object({
  rows: z.array(rowSchema).max(MAX_ROWS_PER_PUSH),
});

export type SyncRow = z.infer<typeof rowSchema>;
export type PulledRow = SyncRow & { seq: number };

export interface PushResult {
  accepted: number; // 서버에 반영됨
  ignored: number; // 서버에 더 최근 것이 있어서 무시됨
}

// 폰이 올린 행을 저장한다. 같은 행은 updatedAt 이 더 큰 쪽만 남긴다 (같으면 무시)
export async function pushRows(db: Db, userId: string, rows: SyncRow[]): Promise<PushResult> {
  if (rows.length === 0) return { accepted: 0, ignored: 0 };
  return db.transaction(async (tx) => {
    // 같은 사용자의 push 를 한 줄로 세워 seq 순서 = 반영 순서가 되게 한다
    await tx.query("SELECT pg_advisory_xact_lock(hashtext($1))", [userId]);
    let accepted = 0;
    for (const r of rows) {
      const res = await tx.query(
        `INSERT INTO sync_rows (user_id, tbl, id, data, updated_at, deleted, seq)
         VALUES ($1, $2, $3, $4::jsonb, $5, $6, nextval('sync_seq'))
         ON CONFLICT (user_id, tbl, id) DO UPDATE
           SET data = EXCLUDED.data, updated_at = EXCLUDED.updated_at,
               deleted = EXCLUDED.deleted, seq = EXCLUDED.seq
           WHERE sync_rows.updated_at < EXCLUDED.updated_at
         RETURNING 1`,
        [userId, r.table, r.id, JSON.stringify(r.data), r.updatedAt, r.deleted],
      );
      accepted += res.rows.length;
    }
    return { accepted, ignored: rows.length - accepted };
  });
}

export interface PullResult {
  rows: PulledRow[];
  nextSince: number; // 다음에 since 로 보낼 번호
  hasMore: boolean; // true 면 바로 한 번 더 받기
}

// since 보다 큰 seq 의 행을 순서대로 준다
export async function pullRows(
  db: Db,
  userId: string,
  since: number,
  limit: number = DEFAULT_PULL_LIMIT,
): Promise<PullResult> {
  const res = await db.query<{
    tbl: string;
    id: string;
    data: Record<string, unknown>;
    updated_at: string | number;
    deleted: boolean;
    seq: string | number;
  }>(
    `SELECT tbl, id, data, updated_at, deleted, seq FROM sync_rows
     WHERE user_id = $1 AND seq > $2 ORDER BY seq LIMIT $3`,
    [userId, since, limit + 1],
  );
  const hasMore = res.rows.length > limit;
  const rows: PulledRow[] = res.rows.slice(0, limit).map((r) => ({
    table: r.tbl as SyncRow["table"],
    id: r.id,
    data: r.data,
    updatedAt: Number(r.updated_at),
    deleted: r.deleted,
    seq: Number(r.seq),
  }));
  const nextSince = rows.length > 0 ? rows[rows.length - 1].seq : since;
  return { rows, nextSince, hasMore };
}
