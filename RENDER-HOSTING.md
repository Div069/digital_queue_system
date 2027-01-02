# TokenLine on Render (free tier) — step by step

**Stack:** GitHub → Render Web Service + **free Postgres** + **free Redis (Upstash)**.  
**No Kafka** on free tier (app still works; Redis updated directly).

**Repo:** https://github.com/Div069/digital_queue_system

---

## Before you start

- [ ] App runs locally from `git clone` (you did this).
- [ ] Push this commit (contains `application-render.yml` + `RENDER-HOSTING.md`) to `main`.

---

## Step 1 — Accounts (5 min)

1. **Render:** https://render.com → Sign up (GitHub login is easiest).
2. **Upstash (free Redis):** https://upstash.com → Sign up → create a **Redis** database (region near you). Copy the **Redis URL** (`rediss://...` or `redis://...`).

---

## Step 2 — PostgreSQL on Render (5 min)

1. Render Dashboard → **New +** → **PostgreSQL**.
2. **Name:** `tokenline-db`
3. **Plan:** **Free**
4. **Create Database**
5. Wait until **Available**. Open it and copy:
   - **Internal Database URL** (starts with `postgresql://` — use this from the web service on Render)
   - Or separate **Host / User / Password / Database**

Convert to JDBC if you set variables manually:

```text
SPRING_DATASOURCE_URL=jdbc:postgresql://HOST:5432/DATABASE
SPRING_DATASOURCE_USERNAME=...
SPRING_DATASOURCE_PASSWORD=...
```

---

## Step 3 — Web service from GitHub (10 min)

1. Render → **New +** → **Web Service**.
2. Connect **GitHub** → repo **`Div069/digital_queue_system`**.
3. Settings:

| Field | Value |
|--------|--------|
| **Name** | `tokenline` (or any name) |
| **Region** | Same as Postgres |
| **Branch** | `main` |
| **Root Directory** | `backend` |
| **Runtime** | **Java** (or Native) |
| **Build Command** | `chmod +x gradlew && ./gradlew bootJar -q` |
| **Start Command** | `java -jar build/libs/digital-queue-backend.jar --spring.profiles.active=local,render` |
| **Plan** | **Free** |

4. **Environment** → add variables:

| Key | Value |
|-----|--------|
| `SPRING_PROFILES_ACTIVE` | `local,render` |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://...` (from Step 2) |
| `SPRING_DATASOURCE_USERNAME` | from Postgres |
| `SPRING_DATASOURCE_PASSWORD` | from Postgres |
| `REDIS_URL` | from Upstash (full URL) |
| `STAFF_PASSWORD` | pick a strong password (not `staff-dev`) |
| `ADMIN_PASSWORD` | pick a strong password |
| `INVITE_CODE` | code owners need to sign up; leave it out to keep sign-up closed |
| `PHONE_PEPPER` | long random string |
| `CLAIM_HMAC_SECRET` | long random string |

5. **Create Web Service** → first deploy takes ~5–10 min.

---

## Step 4 — First deploy checks

1. **Logs** tab: look for `Started DigitalQueueApplication` and no Flyway errors.
2. Open: `https://YOUR-SERVICE.onrender.com/actuator/health` → should be `{"status":"UP"}` (or UP with DB).
3. App URL: `https://YOUR-SERVICE.onrender.com/`
4. Demo business: `/dashboard` with `admin` / **your ADMIN_PASSWORD** (owner) or `staff` / **your STAFF_PASSWORD**
5. New businesses: `/setup` with your `INVITE_CODE`

**QR code:** `/dashboard/qr` uses `location.origin` — on Render it becomes your `https://....onrender.com/b/<business>`.

---

## Step 5 — Free-tier quirks

| Topic | What to expect |
|--------|----------------|
| **Cold start** | Free web service **sleeps** after ~15 min idle; first visit may take **30–60 s**. |
| **Postgres free** | Render free DB has limits; fine for demo/interview. |
| **HTTPS** | Automatic on `*.onrender.com` (needed for phone demos). |
| **Kafka** | Off on `render` profile; queue + SSE still work on one instance. |

---

## Step 6 — If deploy fails

| Log message | Fix |
|-------------|-----|
| `Connection refused` to DB | Use **Internal** Postgres URL; same region as web service. |
| Redis errors | Check `REDIS_URL` from Upstash; use TLS URL if provided. |
| `BindException` / port | Do not set port yourself — Render sets `PORT`; profile `render` uses it. |
| Flyway failed | Empty DB should migrate V1–V10; if broken, reset Render Postgres or create new DB. |

---

## Next session (optional)

- Custom domain, Web Push (VAPID keys in env), upgrade plan to avoid sleep.