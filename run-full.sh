#!/usr/bin/env bash
# Docker + backend (local) + frontend dev server
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
export PATH="${HOME}/.docker/bin:/usr/local/bin:/opt/homebrew/bin:${PATH}"

echo "==> Docker"
cd "${ROOT}"
docker compose up -d

echo "==> Backend (background on :8080)"
source "${ROOT}/env.sh"
cd "${ROOT}/backend"
if ! curl -sf http://127.0.0.1:8080/actuator/health >/dev/null 2>&1; then
  ./gradlew bootRun --no-daemon --args='--spring.profiles.active=local' &
  echo $! > "${ROOT}/.backend.pid"
  for _ in $(seq 1 30); do
    curl -sf http://127.0.0.1:8080/actuator/health >/dev/null && break
    sleep 2
  done
fi

echo "==> Frontend (foreground on :3000)"
cd "${ROOT}/frontend"
if [[ ! -d node_modules ]]; then
  npm install
fi
exec npm run dev