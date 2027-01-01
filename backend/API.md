# REST API (local profile)

Demo queue: `22222222-2222-4222-8222-222222222222`  
Demo counter: `33333333-3333-4333-8333-333333333333`  
Staff auth: **staff** / **staff-dev** (HTTP Basic)

## Customer

```bash
# Join
curl -s -X POST "http://127.0.0.1:8080/api/v1/queues/22222222-2222-4222-8222-222222222222/tokens" \
  -H 'Content-Type: application/json' \
  -d '{"displayName":"Alex","phone":"9876543210"}'

# Status (save accessSecret from enroll)
curl -s "http://127.0.0.1:8080/api/v1/tokens/{tokenId}" \
  -H "X-Customer-Access-Secret: {accessSecret}"

# Cancel
curl -s -X POST "http://127.0.0.1:8080/api/v1/tokens/{tokenId}/cancel" \
  -H "X-Customer-Access-Secret: {accessSecret}"

# Public board: numbers, counters and waits only, no names or notes
curl -s "http://127.0.0.1:8080/api/v1/queues/22222222-2222-4222-8222-222222222222/display"

# Same public board, live (SSE)
curl -N "http://127.0.0.1:8080/api/v1/queues/22222222-2222-4222-8222-222222222222/stream"
```

## Staff

```bash
curl -s -u staff:staff-dev \
  "http://127.0.0.1:8080/api/v1/staff/queues/22222222-2222-4222-8222-222222222222/board"

curl -s -u staff:staff-dev -X POST \
  "http://127.0.0.1:8080/api/v1/staff/queues/22222222-2222-4222-8222-222222222222/call-next" \
  -H 'Content-Type: application/json' \
  -d '{"counterId":"33333333-3333-4333-8333-333333333333"}'

curl -s -u staff:staff-dev -X POST \
  "http://127.0.0.1:8080/api/v1/staff/tokens/{tokenId}/verify"

curl -s -u staff:staff-dev -X POST \
  "http://127.0.0.1:8080/api/v1/staff/tokens/{tokenId}/served"
```

## Pipeline

- **Postgres** — source of truth; **SKIP LOCKED** call-next
- **Outbox** → **Kafka** (`queue.events`) every 2s
- **Kafka consumer** — refreshes Redis projection
- **Redis** — waiting ZSET + `queue_version`
- **SSE** — board + 15s heartbeat