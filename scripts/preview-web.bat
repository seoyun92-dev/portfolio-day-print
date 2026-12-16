@echo off
chcp 65001 >nul
setlocal
title DayPrint PC 웹앱 미리보기
rem ----------------------------------------------------------------------
rem  더블클릭 한 번으로 PC 웹앱을 임시 DB(Docker)에 연결해 미리 봅니다.
rem  - 임시 DB(dp-temp, 5433번)만 사용합니다. 실서버 DB·폰 데이터에는 아무것도 쓰지 않습니다.
rem  - server\.env 에 실서버 DB 주소가 있어도, 이 창에서 설정한 값이 우선입니다.
rem  - 끝낼 때는 이 창에서 Ctrl+C (또는 아무 키)를 누르세요. 임시 DB도 같이 지워집니다.
rem ----------------------------------------------------------------------

set "SERVER=%~dp0..\server"
if not exist "%SERVER%\package.json" (
  echo [오류] server 폴더를 찾지 못했어요: %SERVER%
  pause
  exit /b 1
)

docker info >nul 2>&1
if errorlevel 1 (
  echo [안내] Docker Desktop 이 꺼져 있거나 설치되어 있지 않아요.
  echo        Docker Desktop 을 켠 뒤, 고래 아이콘이 안정될 때까지 기다렸다가 다시 실행해 주세요.
  pause
  exit /b 1
)

echo [1/4] 임시 DB 준비 중...
docker rm -f dp-temp >nul 2>&1
docker run --rm -d --name dp-temp -e POSTGRES_USER=dayprint -e POSTGRES_PASSWORD=temp -e POSTGRES_DB=dayprint -p 5433:5432 postgres:16-alpine >nul
if errorlevel 1 (
  echo [오류] 임시 DB를 띄우지 못했어요. 5433번 포트를 쓰는 다른 프로그램이 있는지 확인해 주세요.
  pause
  exit /b 1
)

set /a TRIES=0
:waitdb
docker exec dp-temp psql -h 127.0.0.1 -U dayprint -d dayprint -c "select 1" >nul 2>&1
if not errorlevel 1 goto dbready
set /a TRIES+=1
if %TRIES% geq 60 (
  echo [오류] 임시 DB가 60초 안에 준비되지 않았어요.
  docker rm -f dp-temp >nul 2>&1
  pause
  exit /b 1
)
timeout /t 1 /nobreak >nul
goto waitdb
:dbready

echo [2/4] 패키지 확인 중...
cd /d "%SERVER%"
if not exist node_modules (
  call npm install
  if errorlevel 1 (
    echo [오류] npm install 에 실패했어요.
    docker rm -f dp-temp >nul 2>&1
    pause
    exit /b 1
  )
)

rem 이 창에서만 유효한 환경변수 (server\.env 보다 우선)
set "DATABASE_URL=postgresql://dayprint:temp@localhost:5433/dayprint"
set "SYNC_TOKENS=test:me"

echo [3/4] 서버가 뜨면 예시 데이터를 넣고 브라우저를 엽니다...
start "" /min powershell -NoProfile -Command "for($i=0;$i -lt 120;$i++){ try{ Invoke-WebRequest -UseBasicParsing http://localhost:3200/api/health | Out-Null; break }catch{ Start-Sleep 1 } }; node '%~dp0seed-sample.mjs'; Start-Process 'http://localhost:3200/'"

echo.
echo ============================================================
echo  DayPrint PC 웹앱 미리보기  -  http://localhost:3200/
echo  로그인 창에 토큰으로  test  를 입력하세요.
echo  임시 DB만 쓰므로 실제 데이터와 폰에는 영향이 없어요.
echo  끝내려면 이 창에서 Ctrl+C 를 누르세요.
echo ============================================================
echo.
echo [4/4] 서버 실행 중...
call npm run dev -- -p 3200

echo.
echo 임시 DB 정리 중...
docker rm -f dp-temp >nul 2>&1
echo 끝났어요.
pause
