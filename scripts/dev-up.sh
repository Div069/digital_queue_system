#!/usr/bin/env bash
# Docker + API on http://127.0.0.1:8080 — run once when you start working.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export PATH="${HOME}/.docker/bin:/usr/local/bin:/opt/homebrew/bin:${PATH}"
cd "${ROOT}"
source "${ROOT}/env.sh"

echo "→ Docker (postgres, redis, kafka)…"
docker compose up -d

echo "→ Building backend jar…"
cd "${ROOT}/backend"
./gradlew bootJar -q

JAR="${ROOT}/backend/build/libs/digital-queue-backend.jar"
LOG="${TMPDIR:-/tmp}/dq-boot.log"
PIDFILE="${TMPDIR:-/tmp}/dq-backend.pid"

if lsof -iTCP:8080 -sTCP:LISTEN >/dev/null 2>&1; then
  echo "✓ Already listening on 8080"
else
  echo "→ Starting API (log: ${LOG})…"
  nohup "${JAVA_HOME}/bin/java" -jar "$JAR" --spring.profiles.active=local >>"$LOG" 2>&1 &
  echo $! >"$PIDFILE"
  disown 2>/dev/null || true
fi

echo -n "→ Waiting for health"
for i in $(seq 1 30); do
  if curl -sf http://127.0.0.1:8080/actuator/health >/dev/null 2>&1; then
    echo " OK"
    echo ""
    echo "Open: http://127.0.0.1:8080/ui/index.html#/"
    exit 0
  fi
  echo -n "."
  sleep 2
done
echo ""
echo "✗ API did not start in time. Tail log: tail -50 ${LOG}"
exit 1