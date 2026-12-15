# DayPrint 서버

폰 앱과 PC 웹앱이 데이터를 맞추는 서버 (Next.js). 동기화 API와 PC 웹앱을 함께 맡는다.

## 동기화 API

모든 요청에 `Authorization: Bearer <토큰>` 이 필요하다.

- `POST /api/sync/push` — `{ rows: [{ table, id, updatedAt, deleted, data }] }` (최대 500개). 같은 행은 `updatedAt` 이 더 큰 쪽만 남김. → `{ accepted, ignored }`
- `GET /api/sync/pull?since=<seq>&limit=<n>` — 서버 번호(`seq`)가 `since` 보다 큰 행을 순서대로. → `{ rows, nextSince, hasMore }`. `hasMore` 가 true 면 `nextSince` 로 바로 한 번 더
- `GET /api/health`

## PC 웹앱

`https://<터널 호스트>/` 를 브라우저로 열면 폰 오늘 화면과 같은 한 열이 나온다. 처음에 폰 설정의 토큰을 한 번 입력하면 이 브라우저에 90일 동안 기억된다 (`httpOnly` 쿠키, `SameSite=Strict`).

- 할 수 있는 것: 오늘(또는 이번 주 다른 날) 보기, 체크·세부할일 체크, 할일 추가(제목 + Enter, 상세는 Shift+Enter), 수정·삭제, 카테고리·날짜·시간·D-DAY·메모·세부할일 고치기
- 폰에서만 하는 것: 반복 규칙, 알림, 일·월·년 보기, 통계. 반복 할일은 제목·카테고리·메모·세부할일만 웹에서 고친다
- 웹의 수정도 폰과 같은 `sync_rows` 에 쓰고, 폰은 다음 동기화 때 받아간다. 웹은 30초마다 다시 읽는다
- 계산 규칙(반복·따라오는 할일·세부할일 체크)은 폰 `TodayViewModel`·`EditViewModel`·`Repeat.kt` 를 옮긴 것이라, 폰 쪽 규칙을 바꾸면 `src/lib/today.ts`·`mutate.ts`·`repeat.ts` 도 같이 바꾼다

웹 전용 API (쿠키 또는 `Authorization` 헤더)

- `POST /api/web/login` `{ token }` → 쿠키 설정. 같은 주소에서 1분에 10번까지
- `POST /api/web/logout`
- `GET /api/web/today?date=YYYY-MM-DD&real=YYYY-MM-DD&tz=540` → 그날의 카드 목록·탭·이번 주·D-DAY
- `POST /api/web/act` `{ action: toggle | subtask | save | skip | delete, today }`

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
