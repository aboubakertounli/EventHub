#!/usr/bin/env bash
# Create a published catalog event through the gateway.
# Prerequisites: docker compose up, curl, python3.
# Gateway :8080, Keycloak :8081, realm eventhub, client eventhub-direct.
# Users (platform/keycloak/realm-export.json): organizer1/org123, admin/admin123, attendee1/att123.
set -euo pipefail

GATEWAY="${GATEWAY_URL:-http://localhost:8080}"
KEYCLOAK="${KEYCLOAK_URL:-http://localhost:8081}"
PAYMENT_SIM="${PAYMENT_SIM_URL:-http://localhost:8090}"

if command -v python3 >/dev/null 2>&1; then
  PYTHON=python3
elif command -v python >/dev/null 2>&1; then
  PYTHON=python
else
  echo "python3 is required to parse JSON" >&2
  exit 1
fi
command -v curl >/dev/null 2>&1 || { echo "curl is required" >&2; exit 1; }

json_get() {
  JSON_EXPR=$1 "$PYTHON" -c 'import json,os,sys
obj=json.load(sys.stdin)
value=eval(os.environ["JSON_EXPR"])
print("" if value is None else value)'
}

api() {
  local method=$1 url=$2 token=${3:-} data=${4:-} outfile=${5:-}
  local bodyfile
  if [[ -n "$outfile" ]]; then
    bodyfile=$outfile
  else
    bodyfile=$(mktemp)
  fi
  local -a args=(-sS -o "$bodyfile" -w "%{http_code}" -X "$method" -H "Accept: application/json")
  [[ -n "$token" ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n "$data" ]] && args+=(-H "Content-Type: application/json" --data "$data")
  HTTP_STATUS=$(curl "${args[@]}" "$url" || true)
  if [[ -z "$outfile" ]]; then
    HTTP_BODY=$(cat "$bodyfile")
    rm -f "$bodyfile"
  else
    HTTP_BODY=
  fi
}

token_for() {
  local user=$1 pass=$2 bodyfile
  bodyfile=$(mktemp)
  HTTP_STATUS=$(curl -sS -o "$bodyfile" -w "%{http_code}" -X POST \
    "$KEYCLOAK/realms/eventhub/protocol/openid-connect/token" \
    -d "client_id=eventhub-direct" \
    -d "username=$user" \
    -d "password=$pass" \
    -d "grant_type=password" || true)
  HTTP_BODY=$(cat "$bodyfile")
  rm -f "$bodyfile"
  if [[ "$HTTP_STATUS" != "200" ]]; then
    echo "token failed for $user: HTTP $HTTP_STATUS $HTTP_BODY" >&2
    exit 1
  fi
  printf '%s' "$HTTP_BODY" | json_get 'obj["access_token"]'
}

set_payment_mode() {
  local mode=$1
  api POST "$PAYMENT_SIM/admin/mode" "" "{\"mode\":\"$mode\"}"
  if [[ "$HTTP_STATUS" != "200" ]]; then
    echo "failed to set payment mode $mode: HTTP $HTTP_STATUS $HTTP_BODY" >&2
    exit 1
  fi
  echo "Payment simulator mode: $mode" >&2
}

# Prints event id and ticket type id on stdout (two lines). Progress goes to stderr.
seed_published_event() {
  local org admin starts body event_id tt i status cap
  org=$(token_for organizer1 org123)
  admin=$(token_for admin admin123)
  starts=$("$PYTHON" -c 'from datetime import datetime, timedelta, timezone; print((datetime.now(timezone.utc)+timedelta(days=30)).strftime("%Y-%m-%dT%H:%M:%SZ"))')
  body="{\"title\":\"Seed Concert Rabat\",\"description\":\"Seeded demo event\",\"venue\":\"Theatre Mohammed V\",\"city\":\"Rabat\",\"category\":\"music\",\"startsAt\":\"$starts\",\"ticketTypes\":[{\"name\":\"Standard\",\"priceCents\":15000,\"currency\":\"MAD\",\"capacity\":100}]}"
  api POST "$GATEWAY/api/events" "$org" "$body"
  if [[ "$HTTP_STATUS" != "201" ]]; then
    echo "create event failed: HTTP $HTTP_STATUS $HTTP_BODY" >&2
    exit 1
  fi
  event_id=$(printf '%s' "$HTTP_BODY" | json_get 'obj["id"]')
  tt=$(printf '%s' "$HTTP_BODY" | json_get 'obj["ticketTypes"][0]["id"]')
  api POST "$GATEWAY/api/events/$event_id/submit" "$org"
  if [[ "$HTTP_STATUS" != "200" ]]; then
    echo "submit failed: HTTP $HTTP_STATUS $HTTP_BODY" >&2
    exit 1
  fi
  api POST "$GATEWAY/api/admin/events/$event_id/decision" "$admin" '{"decision":"APPROVE"}'
  if [[ "$HTTP_STATUS" != "200" ]]; then
    echo "approve failed: HTTP $HTTP_STATUS $HTTP_BODY" >&2
    exit 1
  fi
  status=
  i=0
  while [[ "$i" -lt 30 ]]; do
    api GET "$GATEWAY/api/events/$event_id"
    status=$(printf '%s' "$HTTP_BODY" | json_get 'obj.get("status") or ""')
    if [[ "$status" == "PUBLISHED" ]]; then
      break
    fi
    i=$((i + 1))
    sleep 1
  done
  if [[ "$status" != "PUBLISHED" ]]; then
    echo "event $event_id was not published (status ${status:-unknown})" >&2
    exit 1
  fi
  cap=0
  i=0
  while [[ "$i" -lt 30 ]]; do
    api GET "$GATEWAY/api/organizer/events/$event_id/stats" "$org"
    if [[ "$HTTP_STATUS" == "200" ]]; then
      cap=$(printf '%s' "$HTTP_BODY" | json_get 'int(obj.get("totalCapacity") or 0)')
      if [[ "${cap:-0}" -gt 0 ]]; then
        break
      fi
    fi
    i=$((i + 1))
    sleep 1
  done
  if [[ "${cap:-0}" -le 0 ]]; then
    echo "Warning: booking inventory not visible yet for $event_id" >&2
  fi
  echo "Seeded event id: $event_id" >&2
  echo "Ticket type: $tt" >&2
  printf '%s\n%s\n' "$event_id" "$tt"
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
  seed_published_event >/dev/null
  echo "Seed OK"
fi
