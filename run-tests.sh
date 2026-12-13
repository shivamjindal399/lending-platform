#!/usr/bin/env bash
# Runs all unit + integration tests inside a Maven/JDK 25 container, so only Docker is needed.
# Integration tests start their own MySQL / Redis with Testcontainers through the Docker socket.
#   ./run-tests.sh                 all modules
#   ./run-tests.sh kyc-service     one module (and what it depends on)
set -euo pipefail
cd "$(dirname "$0")"

MODULE_ARGS=()
if [ $# -gt 0 ]; then
  MODULE_ARGS=(-pl "$1" -am)
fi

# The source is copied inside the container, so no root-owned target/ folders appear on the host.
# Testcontainers reaches the containers it starts through the Docker host gateway.
docker run --rm \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -v "$PWD":/src:ro \
  -v lending-platform-m2:/root/.m2 \
  --add-host host.docker.internal:host-gateway \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal \
  -e TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock \
  maven:3.9-eclipse-temurin-25 \
  bash -c 'cp -r /src /work && cd /work && rm -rf */target && mvn -B -q test '"${MODULE_ARGS[*]:-}"' && echo "All tests passed."'
