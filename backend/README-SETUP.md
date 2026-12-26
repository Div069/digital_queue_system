# Backend setup (inside `digital-queue-system` only)

## 1. Install JDK 21 (outside repo, one-time)

Download **Eclipse Temurin 21** from https://adoptium.net/ (open source).

```bash
export JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
java -version   # should show 21
```

## 2. Download Maven dependencies (stays in `../.gradle-home/`)

```bash
cd digital-queue-system/backend
./gradlew build -x test
```

First run downloads Gradle + libraries from **repo.maven.apache.org** only.

## 3. Start infra (Docker, optional for phase 1)

From `digital-queue-system/`:

```bash
docker compose up -d
```

## 4. Run app

```bash
./gradlew bootRun
```

Health: http://localhost:8080/actuator/health

## Milestone 1 — local + Flyway

From `~/Projects/digital-queue-system/`:

```bash
docker compose up -d
source ./env.sh && cd backend
./gradlew bootRun --args='--spring.profiles.active=local'
```

Or: `./run-local.sh`

Verify:

- `curl http://127.0.0.1:8080/actuator/health` → DB up in details
- Seed queue id: `22222222-2222-4222-8222-222222222222`

If Flyway fails after an old `V1__placeholder` migration, reset DB only:

```bash
docker compose down
rm -rf "${HOME}/Library/Application Support/digital-queue-system/.docker-data/postgres"
docker compose up -d
```