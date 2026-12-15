# DayPrint 서버

폰 앱과 PC 웹앱이 데이터를 맞추는 서버 (Next.js). 동기화 API와 PC 웹앱을 함께 맡는다.

## 동기화 API

모든 요청에 `Authorization: Bearer <토큰>` 이 필요하다.

- `POST /api/sync/push` — `{ rows: [{ table, id, updatedAt, deleted, data }] }` (최대 500개). 같은 행은 `updatedAt` 이 더 큰 쪽만 남김. → `{ accepted, ignored }`
- `GET /api/sync/pull?since=<seq>&limit=<n>` — 서버 번호(`seq`)가 `since` 보다 큰 행을 순서대로. → `{ rows, nextSince, hasMore }`. `hasMore` 가 true 면 `nextSince` 로 바로 한 번 더
- `GET /api/health`

## 홈서버에 올리기 (Docker)

```
cd server
cp .env.example .env     # POSTGRES_PASSWORD, SYNC_TOKENS 채우기 (openssl rand -hex 32 로 만든 값)
docker compose up -d --build
curl localhost:3100/api/health    # {"ok":true}
```

- 앱은 이 PC의 `127.0.0.1:3100` 에서만 열린다. 밖에는 Cloudflare 터널로 연다 (호스트 → `http://localhost:3100`)
- DB 는 밖으로 열지 않고, 데이터는 `dayprint-sync-db` 볼륨에 남는다
- 폰 설정 → 동기화에 `https://<터널 호스트>` 와 토큰을 넣는다

## 개발 실행

```
cp .env.example .env   # DATABASE_URL, SYNC_TOKENS 채우기
npm install
npm run dev
npm test               # 동기화 규칙 테스트 (메모리 PostgreSQL)
```

테이블은 첫 요청 때 자동으로 만들어진다 (`src/lib/db.ts`).
