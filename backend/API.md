# REST API (local profile)

Demo queue: `22222222-2222-4222-8222-222222222222`  
Demo counter: `33333333-3333-4333-8333-333333333333`  
Staff auth: **staff** / **staff-dev** (HTTP Basic)

Each login belongs to one business. Ids from another business return 404.

## Businesses

```bash
# Create a business and its owner (draft until it goes live). type: CAFE, SALON, MART or OTHER
curl -s -X POST "http://127.0.0.1:8080/api/v1/signup" \
  -H 'Content-Type: application/json' \
  -d '{"inviteCode":"local-invite","username":"asha","password":"change-this","businessName":"Blue Cafe","type":"CAFE","timezone":"Asia/Kolkata"}'

# Public page: questions, choices and the queue id to join
curl -s "http://127.0.0.1:8080/api/v1/businesses/blue-cafe"
```

Signed in (HTTP Basic):

| Request | Who | What |
|---|---|---|
| `GET /api/v1/staff/me` | Owner, staff | Account, business and queue id |
| `GET /api/v1/admin/business` | Owner | Questions, counters, staff |
| `PUT /api/v1/admin/business` | Owner | Name and how visits run |
| `PUT /api/v1/admin/business/questions` | Owner | Replace all questions and choices |
| `PUT /api/v1/admin/business/counters` | Owner | Replace all counters and what they handle |
| `POST /api/v1/admin/business/go-live` | Owner | Publish the page |
| `POST /api/v1/admin/business/accepting` | Owner | Stop or restart new tickets |
| `POST /api/v1/admin/staff`, `DELETE /api/v1/admin/staff/{id}` | Owner | Staff logins |

## Customer

```bash
# Join
curl -s -X POST "http://127.0.0.1:8080/api/v1/queues/22222222-2222-4222-8222-222222222222/tokens" \
  -H 'Content-Type: application/json' \
  -d '{"displayName":"Alex","phone":"9876543210","serviceNote":"Haircut"}'
# With questions set up, also send "choices":[{"choiceId":"...","quantity":1}]
# A number that already has an active ticket gets 409 ALREADY_IN_LINE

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
  "http://127.0.0.1:8080/api/v1/staff/verify-code" \
  -H 'Content-Type: application/json' -d '{"code":"ABCD2345"}'

# Called customer without a code, service finished, or customer didn't come
curl -s -u staff:staff-dev -X POST "http://127.0.0.1:8080/api/v1/staff/tokens/{tokenId}/arrive"
curl -s -u staff:staff-dev -X POST "http://127.0.0.1:8080/api/v1/staff/tokens/{tokenId}/finish"
curl -s -u staff:staff-dev -X POST "http://127.0.0.1:8080/api/v1/staff/tokens/{tokenId}/no-show"
```

## Pipeline

- **Postgres** — source of truth; **SKIP LOCKED** call-next
- **Outbox** → **Kafka** (`queue.events`) every 2s
- **Kafka consumer** — refreshes Redis projection
- **Redis** — waiting ZSET + `queue_version`
- **SSE** — board + 15s heartbeat