#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# The booking image has wget; curl is used when present. The endpoint is not published on the host.
docker compose exec -T booking-order-service sh -c \
  'if command -v curl >/dev/null 2>&1; then curl -sf -X POST http://localhost:8083/api/internal/replay-dashboard; else wget -qO- --post-data= http://localhost:8083/api/internal/replay-dashboard; fi'
echo
echo "Replay requested"
