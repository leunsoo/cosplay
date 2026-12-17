#!/usr/bin/env bash
# 백엔드 전체 검증: 단위·통합 테스트 → 실제 MySQL로 서버 기동 → 프론트 Zod 스키마로 계약 검증
# 사전 조건: MySQL이 떠 있어야 함 (docker compose up -d 또는 로컬 MySQL, DB_URL/DB_USERNAME/DB_PASSWORD로 지정)
set -euo pipefail
SERVER_DIR="$(cd "$(dirname "$0")/.." && pwd)"
ROOT_DIR="$(cd "$SERVER_DIR/.." && pwd)"
PORT="${PORT:-8080}"
LOG="$SERVER_DIR/build/verify-server.log"

echo "[1/3] 단위·통합 테스트"
(cd "$SERVER_DIR" && ./gradlew test --no-daemon -q)

echo "[2/3] MySQL로 서버 기동 (Flyway 마이그레이션 + 데모 시드)"
(cd "$SERVER_DIR" && ./gradlew bootJar --no-daemon -q)
mkdir -p "$SERVER_DIR/build"
STORAGE_LOCAL_DIR="$SERVER_DIR/build/verify-uploads" java -jar "$SERVER_DIR"/build/libs/llowa-server-*.jar \
  --spring.profiles.active=local --server.port="$PORT" > "$LOG" 2>&1 &
SERVER_PID=$!
trap 'kill $SERVER_PID 2>/dev/null || true' EXIT

for i in $(seq 1 60); do
  if curl -sf "http://localhost:$PORT/api/v1/banners" > /dev/null; then break; fi
  if ! kill -0 $SERVER_PID 2>/dev/null; then echo "서버 기동 실패:"; tail -50 "$LOG"; exit 1; fi
  sleep 1
done
curl -sf "http://localhost:$PORT/api/v1/banners" > /dev/null || { echo "서버 응답 없음"; tail -50 "$LOG"; exit 1; }

echo "[3/3] 프론트 계약 테스트"
(cd "$ROOT_DIR" && CONTRACT_API_BASE_URL="http://localhost:$PORT" npm run -s test:contract)
echo "검증 완료"
