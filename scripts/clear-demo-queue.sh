#!/usr/bin/env bash
# Dev-only: clear demo queue pipeline (not used by the app).
set -euo pipefail
QUEUE_ID="${1:-22222222-2222-4222-8222-222222222222}"
export PGPASSWORD=queue
psql -h 127.0.0.1 -U queue -d digitalqueue -v ON_ERROR_STOP=1 <<SQL
UPDATE claim SET active = false, revoked_at = NOW() WHERE active = true;
UPDATE token
SET status = 'SERVED', served_at = COALESCE(served_at, NOW())
WHERE queue_id = '${QUEUE_ID}'::uuid AND status IN ('WAITING', 'CALLED');
SQL
echo "Cleared WAITING/CALLED for queue ${QUEUE_ID}"