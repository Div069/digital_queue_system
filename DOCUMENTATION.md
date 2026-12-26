# Digital Queue and Token Management System — Complete Project Documentation

**Version:** 1.1 (design + learning reference)  
**Audience:** SDE-1 interview preparation; beginner-friendly backend and system design  
**Status:** This document describes the **proposed system design** and **agreed decisions**. Unless explicitly marked as implemented, features are **planned**, not shipped.  
**v1.1:** Incorporates design-review fixes (customer access secret, notifier ordering, claim/no-show consistency, schema, SSE ops, outbox relay locking).

---

## Document map

| Section | Topic |
|--------|--------|
| [1](#1-finalised-technology-stack-locked) | Locked technology stack |
| [2](#2-business-problem-and-project-overview) | Business problem and overview |
| [3](#3-users-and-their-responsibilities) | Users and responsibilities |
| [4](#4-complete-end-to-end-system-workflow) | End-to-end workflows |
| [5](#5-complete-system-architecture) | System architecture |
| [6](#6-detailed-technology-breakdown) | Technology breakdown |
| [7](#7-important-engineering-problems-and-their-solutions) | Engineering problems |
| [8](#8-database-and-data-flow) | Database and data flow |
| [9](#9-token-lifecycle-and-state-management) | Token lifecycle |
| [10](#10-architectural-trade-offs-and-sde-1-interview-preparation) | Trade-offs |
| [11](#11-scalability-reliability-and-failure-scenarios) | Scalability and failures |
| [12](#12-security-and-reliability-considerations) | Security |
| [13](#13-mvp-vs-future-scope) | MVP vs future |
| [14](#14-glossary-of-technical-terms) | Glossary |
| [15](#15-final-project-summary) | Interview summary & Q&A |

---

## 1. Finalised Technology Stack (LOCKED)

This is the **authoritative** stack for this project. Earlier versions of the write-up may mention tools we are **not** using in the first learning path (e.g. ShedLock, Prometheus, Grafana).

```
Spring Boot 3 + Java 21
  JPA · PostgreSQL · Flyway
  Redis (Lettuce — Spring Boot default)
  Kafka · Spring Kafka · Outbox Pattern
  SSE (SseEmitter)
React or Next.js · Tailwind CSS
Docker · Docker Compose
Web Push (Service Worker + VAPID)
QR generation · Claim signing (HMAC / signed tokens)
Spring Security · CORS · Bean Validation
```

### Stack at a glance

| Layer | Technology | Role in this project |
|-------|------------|----------------------|
| API | Spring Boot 3, Java 21 | HTTP API, business rules, scheduling, SSE endpoints |
| Persistence | PostgreSQL, Spring Data JPA, Flyway | Source of truth; schema migrations |
| Cache / live view | Redis | Ordered queue projection, pub/sub, timers, notification dedup |
| Events | Kafka, Spring Kafka, Outbox | Async fan-out after commits |
| Real-time to browsers | SSE | Push queue updates to customer/TV clients |
| UI | React or Next.js, Tailwind | Customer PWA, staff console, TV, admin |
| Alerts | Web Push (SW + VAPID) | “~3 away”, called-to-counter (MVP notification channel) |
| Verification | QR libs + claim signing | Entrance join QR; personal claim QR at counter |
| Cross-cutting | Spring Security, CORS | Staff/admin auth; browser ↔ API |
| Local infra | Docker Compose | Postgres, Redis, Kafka, app containers |

### Explicitly optional or deferred (not in locked MVP learning path)

| Item | Note |
|------|------|
| ShedLock | Skipped for now; single API instance or accept duplicate cron until scale |
| Prometheus, Grafana | Skipped for now; ops dashboards later |
| SMS, WhatsApp, Telegram | Future notification channels |
| ShedLock alternative | Run one scheduled worker or idempotent jobs only |

---

## 2. Business Problem and Project Overview

### 2.1 The real-world problem

Walk-in businesses—clinics, salons, restaurants, college counters, government offices—often manage waiting using:

- **Paper tokens** or handwritten lists  
- **Staff shouting names**  
- **In-room digital displays** showing the current turn number  

The last case is important: a TV that shows “Now serving 42” **still requires the customer to stay in the waiting area** to see updates and hear their number. Leaving means missed turns, anxiety, and wasted time standing in crowded rooms.

**Core business problem:** Customers are forced to **wait on-site with poor visibility and mobility**, while businesses struggle with fair ordering, multiple counters, no-shows, and unhappy waiting rooms.

### 2.2 Where traditional approaches fail

| Approach | Failure mode |
|----------|----------------|
| Physical line | Crowding, line-cutting disputes, no ETA |
| Paper token | Must stay nearby; easy to lose slip; no remote alert |
| Name on list | Privacy; confusion when names duplicate |
| TV turn number only | **Broadcast, not personal**; no pocket alert; must stay in room |
| Verbal call | Noise; language; people miss calls |

### 2.3 Our proposed solution

A **digital queue and token system**:

1. Customer **joins** via **entrance QR** (mobile web, no app install)—or via **staff/POS enrollment** (same backend).  
2. Receives a **token** (e.g. **A-042**) and **live position** + **wait-time range** on their phone.  
3. Can **wait elsewhere**; phone updates in real time; **web push** when near the front.  
4. Staff **call next** from a console; **TV** shows and can announce service.  
5. At counter, customer shows **personal claim QR**; staff **verify** then mark **served**.  
6. **No-show policy** keeps the line moving if someone does not arrive after being called.

**Value to customers:** Productive wait time, clarity, alerts, less crowding.  
**Value to businesses:** Fair FIFO (MVP), fewer chaotic waiting rooms, data path for analytics later, professional experience.

### 2.4 Non-technical elevator pitch

*"Instead of making everyone sit in a waiting room watching a screen, we give each person a digital ticket on their phone. They scan a code at the door, see how long they'll wait, get a ping when it's almost their turn, and show a QR at the counter so staff know it's really them."*

### 2.5 MVP vs later (high level)

| | MVP (initial system) | Future |
|---|----------------------|--------|
| Tenancy | One business | Multi-tenant platform |
| Queues | One queue per business | Multiple services (registration → doctor → pharmacy) |
| Join | Entrance QR + name/phone; staff enroll | POS/kiosk auto-enroll for food |
| Ordering | FIFO by join time | Priority boosts (seniors, emergency) |
| Notifications | Web push | SMS, WhatsApp, voice regional |
| Security | Claim QR + rate limits + staff auth | Rotating entrance QR, OTP |
| Analytics | Basic setup | Peak hours, no-show trends |
| Integrations | — | Appointments + walk-ins |

---

## 3. Users and Their Responsibilities

Four **clients** (web UIs) talk to **one backend API**. Clients never talk to each other directly.

### 3.1 Customer (mobile web)

| Aspect | Detail |
|--------|--------|
| **Sees** | Token, people ahead, wait range, counter when called, **claim QR** when CALLED |
| **Actions** | Join (details), cancel while WAITING, optional enable push |
| **Receives** | SSE live updates; web push near front / when called |
| **Backend** | REST: enroll (returns **customer access secret**), status, cancel, push subscription; SSE stream — all customer routes require the secret (header or query), not token id alone |

After **enroll**, server returns token id + **one-time access secret** (store only **hash** in DB); browser keeps secret locally and sends it on every customer API/SSE call. **Initial position** is computed from **Postgres** (`COUNT` WAITING with lower `sort_score`), not Redis, so the join response is correct before the projector runs.

### 3.2 Staff / counter operator

| Aspect | Detail |
|--------|--------|
| **Sees** | Queue list, next token, assigned counter, verify status |
| **Actions** | Call next, recall, transfer counter, scan claim, served, no-show, pause queue |
| **Backend** | Authenticated REST + **SSE for live queue list** (new joins appear without refresh); idempotency keys on mutating actions; **manual verify** with reason when customer cannot show QR |

### 3.3 TV display

| Aspect | Detail |
|--------|--------|
| **Sees** | Now serving + counter (read-only, large type) |
| **Actions** | None (passive) |
| **Backend** | SSE with **display key** in URL (public but unguessable per queue/TV); no write access |

Voice announcements (Hindi/English) are **future**; MVP is visual TV page.

### 3.4 Business administrator

| Aspect | Detail |
|--------|--------|
| **Sees** | Queue/counter setup, business settings |
| **Actions** | Create queue, counters, generate entrance QR, hours (proposed) |
| **Backend** | Authenticated admin APIs |

Heavy analytics dashboard is **future**.

### 3.5 How interfaces fit together

```mermaid
flowchart LR
  subgraph clients [Web clients]
    C[Customer PWA]
    S[Staff console]
    T[TV display]
    A[Admin]
  end
  API[Spring Boot API]
  C --> API
  S --> API
  T --> API
  A --> API
```

All **writes** (call next, enroll) go through the API. **Live reads** use SSE where possible.

---

## 4. Complete End-to-End System Workflow

### 4.1 Two QR types (critical design decision)

| QR | Purpose | Location | When |
|----|---------|----------|------|
| **Entrance / join QR** | Open join page for **this queue** | Poster at door | Before token exists |
| **Personal / claim QR** | Prove **this phone = this token** at desk | Customer status page | When status is **CALLED** |

### 4.2 Enrollment channels (one backend, multiple adapters)

**Principle:** *Register once → token issued automatically.*

| Channel | MVP | Flow |
|---------|-----|------|
| Customer scans entrance QR | Yes | Name + phone → `enroll` → A-042 |
| Staff “add walk-in” | Proposed for pilot | Desk enrolls → token + **printed slip** or **join link** (SMS is **future**, not MVP) |
| POS / kiosk | Future | Order placed → API `enroll` with order id |

### 4.3 Happy path (customer lifecycle)

1. **Setup (once):** Admin creates business, queue, counters; prints **entrance QR**; opens staff console and TV URL.  
2. **Scan:** Customer scans entrance QR → mobile web loads (queue id in URL).  
3. **Join:** Customer submits name + phone → API validates (rate limit; DB **partial unique** on active phone per queue) → Postgres inserts token **WAITING**, **customer_access_secret_hash**, outbox row → transaction commits.  
4. **Response:** Returns A-042, **access secret**, position N and ETA range computed **from Postgres** (not Redis); SSE opens with secret.  
5. **Wait elsewhere:** Projector consumer updates Redis ZSET + increments **queue_version**; pub/sub wake; API nodes push SSE. Each node tracks last seen version and **resyncs** if it detects a gap (pub/sub is not durable).  
6. **Near front:** **After** projector updates Redis, it runs (or triggers) **notification check** on fresh data—or notifier reads **Postgres** for position. Then `SET notified:{token}:3 NX` → web push (Android); **iOS:** rely on open tab (SSE + optional sound/vibration) or **Add to Home Screen**; SMS later.  
7. **Call next:** Staff → `call next` + idempotency key → one transaction: `SKIP LOCKED` → **CALLED**, insert **active CLAIM** row (`claim_id`, `secret_hash`, `expires_at` ≥ no-show window), outbox → response to staff. **Claim QR is created here**, not in a later consumer.  
8. **Fan-out:** Projector updates Redis, no-show ZSET deadline (`called_at + grace`), revokes prior claims on recall/transfer via DB, SSE/TV updates. QR encodes **`claim_id` + HMAC**; verify checks active claim row + signature.  
9. **Customer arrives:** Scan claim QR **or** staff **manual verify** (audit log + reason) → sets **`verified_at`**, clears no-show timer → **Served** allowed.  
10. **Served:** `served_at` set; status **SERVED**; claim marked inactive; queue shifts; SSE to others.

### 4.4 Alternative scenarios

| Scenario | Trigger | Behaviour (design) |
|----------|---------|---------------------|
| **Cancel** | Customer | WAITING → CANCELLED; remove from Redis queue |
| **Recall** | Staff | **CALLED → CALLED**; revoke old claim, new claim + QR; **reset no-show timer** |
| **Transfer** | Staff | **CALLED → CALLED**; new counter + new claim; reset timer |
| **Pause** | Staff | Stop call next; freeze ETA (proposed) |
| **No-show** | System timer | CALLED, no verify within ~3 min → 1st: requeue slightly back; 2nd: NO_SHOW |
| **Queue close / EOD** | Admin or schedule | No new joins; open **WAITING**/**CALLED** tokens → **EXPIRED**; next day new `service_date` + seq from A-001 |
| **Multiple counters** | Staff | Same queue; concurrent `call next` uses SKIP LOCKED |

### 4.5 Per-role workflow summary

**Customer:** Scan → enroll → SSE wait → push alert → CALLED + claim QR → counter → done.  
**Staff:** Call next → await scan → served / no-show / recall.  
**TV:** Subscribe to “now serving” updates only.  
**Admin:** Configure queue, counters, entrance QR.

---

## 5. Complete System Architecture

### 5.1 High-level architecture

```mermaid
flowchart TB
  subgraph clients [Clients]
    CW[Customer Web]
    SW[Staff Web]
    TW[TV Web]
    AW[Admin Web]
  end

  subgraph app [Application tier]
    API1[API Instance]
    API2[API Instance optional]
  end

  PG[(PostgreSQL)]
  RD[(Redis)]
  KF[Kafka]

  CW -->|REST + SSE| API1
  SW -->|REST + SSE| API1
  TW -->|SSE| API1
  AW -->|REST| API1
  CW -->|REST + SSE| API2

  API1 --> PG
  API1 --> RD
  API1 -->|outbox relay| KF

  KF --> C1[Projector Consumer]
  C1 --> RD
  C1 -->|notify check after Redis update| PUSH[Web Push]
  C1 -->|pub/sub + queue_version| API1
  C1 -->|pub/sub + queue_version| API2
```

**Golden rule:** PostgreSQL is **source of truth**. Redis is a **rebuildable projection**. Kafka carries **events after commit** (via outbox).

### 5.2 Component responsibilities

| Component | Responsibility |
|-----------|------------------|
| **API (Spring Boot)** | REST, validation, auth, SSE (+ heartbeat), transactions, outbox relay with **Postgres advisory lock** or **SKIP LOCKED** on outbox rows |
| **PostgreSQL** | Source of truth; staff users; idempotency keys; tokens, claims, outbox, audit |
| **Redis** | ZSET queue order, **queue_version**, pub/sub wake (non-durable), no-show ZSET, notify dedup |
| **Kafka** | Durable event log keyed by queue id |
| **Projector consumer** | Apply events to Redis; **then** evaluate push rules on fresh projection (or query Postgres); pub/sub + bump version |
| **Frontends** | Customer PWA (access secret); staff + TV SSE; service worker for push where supported |

### 5.3 Staff action → event propagation

```mermaid
sequenceDiagram
    participant Staff
    participant Backend
    participant Postgres
    participant OutboxRelay
    participant Kafka
    participant Projector
    participant Redis
    participant Customer

    Staff->>Backend: Call next
    Backend->>Postgres: CALLED plus claim row and outbox in one transaction
    Backend-->>Staff: Return token id
    OutboxRelay->>Postgres: Poll outbox
    OutboxRelay->>Kafka: Publish TokenCalled
    Kafka->>Projector: Consume event
    Projector->>Redis: Update projection and queue version
    Projector->>Redis: Run notify check on fresh state
    Redis->>Backend: Pub sub wake
    Backend->>Customer: SSE live update with heartbeat
```

### 5.4 Real-time update flow

1. Queue state changes (event).  
2. Projector updates Redis sorted set + increments **`queue_version`** for that queue.  
3. Redis `PUBLISH queue:{id}` (wake only — **not durable**).  
4. Each API instance compares version to last seen; on gap or reconnect, **full resync** from Redis or Postgres.  
5. Pushes to local **customer**, **staff**, and **TV** SSE clients.  
6. **Production SSE:** comment heartbeat every **15–30s**; disable reverse-proxy buffering (`X-Accel-Buffering: no`).

**Why not poll?** Hundreds of phones polling every second wastes battery and CPU. **SSE** gives one-way server push over HTTP with auto-reconnect.

### 5.5 Web push flow

1. Customer grants permission; service worker registered (where supported).  
2. Browser push subscription sent to API; stored in **`push_subscription`** (linked to token).  
3. **After projector** updates Redis, notification rules run (“position ≤ 3”, “CALLED”); Redis `SET notified:… NX` dedupes.  
4. Server sends via **VAPID** + web-push library.  

**Platform limits (MVP honesty):**

| Platform | Behaviour |
|----------|-----------|
| **Android Chrome** | Web push works well from QR-opened page (with permission). |
| **iOS Safari** | Web push only for **Add to Home Screen** PWAs — not for a one-off QR tab. MVP: **keep tab open** (SSE + optional sound/vibration on update), or prompt Add to Home Screen. |
| **Reliable pocket alert on iOS** | **SMS** (future paid channel). |

### 5.6 Postgres ↔ Redis consistency

| When | What happens |
|------|----------------|
| **Normal** | Event applied to Postgres first; projector updates Redis |
| **Redis lost** | **Full rebuild:** WAITING/CALLED tokens → ZSET; **no-show deadlines** from `called_at + grace`; reset **queue_version** |
| **Consumer lag** | Redis briefly stale; Postgres still correct; catch-up on consume |
| **Pub/sub gap** | API node missed message → detect version mismatch → resync |

**We do not** write Redis first for authoritative status.

### 5.7 Kafka + outbox flow

**Problem:** API commits DB then crashes before Kafka publish → lost side effects.

**Outbox solution:**

1. In same transaction: update `token` + insert `outbox` row (event payload).  
2. Separate **relay** (scheduled) claims rows with **`pg_try_advisory_lock`** (one relay leader) **or** `SELECT … FOR UPDATE SKIP LOCKED` on `outbox` — avoids duplicate publish when **two API instances** run without ShedLock.  
3. Consumers process at least once → require **idempotent** handlers (dedup keys).

```mermaid
flowchart LR
  API[API Transaction]
  PG[(Postgres token + outbox)]
  RL[Relay]
  K[Kafka]
  API --> PG
  RL --> PG
  RL --> K
```

---

## 6. Detailed Technology Breakdown

For each item: **what**, **why here**, **without it**, **alternatives** (abbreviated; see Section 10 for depth).

### 6.1 Spring Boot 3 + Java 21

- **What:** Framework for production Java APIs (HTTP, DI, config, integrations).  
- **Why:** Mature Kafka/Redis/JPA/scheduling. **`SseEmitter` is already async** — virtual threads help **blocking I/O** (JDBC, HTTP client to push providers), not idle SSE sockets. SSE limits are **open connections and memory**, not thread count.  
- **Where:** All server-side logic.  
- **Remove:** Rewrite plumbing by hand.  
- **Alternatives:** Node/Nest, Go—valid; team chose Java for learning and ecosystem.

### 6.2 PostgreSQL + JPA + Flyway

- **What:** Relational DB; JPA maps tables to objects; Flyway versions SQL migrations.  
- **Why:** ACID transactions, row locks, SKIP LOCKED, reporting SQL.  
- **Where:** Tokens, outbox, businesses, subscriptions.  
- **Remove:** Cannot safely guarantee single-token call under concurrency at scale.  
- **Alternatives:** MySQL (similar); MongoDB (weaker fit for ordered concurrent rows).

### 6.3 Redis

- **What:** In-memory data structures + pub/sub.  
- **Why:** O(log N) rank in sorted set; fan-out signal to API nodes; TTL dedup.  
- **Where:** Queue projection, no-show ZSET, `notified:*` keys, rate limits (proposed).  
- **Remove:** More read load on Postgres; harder real-time fan-out across instances.  
- **Alternatives:** Postgres only for tiny pilot; app-local cache breaks with 2+ API nodes.

### 6.4 Kafka + Spring Kafka + Outbox

- **What:** Distributed commit log; Spring wires producers/consumers.  
- **Why:** Decouple call-next from projection + push; ordered events per queue partition key.  
- **Where:** After outbox relay; consumers projector + notifier.  
- **Remove:** Synchronous side effects in API (slower, tighter failure coupling).  
- **Alternatives:** RabbitMQ (less replay); Redis Streams (lighter, less durable ops story).

### 6.5 SSE

- **What:** HTTP long-lived stream server → client.  
- **Why:** One-way updates; simpler than WebSockets for this use case.  
- **Where:** Customer queue stream; optionally TV.  
- **Remove:** Polling (worse UX and load).

### 6.6 React or Next.js + Tailwind

- **What:** UI libraries; Next adds routing/SSR optional.  
- **Why:** Four interfaces sharing components; Tailwind fast layout.  
- **Where:** All frontends.  
- **Choice:** Either is fine for MVP; Next helpful if SEO for marketing pages not required for queue PWA.

### 6.7 Web Push + Service Worker + VAPID

- **What:** Browser push API; SW receives; VAPID identifies your server to push services.  
- **Why:** Alert when customer not staring at tab.  
- **Where:** Customer PWA only (MVP).  
- **Remove:** Customers must keep page open for “3 away” (SSE only).

### 6.8 QR + claim signing

- **What:** Libraries render QR; claim encodes **`claim_id` + HMAC**; `CLAIM` rows in Postgres track active/revoked.  
- **Why:** Entrance = convenience; claim = proof at counter + **recall/transfer revoke** needs DB state.  
- **Where:** Admin generates join URL QR; customer page shows claim QR when CALLED (requires **access secret** to load).

### 6.9 Security + CORS

- **What:** Spring Security for staff/admin; CORS allows web origin to API.  
- **Why:** Public customer join endpoints vs protected staff mutations.  
- **Where:** Global filter chain; per-route roles.

### 6.10 Docker Compose

- **What:** Multi-container local stack.  
- **Why:** One command: Postgres, Redis, Kafka, app.  
- **Config:** `application.yml` + env vars for JDBC, Redis, Kafka bootstrap, VAPID keys.

---

## 7. Important Engineering Problems and Their Solutions

### A. Concurrency — two counters, one “next”

- **Problem:** Race → same token called twice.  
- **Solution:** Single SQL statement: select next WAITING row `FOR UPDATE SKIP LOCKED`, update to CALLED, return row.  
- **Concepts:** Race condition = two workers read same state; row lock = DB serializes; SKIP LOCKED = second worker skips locked row.  
- **Alternative:** App-level mutex per queue (fails across multiple API instances).

### B. Priority (future — document for interviews)

- **Problem:** Always-priority queue starves normal customers.  
- **Solution (future):** `sort_score = joined_at_ms - priority_boost_ms`.  
- **MVP:** FIFO only; `sort_score = joined_at`.  
- **Not required to implement in MVP.**

### C. No-show handling

- **Problem:** CALLED customer absent; line stalls.  
- **Solution:** On CALLED, add deadline to Redis ZSET (`called_at + grace`). Sweeper every ~5s; `ZREM` winner processes; 1st miss → requeue with penalty; 2nd → NO_SHOW.  
- **Required:** **`verified_at` set** (claim scan or manual verify) → remove Redis deadline and skip sweep. Sweeper SQL: update only `WHERE status = 'CALLED' AND verified_at IS NULL` so a race with **served** cannot be overwritten.  
- **Claim TTL** ≥ no-show window so QR is still valid when customer reaches counter.

### D. Live position without polling

- **Problem:** N customers × frequent polls overload API.  
- **Solution:** Kafka → projector → Redis pub/sub → SSE per API node.  
- **Alternative:** Short poll MVP acceptable before Redis/SSE complete.

### E. Duplicate notifications

- **Problem:** Kafka at-least-once delivery.  
- **Solution:** `SET notified:{tokenId}:3 NX EX 86400` — only first sender notifies.

### F. Redis failure

- **Problem:** Memory wiped.  
- **Solution:** Replay rebuild from Postgres open tokens; events may also replay from Kafka if needed.

### G. Wait-time estimation

- **Formula (MVP):** `people_ahead × avg_service_time / active_counters`.  
- **Rolling avg:** `new = 0.2 × latest + 0.8 × old` after each SERVED.  
- **UI:** Show range (15–25 min), not exact.  
- **Future:** Hour/weekday adjustments, no-show discount.

### H. Abuse and edge cases

| Issue | Mitigation |
|-------|------------|
| Fake many tokens | **Partial unique index** on `(queue_id, phone_hash)` for WAITING/CALLED; rate limit IP/phone |
| Join from home | Rotating entrance QR (future) |
| Staff double-click | Idempotency-Key header stored with result |
| Pause queue | Reject call next; ETA paused |
| EOD | Close joins; archive day tokens |
| Cancel | Customer API WAITING → CANCELLED |

---

## 8. Database and Data Flow

### 8.1 Proposed core tables

```mermaid
erDiagram
  BUSINESS ||--o{ QUEUE : has
  BUSINESS ||--o{ STAFF_USER : employs
  QUEUE ||--o{ COUNTER : has
  QUEUE ||--o{ TOKEN : contains
  TOKEN }o--o| COUNTER : called_at_optional
  TOKEN ||--o{ CLAIM : has_claim_history
  TOKEN ||--o| PUSH_SUBSCRIPTION : optional
  OUTBOX }o--|| TOKEN : references_event
  STAFF_USER ||--o{ IDEMPOTENCY_KEY : may_own

  BUSINESS {
    uuid id PK
    string name
    jsonb settings
  }
  STAFF_USER {
    uuid id PK
    uuid business_id FK
    string email
    string password_hash
    string role
  }
  QUEUE {
    uuid id PK
    uuid business_id FK
    string prefix
    string status
    string tv_display_key_hash
  }
  COUNTER {
    uuid id PK
    uuid queue_id FK
    string label
    boolean active
  }
  TOKEN {
    uuid id PK
    uuid queue_id FK
    date service_date
    int daily_seq
    string display_number
    string phone_hash
    string phone_encrypted
    string display_name
    string status
    bigint sort_score
    uuid counter_id FK
    string customer_access_secret_hash
    timestamptz joined_at
    timestamptz called_at
    timestamptz verified_at
    timestamptz served_at
    int no_show_count
  }
  CLAIM {
    uuid id PK
    uuid token_id FK
    uuid counter_id FK
    boolean active
    timestamptz expires_at
    timestamptz revoked_at
  }
  PUSH_SUBSCRIPTION {
    uuid id PK
    uuid token_id FK
    jsonb subscription_json
    timestamptz created_at
  }
  IDEMPOTENCY_KEY {
    uuid id PK
    uuid staff_user_id FK
    string key_hash
    jsonb response_body
    timestamptz created_at
  }
  OUTBOX {
    bigint id PK
    string aggregate_type
    uuid aggregate_id
    string event_type
    jsonb payload
    timestamptz created_at
    timestamptz published_at
  }
```

*Column names are **proposed**; implementation may vary slightly.*

### 8.1.1 Indexes and constraints (required)

```sql
-- One active token per phone per queue (race-safe enroll)
CREATE UNIQUE INDEX uq_token_active_phone_per_queue
  ON token (queue_id, phone_hash)
  WHERE status IN ('WAITING', 'CALLED');

-- Daily numbering
CREATE UNIQUE INDEX uq_token_daily_seq
  ON token (queue_id, service_date, daily_seq);

-- Fast "who is next"
CREATE INDEX ix_token_waiting_order
  ON token (queue_id, sort_score)
  WHERE status = 'WAITING';

-- Phone: HMAC-SHA256(phone, PEPPER) — not plain SHA (India ~10^10 numbers)
-- If SMS later: store phone_encrypted (AES-GCM) for delivery; hash for dedup
```

### 8.1.2 Claim QR verification model

- **Create** `CLAIM` row in **call-next transaction** (`active = true`, `expires_at` ≥ no-show grace).  
- **QR payload:** `claim_id` + **HMAC** (server secret).  
- **Verify:** signature valid **and** claim row `active` **and** not expired **and** counter matches.  
- **Recall / transfer:** set `active = false`, `revoked_at`; insert new claim; new QR.

### 8.2 Data categories

| Category | Store | Examples | Lifetime |
|----------|-------|----------|----------|
| **Persistent** | Postgres | Tokens, businesses, outbox, push subs | Years (policy) |
| **Cached / projection** | Redis | ZSET members, **queue_version**, notify keys, no-show ZSET | Rebuildable |
| **Event data** | Kafka | TokenCalled, TokenServed | Retention policy |
| **Real-time connection** | API memory | SSE emitters per session | Until disconnect |

### 8.3 Token status (see Section 9)

Postgres holds authoritative `status`; Redis mirrors order for fast rank queries.

---

## 9. Token Lifecycle and State Management

### 9.1 States

| Status | Meaning |
|--------|---------|
| WAITING | In line |
| CALLED | Assigned counter; claim QR active; no-show timer running until `verified_at` |
| SERVED | Completed (`served_at` set) |
| CANCELLED | Customer cancelled while WAITING |
| NO_SHOW | Failed policy after CALLED |
| EXPIRED | EOD / queue close while still open |

**Serving path:** CALLED → set **`verified_at`** (scan or manual) → **SERVED**. Status may stay CALLED until served; sweeper keys off `verified_at IS NULL`.

### 9.2 State diagram

```mermaid
stateDiagram-v2
  [*] --> WAITING: enroll
  WAITING --> CANCELLED: customer cancel
  WAITING --> EXPIRED: EOD close
  WAITING --> CALLED: staff call next
  CALLED --> CALLED: recall or transfer
  CALLED --> SERVED: verified then served
  CALLED --> WAITING: 1st no-show requeue
  CALLED --> NO_SHOW: 2nd no-show
  SERVED --> [*]
  CANCELLED --> [*]
  NO_SHOW --> [*]
  EXPIRED --> [*]
```

**Recall / transfer:** self-loop on **CALLED**; new claim row; **reset no-show timer**.

### 9.3 Invalid transitions (API must reject)

- SERVED → anything  
- NO_SHOW / EXPIRED → CALLED without new enroll  
- Call next on non-WAITING token  
- Verify when not CALLED, wrong counter, or inactive claim  
- Served without `verified_at` (unless manual override policy documents exception — default: require verify)  

---

## 10. Architectural Trade-offs and SDE-1 Interview Preparation

| Decision | Our choice | When alternative wins |
|----------|------------|------------------------|
| Primary DB | PostgreSQL | Mongo for document-heavy, weak cross-row invariants |
| Live view | Redis | Single instance + low traffic → Postgres only |
| Events | Kafka + outbox | Tiny monolith → sync in-process (honest MVP path) |
| Real-time | SSE | Need bidirectional chat → WebSocket |
| Frontend | React/Next | Mobile native apps (out of scope) |
| ORM | JPA | Extreme SQL control → JDBC |
| Notifications | Web push + SSE | iOS QR visitors need open tab or A2HS; SMS for reliable iOS |
| Deploy local | Docker Compose | Managed cloud RDS later |

**Overengineering honesty:** One small clinic can run **Postgres + Spring + SSE** first; **Kafka + Redis** justify **many live viewers, multiple API instances, and async notifications**. We include them in the locked stack to learn interview-grade design while building in phases.

---

## 11. Scalability, Reliability and Failure Scenarios

| Scale | Behaviour |
|-------|-----------|
| **10 users** | Single API; Postgres only might suffice |
| **100 users** | Redis + SSE; one Kafka broker fine |
| **10,000 users** | Multiple API instances; Kafka partitions by queue; connection limits on SSE |

**Failures:**

| Failure | Effect | Mitigation |
|---------|--------|------------|
| Postgres down | No joins/calls | Fail requests; no split-brain queue |
| Redis down | Rank/pub-sub broken | Rebuild; temporary degrade to PG reads (slow) |
| Kafka down | Outbox backs up | Relay retries; API still commits truth |
| Push fails | No alert | SSE still works if page open |
| SSE disconnect | Stale UI until reconnect | Heartbeat + auto-reconnect + **queue_version** resync |
| API node missed pub/sub | Stale SSE clients on that node | Version gap → full queue snapshot |
| Two relays duplicate outbox | Duplicate Kafka events | Advisory lock or SKIP LOCKED on outbox; idempotent consumers |
| Duplicate event | Double notify risk | Redis NX dedup |
| Crash after commit | Outbox ensures eventual publish | At-least-once consumers |

**Guarantees we claim:** **Strong consistency** for token assignment in Postgres per transaction. **At-least-once** event processing. **Not** exactly-once end-to-end without idempotent design.

---

## 12. Security and Reliability Considerations

### Authentication vs authorization

- **Authentication:** Who are you? (Staff login JWT/session.)  
- **Authorization:** What may you do? (Only Counter 2 staff call for that business.)

Customers: **no login account**, but **not anonymous** — possession of **customer access secret** (issued at enroll) required for status, SSE, cancel, and viewing claim QR.

### Topics

| Topic | Approach |
|-------|----------|
| **Customer access** | Random secret at enroll; store **hash** only; required on all customer APIs/SSE; token UUID alone is insufficient |
| Staff/admin API | Spring Security + **`staff_user`** roles per business |
| Claim QR | **`claim_id` + HMAC**; verify **active** `CLAIM` row; `expires_at` ≥ no-show window; revoke on recall/transfer |
| **Manual verify** | Staff override when no working phone; **audit log** (who, when, reason); sets `verified_at` |
| **No-phone walk-ins** | Staff enroll + **printed slip** with link/secret; not SMS in MVP |
| Entrance QR | Static URL (MVP); rotating (future) |
| TV display | **Display key** in URL (unguessable per queue) |
| CORS | Allow known frontend origins only |
| Input validation | Jakarta Validation on DTOs |
| Rate limiting | Redis or bucket per IP/phone |
| PII | **HMAC(phone, pepper)** for dedup index; **encrypt** phone if SMS planned later |
| Idempotency | Staff POSTs → **`idempotency_key`** table stores response |

---

## 13. MVP vs Future Scope

### Current MVP (build target)

- One business, one queue, multiple counters  
- Entrance QR join (name + phone)  
- Staff: call next, recall, transfer, served, no-show, pause, **manual verify**, **staff SSE** queue board  
- Customer: **access secret**, live SSE (+ heartbeat), cancel, claim QR when called  
- TV: now serving (**display key** URL)  
- **iOS:** SSE-first alerts; web push where A2HS; document limitation  
- Admin: setup queue/counters/QR  
- Postgres + Redis + Kafka + outbox + SSE + web push  
- FIFO ordering  

### Future

- Multi-tenant, POS enroll, priority boost, appointments  
- SMS/WhatsApp, voice TV, rotating QR, OTP  
- Analytics dashboard, ShedLock, Prometheus/Grafana  
- Regional languages  

---

## 14. Glossary of Technical Terms

| Term | Simple definition | Analogy | In our project |
|------|-------------------|---------|----------------|
| **API** | Server’s menu of operations over HTTP | Restaurant counter | Enroll, call next |
| **REST** | Using HTTP URLs + methods for operations | Menu sections | POST call-next |
| **Transaction** | All-or-nothing DB changes | Bank transfer pair | Token + outbox row |
| **ACID** | Reliable DB guarantees | Ledger integrity | Token never double-called |
| **Race condition** | Two users change same data wrongly | Two clerks same ticket | Two call-next |
| **Cache** | Fast copy of data | Whiteboard vs filing cabinet | Redis |
| **Pub/Sub** | Fire-and-forget broadcast | Radio station | Queue changed signal |
| **SSE** | Server pushes over HTTP stream | Radio news ticker | Live position |
| **Outbox** | Events stored in DB then published | Outbox tray at post office | Safe Kafka publish |
| **Consumer** | Worker reading Kafka messages | Mail sorter | Projector |
| **Producer** | Writer to Kafka | Sender | Outbox relay |
| **Idempotency** | Same request twice = same effect | Pay invoice once | Dedup notify |
| **TTL** | Key auto-expires | Self-destruct note | Notify dedup 24h |
| **CORS** | Browser cross-origin rules | Bouncer for web origins | React → API |
| **VAPID** | Web push server identity | Return address on mail | Push auth |
| **HMAC** | Signature with secret key | Tamper-proof seal | Claim QR |
| **SKIP LOCKED** | Skip rows locked by others | Next available ticket window | Concurrent call-next |
| **Projection** | Read model built from events | Whiteboard copy of ledger | Redis queue |
| **PWA** | Web app installable/lightweight | Bookmark++ | Customer page |

*(Extend as you learn; add JWT, partition, offset when reading Kafka docs.)*

---

## 15. Final Project Summary

### 15.1 One-minute interview pitch

"I built a digital queue for walk-in businesses. Customers scan a QR—no app—and get a token plus a secret access key so only they can view or cancel their slot. Live position uses SSE; alerts use web push on Android and SSE on iOS. Staff call next with Postgres SKIP LOCKED; claims are created in the same transaction and verified via QR or manual override. An outbox feeds Kafka; the projector updates Redis then checks notifications; relay uses advisory locking. Redis rebuilds from Postgres including no-show timers."

### 15.2 Three-minute pitch

Expand with: four user types; entrance vs claim QR; enrollment channels (QR now, staff/POS later); no-show policy (grace, one requeue, then no-show); why TV-only displays fail our mobility goal; MVP single-tenant FIFO; honest phased complexity (works small, scales with Redis/Kafka).

### 15.3 Architecture in one paragraph

Browser clients call Spring Boot REST and SSE (with heartbeats). Customer routes require enroll **access secret**. Mutations update PostgreSQL and outbox; relay uses advisory lock or SKIP LOCKED. Projector updates Redis, bumps queue_version, runs notify checks, pub/sub wakes API nodes. Claims: DB row + HMAC QR created at call-next. Staff and TV use SSE; TV uses display key. Manual verify + audit for edge cases.

### 15.4 Twenty key decisions

1. Mobile web over native app — adoption friction.  
2. PostgreSQL source of truth — ACID + locking.  
3. SKIP LOCKED — multi-counter safety.  
4. Redis projection — fast rank + pub/sub.  
5. Kafka — async fan-out.  
6. Outbox — no lost events on crash.  
7. SSE — one-way real-time simplicity.  
8. Web push — alerts away from tab.  
9. Personal claim QR — counter verification.  
10. Entrance QR — queue entry point.  
11. Wait-time range — trust UX.  
12. Redis notify NX — idempotent alerts.  
13. FIFO MVP — defer priority.  
14. One token per phone — abuse limit.  
15. Idempotency keys — staff double-tap.  
16. JPA + Flyway — schema evolution.  
17. Docker Compose — reproducible dev.  
18. Spring Security — staff/admin boundaries.  
19. Phone hash storage — privacy (proposed).  
20. Rebuild Redis from PG — cache not truth.

### 15.5 Thirty likely interview questions (with brief answers)

1. **What problem?** On-site waiting; TV numbers don't free customers.  
2. **Why no app?** One-time visit friction.  
3. **Four users?** Customer, staff, TV, admin.  
4. **Two QRs?** Join vs claim.  
5. **API vs push?** Response to actor; SSE broadcast to watchers.  
5b. **Customer security without login?** Per-enroll **access secret** (hashed server-side).  
6. **Why Postgres?** Transactions + row locks + SQL reporting.  
7. **Why not Mongo?** Ordered concurrent rows relational.  
8. **Why Redis?** Fast rank, pub/sub, timers.  
9. **Why Kafka?** Decouple notification/projection.  
10. **What is outbox?** Same TX as business write; relay publishes.  
11. **Two call-next?** SKIP LOCKED.  
12. **Kafka duplicate?** Redis dedup notify.  
13. **Redis dies?** Rebuild from Postgres.  
14. **SSE vs WebSocket?** One-way; simpler.  
15. **SSE disconnect?** Auto-reconnect + snapshot API.  
16. **No-show?** Redis ZSET; cleared on `verified_at`; conditional sweeper.  
17. **Claim QR?** claim_id + HMAC; active CLAIM row; created in call-next txn.  
18. **Fake tokens?** DB partial unique on phone + rate limits.  
19. **Priority seniors?** Future sort_score boost; not MVP.  
20. **Multi-tenant?** Future.  
21. **ETA formula?** Ahead × avg time / counters; show range.  
22. **Staff auth?** Spring Security roles.  
23. **CORS?** Browser security for API.  
24. **VAPID?** Web push server keys.  
25. **Overkill Kafka?** Honest: small clinic could defer; learn scale story.  
26. **Consistency PG-Redis?** Eventual; PG wins.  
27. **Exactly-once?** No; at-least-once + idempotent.  
28. **Pause queue?** Stop serving; freeze ETA.  
29. **Cancel?** WAITING only.  
30. **Scale bottleneck?** SSE connections, DB write rate, consumer lag.

### 15.6 Cross-questions and follow-ups

| Follow-up | Answer direction |
|-----------|------------------|
| Draw architecture | Use Section 5 diagrams |
| What if SMS only? | Push optional; SSE fallback |
| Microservices? | Monolith MVP; Kafka enables future split |
| Lost phone after join | Token tied to session link + phone recovery policy |
| GDPR phone data | Hash, retention, delete on request |
| Test concurrency | Integration test two parallel call-next |
| Why Java? | Ecosystem + interview familiarity + virtual threads |

---

## Appendix A — Design decisions from team discussions

| Topic | Decision |
|-------|----------|
| Problem framing | Include **display-only** queues as still requiring on-site wait |
| Enrollment | One engine; QR (MVP), staff enroll, POS later; **register once → token** |
| Claim at counter | **Personal QR** when CALLED; rotate on recall/transfer |
| Priority queue | **Future**; MVP FIFO |
| Notifications | **Web push first** |
| Ops | **Skip** ShedLock, Prometheus, Grafana initially |
| Stack precedence | Locked stack overrides older write-up where they differ |
| Customer auth | **Access secret** at enroll (hashed server-side) |
| Notifier ordering | **Projector** runs notify check after Redis update (or Postgres read) |
| No-show vs verify | **`verified_at` required**; conditional sweeper |
| Claim | Created in **call-next txn**; DB-backed `CLAIM` + HMAC QR |
| Outbox relay | **Advisory lock** or SKIP LOCKED (no ShedLock in MVP) |
| Redis rebuild | ZSET + **no-show deadlines** + **queue_version** |
| Staff/TV realtime | Staff **SSE**; TV **display key** |
| Phone storage | **Peppered hash** + optional encryption for SMS later |

---

## Appendix B — Suggested build phases

1. Postgres + Spring: enroll (**access secret**), call next, claim in txn, served (no Kafka).  
2. Staff + customer + TV web; SSE + heartbeat; staff queue SSE.  
3. Redis projection + **queue_version** + pub/sub resync.  
4. Outbox + Kafka + projector (**notify after Redis**); relay **advisory lock**.  
5. Claim QR verify + **manual verify** audit.  
6. Web push (Android); iOS UX documented; SMS later.

---

*End of documentation. Update this file when implementation choices become concrete.*