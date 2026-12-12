#!/usr/bin/env bash
# Stops all containers and removes them together with their volumes (all data is wiped).
set -euo pipefail
cd "$(dirname "$0")"

if docker compose version >/dev/null 2>&1; then
  DC=(docker compose)
else
  DC=(docker-compose)
fi

"${DC[@]}" down -v --remove-orphans
echo "Stopped. Containers, network and volumes removed."
