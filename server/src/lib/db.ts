import { Pool } from "pg";

// 서버가 쓰는 DB 입구. 실제 서버는 pg, 테스트는 pglite 로 같은 SQL 을 돌린다
export interface Db {
  query<T = Record<string, unknown>>(sql: string, params?: unknown[]): Promise<{ rows: T[] }>;
  transaction<R>(fn: (tx: Db) => Promise<R>): Promise<R>;
}

// 동기화 데이터는 표 7개를 한 테이블에 JSON 으로 저장한다 (폰 DB 구조가 바뀌어도 서버는 그대로)
// seq: 서버가 붙이는 번호. 폰은 시각이 아니라 이 번호로 "어디까지 받았는지"를 기억한다
export const SCHEMA_STATEMENTS = [
  `CREATE SEQUENCE IF NOT EXISTS sync_seq`,
`CREATE TABLE IF NOT EXISTS sync_rows (
  user_id    text    NOT NULL,
  tbl        text    NOT NULL,
  id         text    NOT NULL,
  data       jsonb   NOT NULL,
  updated_at bigint  NOT NULL,
  deleted    boolean NOT NULL DEFAULT false,
  seq        bigint  NOT NULL,
  PRIMARY KEY (user_id, tbl, id)
)`,
`CREATE INDEX IF NOT EXISTS sync_rows_user_seq ON sync_rows (user_id, seq)`,
];

export async function ensureSchema(db: Db): Promise<void> {
  for (const sql of SCHEMA_STATEMENTS) await db.query(sql);
}

function fromPool(pool: Pool): Db {
  return {
    query: (sql, params) => pool.query(sql, params as unknown[]) as never,
    async transaction(fn) {
      const client = await pool.connect();
      const tx: Db = {
        query: (sql, params) => client.query(sql, params as unknown[]) as never,
        transaction: (inner) => inner(tx), // 이미 트랜잭션 안
      };
      try {
        await client.query("BEGIN");
        const result = await fn(tx);
        await client.query("COMMIT");
        return result;
      } catch (e) {
        await client.query("ROLLBACK");
        throw e;
      } finally {
        client.release();
      }
    },
  };
}

let ready: Promise<Db> | null = null;

// 첫 요청 때 연결하고 테이블을 만든다
export function getDb(): Promise<Db> {
  if (!ready) {
    ready = (async () => {
      const url = process.env.DATABASE_URL;
      if (!url) throw new Error("DATABASE_URL 이 없습니다");
      const db = fromPool(new Pool({ connectionString: url }));
      await ensureSchema(db);
      return db;
    })();
    ready.catch(() => (ready = null));
  }
  return ready;
}
