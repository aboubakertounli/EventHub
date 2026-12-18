#!/usr/bin/env sh
set -e
URL="${1:-http://localhost:8080/actuator/health}"
echo "Waiting for $URL"
i=0
until wget -qO- "$URL" >/dev/null 2>&1; do
  i=$((i+1))
  if [ "$i" -gt 90 ]; then
    echo "Timeout waiting for $URL"
    exit 1
  fi
  sleep 2
done
echo "OK $URL"
