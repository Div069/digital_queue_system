#!/usr/bin/env bash
# Start backend in dev mode (no Docker). From: digital-queue-system/
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
source "${ROOT}/env.sh"
cd "${ROOT}/backend"
exec ./gradlew bootRun --no-daemon