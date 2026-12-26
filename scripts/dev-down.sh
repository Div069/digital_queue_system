#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PIDFILE="${TMPDIR:-/tmp}/dq-backend.pid"
if [[ -f "$PIDFILE" ]]; then
  kill "$(cat "$PIDFILE")" 2>/dev/null || true
  rm -f "$PIDFILE"
fi
lsof -ti:8080 | xargs kill -9 2>/dev/null || true
cd "${ROOT}"
docker compose down
echo "Stopped API + Docker stack."