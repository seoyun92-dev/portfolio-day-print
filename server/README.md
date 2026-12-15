# DayPrint 서버

폰 앱과 PC 웹앱이 데이터를 맞추는 서버 (Next.js). 동기화 API와 PC 웹앱을 함께 맡는다.

## 동기화 API

모든 요청에 `Authorization: Bearer <토큰>` 이 필요하다.

- `POST /api/sync/push` — `{ rows: [{ table, id, updatedAt, deleted, data }] }` (최대 500개). 같은 행은 `updatedAt` 이 더 큰 쪽만 남김. → `{ accepted, ignored }`
- `GET /api/sync/pull?since=<seq>&limit=<n>` — 서버 번호(`seq`)가 `since` 보다 큰 행을 순서대로. → `{ rows, nextSince, hasMore }`. `hasMore` 가 true 면 `nextSince` 로 바로 한 번 더
- `GET /api/health`

## 실행

```
cp .env.example .env   # DATABASE_URL, SYNC_TOKENS 채우기
npm install
npm run dev
npm test               # 동기화 규칙 테스트 (메모리 PostgreSQL)
```

테이블은 첫 요청 때 자동으로 만들어진다 (`src/lib/db.ts`).
