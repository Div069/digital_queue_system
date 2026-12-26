#!/usr/bin/env bash
# API only (Docker already running). Prefer: ./scripts/dev-up.sh
set -euo pipefail
exec "$(cd "$(dirname "$0")" && pwd)/dev-up.sh"