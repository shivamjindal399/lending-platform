#!/usr/bin/env bash
# Runs the Postman collections with Newman (in Docker, so nothing to install) against the running stack.
#   ./run-e2e.sh            all collections (e2e journey first)
#   ./run-e2e.sh e2e        only the e2e journey (also: bff, auth, customer, kyc)
# Start the stack first with ./start.sh. Collections use fresh random data, so they can be re-run.
set -euo pipefail
cd "$(dirname "$0")"

NETWORK="lending-platform_internal"
IMAGE="postman/newman:6-alpine"

if ! docker network inspect "$NETWORK" >/dev/null 2>&1; then
  echo "The stack is not running. Start it with ./start.sh first." >&2
  exit 1
fi

case "${1:-all}" in
  all)      COLLECTIONS=(e2e-journey bff-public auth-internal customer-internal kyc-internal) ;;
  e2e)      COLLECTIONS=(e2e-journey) ;;
  bff)      COLLECTIONS=(bff-public) ;;
  auth)     COLLECTIONS=(auth-internal) ;;
  customer) COLLECTIONS=(customer-internal) ;;
  kyc)      COLLECTIONS=(kyc-internal) ;;
  *) echo "Usage: $0 [all|e2e|bff|auth|customer|kyc]" >&2; exit 2 ;;
esac

mkdir -p newman
FAILED=()
for name in "${COLLECTIONS[@]}"; do
  echo
  echo "=== $name ==="
  # Newman runs inside the compose network, so it reaches services by their container names.
  if ! docker run --rm --network "$NETWORK" \
      -v "$PWD/postman:/etc/newman:ro" -v "$PWD/newman:/reports" \
      "$IMAGE" run "$name.postman_collection.json" \
      --environment local.postman_environment.json \
      --env-var bffUrl=http://bff-service:8080 \
      --env-var authUrl=http://auth-service:8080 \
      --env-var customerUrl=http://customer-service:8080 \
      --env-var kycUrl=http://kyc-service:8080 \
      --env-var mockUrl=http://mock-providers:8080 \
      --reporters cli,junit --reporter-junit-export "/reports/$name.xml"; then
    FAILED+=("$name")
  fi
done

echo
if [ ${#FAILED[@]} -eq 0 ]; then
  echo "All collections passed. JUnit reports: ./newman/"
else
  echo "Failed collections: ${FAILED[*]}" >&2
  exit 1
fi
