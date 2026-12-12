#!/usr/bin/env bash
# One command to build and start the whole platform in Docker.
# Waits until every container reports healthy, then prints the URLs.
set -euo pipefail
cd "$(dirname "$0")"

if docker compose version >/dev/null 2>&1; then
  DC=(docker compose)
elif command -v docker-compose >/dev/null 2>&1; then
  DC=(docker-compose)
else
  echo "Docker Compose not found. Install Docker (with the compose plugin) first." >&2
  exit 1
fi

if ! docker info >/dev/null 2>&1; then
  echo "Docker is not running. Start Docker Desktop / Colima and retry." >&2
  exit 1
fi

if [ ! -f .env ]; then
  cp .env.example .env
  echo "Created .env from .env.example"
fi

echo "Building and starting containers (first run downloads dependencies, give it a few minutes)..."
if ! "${DC[@]}" up -d --build --wait --wait-timeout 600; then
  echo
  echo "Some containers did not become healthy. Current state:" >&2
  "${DC[@]}" ps >&2
  echo "Check logs with: ${DC[*]} logs <service>" >&2
  exit 1
fi

set -a; source .env; set +a
cat <<URLS

All services are up and healthy.

  MySQL  localhost:${MYSQL_PORT:-3306}   schemas: auth_db, customer_db, kyc_db, bff_db
  Redis  localhost:${REDIS_PORT:-6379}

Stop and remove everything (including data): ./stop.sh
URLS
