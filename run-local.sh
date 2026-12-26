#!/usr/bin/env bash
# Postgres + Redis + Kafka via Docker; Spring profile local (Flyway + JPA validate).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
export PATH="${HOME}/.docker/bin:/usr/local/bin:/opt/homebrew/bin:${PATH}"
source "${ROOT}/env.sh"
cd "${ROOT}"
docker compose up -d
cd "${ROOT}/backend"
exec ./gradlew bootRun --no-daemon --args='--spring.profiles.active=local'