# TokenLine — end-to-end walkthrough (interview prep)

**One sentence:** Walk-in customers scan a QR, join a queue on their phone (no app), staff run counters with live wait timers and a verification code, and a TV shows the board.

**Canonical folder:** `~/Projects/digital-queue-system` (not OneDrive `RANDOM` copy).

---

## 1. What you demo locally

| Who | URL | Login |
|-----|-----|--------|
| Front page for owners | `http://127.0.0.1:8080/` | None |
| Set up a business | `/setup` | Invite code `local-invite` |
| Owner dashboard (menu, counters, staff, QR) | `/dashboard` | `admin` / `admin-dev` for the demo, or your own |
| Queue board | `/dashboard/queue` | Owner login, or `staff` / `staff-dev` |
| Customer page (join or order) | `/b/demo` | None |
| Customer ticket | `/b/demo/ticket/<uuid>` | Secret in browser (auto) |
| TV | `/b/demo/tv` | None |

**Start / stop:**

```bash
cd ~/Projects/digital-queue-system
./scripts/dev-up.sh      # Docker + API
./scripts/dev-down.sh    # stop (don't use Docker Pause)
```

---

## 2. Happy-path story (tell this in an interview)

Every queue belongs to a business. An owner signs up, edits what customers choose (menu, services, payment
methods), says which counter handles what, goes live and prints the QR. The business type only pre-fills this.

How a visit runs is a per-business setting (`VisitTiming`):

- `PREPARE_FIRST` (café, and the demo): the steps below. Menu times are filled in automatically.
- `TIMED_SERVICE` (hairdresser): the code starts the service (`IN_SERVICE`) and staff press **Finish** at the end.
- `CALL_ONLY` (shop): no times, staff just call the next person.

1. **Customer** scans QR → **Join** → name, **service note** (what they need), phone → gets token **A-7**.
2. System assigns a **counter** (1…N). Customer sees “timer starts shortly” until staff set **order minutes** for the head of that counter line.
3. **Staff** see name, token, **service note**, set **order min** per row → phone/TV show **total wait** (sum of order times ahead on same counter + live countdown for head).
4. When timer hits 0 (or staff **Call next**), customer is **CALLED** → **8-char code** on phone; optional browser notification.
5. Staff type code in **At counter** row → **verify + served** in one step.
6. **Clear whole queue** releases everyone (WAITING + at counter).

---

## 3. Repo map (what to open when studying)

```
digital-queue-system/
├── docker-compose.yml          # Postgres, Redis, Kafka
├── scripts/dev-up.sh           # you run this daily
├── WALKTHROUGH.md              # this file
├── README.md                   # quick commands
└── backend/
    ├── src/main/java/com/digitalqueue/
    │   ├── api/                  # REST controllers (customer, staff, admin, public TV)
    │   ├── service/TokenService.java   # ★ core queue logic
    │   ├── service/CounterWaitCalculator.java  # order min → displayed wait
    │   ├── service/CallNextJdbc.java   # SKIP LOCKED call-next
    │   └── config/LocalSecurityConfig.java   # staff basic auth; customers public
    └── src/main/resources/
        ├── static/ui/            # ★ SPA (front page, setup, dashboard, business pages)
        └── db/migration/         # V1…V10 schema (Flyway)
```

**Ignore for MVP demo:** `frontend/` (old Next.js experiment), `DOCUMENTATION.md` (long design doc; can skim later).

---

## 4. Important concepts (simple)

| Idea | Where |
|------|--------|
| **Token** | One customer visit today (`A-7`), status: WAITING → CALLED → (IN_SERVICE) → SERVED |
| **Order min** | Staff input = prep time *for that person only* (`wait_estimate_seconds`) |
| **Displayed wait** | Computed in `CounterWaitCalculator` (not stored as one big number) |
| **Verification code** | Derived from `claim.id` so customer phone always shows same code as staff expects |
| **Customer secret** | Returned on join; required header `X-Customer-Access-Secret` on token APIs |
| **Queue version + SSE** | Staff/TV get live board updates |

---

## 5. Main APIs (mental model)

**Customer (no login):**

- `POST /api/v1/queues/{id}/tokens` — enroll (name, phone, serviceNote)
- `GET /api/v1/tokens/{id}` — status + wait + code when called
- `POST /api/v1/tokens/{id}/cancel`

**Staff (Authorization: Basic):**

- `GET /api/v1/staff/queues/{id}/board`
- `POST .../tokens/{id}/publish-wait` — set order minutes
- `POST .../verify-code` — complete visit
- `POST .../queues/{id}/clear` — clear pipeline

**Public:** `GET /api/v1/queues/{id}/display`, `GET .../stream` (SSE)

Details: `backend/API.md` (trimmed list; code is source of truth).

---

## 6. Database (tables you care about)

- **token** — customer row (status, sort_score, assigned_counter_id, service_note, wait fields)
- **claim** — active when CALLED (verification hash)
- **counter** — Counter 1, 2, 3…
- **queue** — one per business
- **business**, **staff_user** — each login belongs to one business; `CurrentBusiness` checks every staff/owner request
- **question**, **choice** — what customers pick; **counter_choice** — what each counter is limited to
- **token_choice** — what one customer picked, with the name and price at that moment

---

## 7. UI files (if they ask “where is the frontend?”)

All in `backend/src/main/resources/static/ui/`:

- `js/config.js` — `PROJECT_NAME`, `DEMO_SLUG`, storage keys
- `js/api.js` — `dqFetch`, staff/customer calls
- `js/app.js` — routing, customer pages, queue board and TV (server side: `UI_ROUTES` in `WebConfig`)
- `js/owner.js` — sign-up, setup and dashboard

---

## 8. Git + Render (next steps)

**Git:** init in `~/Projects/digital-queue-system`, `.gitignore` should exclude `.docker-data/`, `.gradle-home/`, `tools/jdk*`, secrets.

**Render (outline):**

1. **Web service** — run `digital-queue-backend.jar`, profile `local` or new `render` profile.
2. **Postgres + Redis** — Render managed DBs or keep Kafka optional (may disable Kafka consumer for tiny deploy).
3. **Bind** — `server.address: 0.0.0.0`, `PORT` from env (not only `127.0.0.1`).
4. **QR** — `/dashboard/qr` builds the page URL from `location.origin` → on Render becomes `https://your-app.onrender.com/b/<business>`.
5. **HTTPS** — required for Web Push and notifications on phones.

Before production: rotate `digital-queue.staff/admin` passwords and crypto peppers in env vars.

---

## 9. Typical interview Q&A (short answers)

- **Why Postgres SKIP LOCKED?** So two staff clicks “call next” don’t take the same customer (`CallNextJdbc`).
- **Why secret on token URL?** So guessing UUID isn’t enough to view someone’s queue position.
- **Why per-counter wait?** Salon/food: each line moves independently; total wait = sum of order times ahead.
- **Why outbox/Kafka/Redis?** Scales live TV + multiple API instances; fine to say “wired for scale, demo runs single node.”

---

## 10. If something breaks

| Symptom | Fix |
|---------|-----|
| Site can’t be reached | `./scripts/dev-up.sh` |
| Browser “Sign in” popup | Use the `/dashboard` form; hard refresh once |
| Docker unpause fails | `docker compose down && docker compose up -d` |
| Old UI | Hard refresh `Cmd+Shift+R` on the page |