# Dependencies — Digital Queue (Spring Boot)

All artifacts come from **Maven Central** via the **Spring Boot BOM** ( VMware / Spring team, Apache 2.0 ). No custom artifact repositories.

## You need on the machine (one-time, not in this repo)

| Tool | Version | Why | Official source |
|------|---------|-----|-----------------|
| **JDK** | **21** (LTS) | Spring Boot 3.x + virtual threads | [Adoptium Temurin](https://adoptium.net/) (Eclipse Foundation) |
| **Docker Desktop** (optional) | Current | Postgres, Redis, Kafka locally | docker.com |

McK note: JDK/Docker are usually installed by you/IT. **All project code and Gradle caches stay under `digital-queue-system/`.**

---

## Gradle project (`backend/`)

Run everything from `backend/`:

```bash
cd digital-queue-system/backend
export JAVA_HOME=...   # your JDK 21
./gradlew dependencies   # download libs into ../.gradle-home (local only)
```

---

## Runtime dependencies (what we use and why)

| Dependency | Maven coordinate (managed by BOM) | Purpose |
|------------|-----------------------------------|---------|
| Spring Web | `spring-boot-starter-web` | REST API, `SseEmitter` |
| Spring Validation | `spring-boot-starter-validation` | Bean Validation on DTOs |
| Spring Data JPA | `spring-boot-starter-data-jpa` | Postgres entities, repositories |
| PostgreSQL driver | `org.postgresql:postgresql` | JDBC (PostgreSQL Global Development Group) |
| Flyway | `org.flywaydb:flyway-core` + `flyway-database-postgresql` | SQL migrations |
| Spring Data Redis | `spring-boot-starter-data-redis` | Lettuce client → Redis |
| Spring Kafka | `spring-kafka` (BOM-managed) | Kafka producers/consumers |
| Spring Security | `spring-boot-starter-security` | Staff/admin auth |
| Spring Actuator | `spring-boot-starter-actuator` | Health checks (optional, useful with Docker) |

---

## Test only

| Dependency | Purpose |
|------------|---------|
| `spring-boot-starter-test` | JUnit 5, Mockito, Spring Test |
| `spring-kafka-test` | Embedded Kafka in tests (later) |
| `testcontainers` (optional phase) | Real Postgres in tests — add later |

---

## Added in later build phases (still Maven Central)

| Phase | Dependency | Purpose |
|-------|------------|---------|
| Web Push | `com.github.weisj:jsr305` (transitive) / **`nl.martijndwars:web-push`** | VAPID web push (MIT) |
| QR (server) | **`com.google.zxing:core`** + **`javase`** | QR images (Apache 2.0) |

We **do not** add these in phase 1.

---

## Docker Compose services (images)

| Service | Image | License |
|---------|-------|---------|
| PostgreSQL | `postgres:16-alpine` | PostgreSQL License |
| Redis | `redis:7-alpine` | BSD |
| Kafka | `apache/kafka:3.7.0` or `bitnami/kafka` | Apache 2.0 |

Defined in `docker-compose.yml` at project root.

---

## What we explicitly do NOT use

- ShedLock, Prometheus, Grafana (deferred per design doc)
- Random GitHub jars without Maven Central coordinates
- npm/CDN for backend (frontend is separate later)

---

## Verify downloads

```bash
./gradlew dependencyInsight --dependency postgresql
./gradlew dependencyInsight --dependency spring-boot-starter-web
```

All should resolve to `https://repo.maven.apache.org/maven2/`.