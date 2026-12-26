# Local-only safety (digital-queue-system)

This project is set up so **your queue app data and dev tooling stay under this folder**, and **services listen on localhost only**. There is **no** analytics SDK, cloud API key, or remote logging in the application code.

## Stays inside `digital-queue-system/`

| What | Where |
|------|--------|
| JDK | `tools/` |
| Gradle cache & daemons | `.gradle-home/` (via `env.sh` + `gradle.properties`) |
| Build output | `backend/build/` |
| Postgres data (local profile) | `.docker-data/postgres/` (bind mount) |
| Docs & source | everything else in this tree |

## Localhost only (not exposed on Wi‑Fi/LAN)

- Spring Boot: `server.address: 127.0.0.1` in `application.yml`
- Docker Compose: `127.0.0.1:5432`, `6379`, `9092` (not `0.0.0.0`)

Redis/Kafka container data is ephemeral unless we add mounts later; only Postgres is persisted on disk for now.

## Does **not** upload your app or DB data

- No Sentry, Datadog, Firebase, etc. in this repo
- `local` profile uses `localhost` for Postgres, Redis, Kafka only
- Passwords in compose/yml are **local dev placeholders**, not production secrets

## Things **outside** this folder (honest limits)

1. **OneDrive** — By default this folder syncs. Run **`./scripts/move-heavy-data-off-onedrive.sh`** so JDK, Gradle, Docker DB, and `build/` stay under `~/Library/Application Support/digital-queue-system/` (see **`ONEDRIVE-SYNC.md`**).
2. **First-time builds** — `./gradlew` may download **open-source JARs** from Maven Central (dependency metadata only; not your DB). Use `./gradlew --offline` after a successful build if you want no network during runs.
3. **First-time Docker** — `docker compose up` **pulls** official Postgres/Redis/Kafka **images** from Docker Hub. After that, pulls are only needed when you upgrade tags.
4. **Docker Desktop** — The Docker app may send its own product telemetry; disable in Docker Desktop → Settings → if you care (not controlled by this project).
5. **Old Postgres volume** — If you used an earlier `docker-compose.yml` with a named `pgdata` volume, data may still sit in Docker’s VM. Safe to remove after you do not need it:  
   `docker volume rm digital-queue-system_pgdata` (name may vary; check `docker volume ls`).

## Quick checklist

- [ ] Run compose from **`digital-queue-system/`** only
- [ ] Prefer `source ./env.sh` so Gradle does not use `~/.gradle`
- [ ] Run **`./scripts/move-heavy-data-off-onedrive.sh`** once so dependencies are not uploaded
- [ ] Do not commit real secrets; keep using local `queue` / `queue` for learning