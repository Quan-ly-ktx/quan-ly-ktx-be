#!/usr/bin/env bash
set -euo pipefail

# KTX Hub Phase 5 (Module 4.10 — Tenant Portal: FR-25, FR-26, FR-27) Live API Verification Script
# Covers all 5 new Phase 5 endpoints (TenantPortalController + TenantNotificationController)
# plus read-only checks on reused Phase 2/3/4 Tenant APIs and optional RBAC 403 checks.
# Requires: curl, jq, mktemp
#
# Usage:
#   BASE_URL="http://localhost:8080" \
#   TENANT_CCCD="079204000001" \
#   TENANT_PASSWORD="your-tenant-password" \
#   ./docs/audits/curl/phase-5-tenant-portal-verification.sh
#
# Optional Manager credentials to also verify 403 Forbidden RBAC on all 5 Tenant endpoints:
#   MANAGER_EMAIL="manager@example.com" MANAGER_PASSWORD="your-manager-password"

BASE_URL="${BASE_URL:-http://localhost:8080}"
BASE_URL="${BASE_URL%/}"
TENANT_CCCD="${TENANT_CCCD:-}"
TENANT_PASSWORD="${TENANT_PASSWORD:-}"
MANAGER_EMAIL="${MANAGER_EMAIL:-}"
MANAGER_PASSWORD="${MANAGER_PASSWORD:-}"

if [[ -z "$TENANT_CCCD" || -z "$TENANT_PASSWORD" ]]; then
  echo "ERROR: TENANT_CCCD and TENANT_PASSWORD must be set (never hardcode real credentials)." >&2
  exit 1
fi

for cmd in curl jq mktemp; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "ERROR: Required command '$cmd' not found." >&2
    exit 1
  fi
done

TMP_DIR="$(mktemp -d)"
cleanup() {
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

LAST_STATUS=""
LAST_BODY=""

assert_eq() {
  local actual="$1"
  local expected="$2"
  local label="$3"
  if [[ "$actual" != "$expected" ]]; then
    echo "FAIL [$label]: expected '$expected', got '$actual'" >&2
    if [[ -n "$LAST_BODY" && -f "$LAST_BODY" ]]; then
      echo "Response body:" >&2
      cat "$LAST_BODY" >&2
      echo >&2
    fi
    exit 1
  fi
}

request_json() {
  local label="$1"
  local method="$2"
  local path="$3"
  local token="${4:-}"
  local payload="${5:-}"
  local out_file="${TMP_DIR}/${label}.json"

  local args=(-sS -o "$out_file" -w "%{http_code}" -X "$method" "${BASE_URL}${path}")
  if [[ -n "$token" ]]; then
    args+=(-H "Authorization: Bearer ${token}")
  fi
  if [[ -n "$payload" ]]; then
    args+=(-H "Content-Type: application/json" -d "$payload")
  fi

  LAST_BODY="$out_file"
  LAST_STATUS="$(curl "${args[@]}")"
}

echo "==> 1. Verify anonymous 401 across all 5 Phase 5 endpoints"
request_json "anon_room_card" "GET" "/api/v1/tenant/portal/room-card"
assert_eq "$LAST_STATUS" "401" "anon GET room-card"
request_json "anon_notis" "GET" "/api/v1/tenant/notifications"
assert_eq "$LAST_STATUS" "401" "anon GET notifications"
request_json "anon_unread" "GET" "/api/v1/tenant/notifications/unread-count"
assert_eq "$LAST_STATUS" "401" "anon GET unread-count"
request_json "anon_read_one" "PATCH" "/api/v1/tenant/notifications/00000000-0000-0000-0000-000000000001/read"
assert_eq "$LAST_STATUS" "401" "anon PATCH read one"
request_json "anon_read_all" "PATCH" "/api/v1/tenant/notifications/read-all"
assert_eq "$LAST_STATUS" "401" "anon PATCH read-all"

if [[ -n "$MANAGER_EMAIL" && -n "$MANAGER_PASSWORD" ]]; then
  echo "==> 2. Verify MANAGER 403 Forbidden across all 5 Phase 5 endpoints"
  MGR_LOGIN_PAYLOAD="$(jq -nc --arg id "$MANAGER_EMAIL" --arg pw "$MANAGER_PASSWORD" '{identifier: $id, password: $pw}')"
  request_json "mgr_login" "POST" "/api/v1/auth/login" "" "$MGR_LOGIN_PAYLOAD"
  assert_eq "$LAST_STATUS" "200" "manager login"
  MGR_TOKEN="$(jq -r '.data.accessToken' "$LAST_BODY")"

  request_json "mgr_room_card" "GET" "/api/v1/tenant/portal/room-card" "$MGR_TOKEN"
  assert_eq "$LAST_STATUS" "403" "manager GET room-card"
  request_json "mgr_notis" "GET" "/api/v1/tenant/notifications" "$MGR_TOKEN"
  assert_eq "$LAST_STATUS" "403" "manager GET notifications"
  request_json "mgr_unread" "GET" "/api/v1/tenant/notifications/unread-count" "$MGR_TOKEN"
  assert_eq "$LAST_STATUS" "403" "manager GET unread-count"
  request_json "mgr_read_one" "PATCH" "/api/v1/tenant/notifications/00000000-0000-0000-0000-000000000001/read" "$MGR_TOKEN"
  assert_eq "$LAST_STATUS" "403" "manager PATCH read one"
  request_json "mgr_read_all" "PATCH" "/api/v1/tenant/notifications/read-all" "$MGR_TOKEN"
  assert_eq "$LAST_STATUS" "403" "manager PATCH read-all"
fi

echo "==> 3. Login as TENANT"
TENANT_LOGIN_PAYLOAD="$(jq -nc --arg id "$TENANT_CCCD" --arg pw "$TENANT_PASSWORD" '{identifier: $id, password: $pw}')"
request_json "tenant_login" "POST" "/api/v1/auth/login" "" "$TENANT_LOGIN_PAYLOAD"
assert_eq "$LAST_STATUS" "200" "tenant login"
TENANT_TOKEN="$(jq -r '.data.accessToken' "$LAST_BODY")"

echo "==> 4. Verify GET /api/v1/tenant/portal/room-card (FR-25) & strict roommate privacy whitelist"
request_json "room_card" "GET" "/api/v1/tenant/portal/room-card" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "GET room-card"
HAS_ACTIVE="$(jq -r '.data.hasActiveResidency' "$LAST_BODY")"
if [[ "$HAS_ACTIVE" == "true" ]]; then
  INVALID_MATE_KEYS="$(jq -r '[.data.currentRoom.roommates[]? | (keys | sort) | select(. != ["bedCode", "fullName"])] | length' "$LAST_BODY")"
  assert_eq "$INVALID_MATE_KEYS" "0" "roommates must strictly expose ONLY fullName and bedCode"
else
  CURRENT_ROOM_TYPE="$(jq -r '.data.currentRoom | type' "$LAST_BODY")"
  assert_eq "$CURRENT_ROOM_TYPE" "null" "checked-out tenant must receive currentRoom == null"
fi

echo "==> 5. Verify GET /api/v1/tenant/notifications (including unknown sort fallback -> 200)"
request_json "notis_default" "GET" "/api/v1/tenant/notifications?page=0&size=20" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "GET notifications default"
FIRST_NOTI_ID="$(jq -r '.data.items[0].id // ""' "$LAST_BODY")"

request_json "notis_bad_sort" "GET" "/api/v1/tenant/notifications?unreadOnly=true&sort=nonExistentField,desc" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "GET notifications invalid sort fallback"

echo "==> 6. Verify GET /api/v1/tenant/notifications/unread-count"
request_json "unread_count" "GET" "/api/v1/tenant/notifications/unread-count" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "GET unread-count"

echo "==> 7. Verify PATCH /api/v1/tenant/notifications/{id}/read (404 on unknown ID + 200 on own ID)"
request_json "read_missing" "PATCH" "/api/v1/tenant/notifications/00000000-0000-0000-0000-000000000099/read" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "404" "PATCH unknown notification ID"
ERR_CODE="$(jq -r '.errorCode' "$LAST_BODY")"
assert_eq "$ERR_CODE" "NOTIFICATION_404" "missing notification errorCode"

if [[ -n "$FIRST_NOTI_ID" ]]; then
  request_json "read_own" "PATCH" "/api/v1/tenant/notifications/${FIRST_NOTI_ID}/read" "$TENANT_TOKEN"
  assert_eq "$LAST_STATUS" "200" "PATCH own notification read"
  IS_READ="$(jq -r '.data.read' "$LAST_BODY")"
  assert_eq "$IS_READ" "true" "notification marked read"
fi

echo "==> 8. Verify PATCH /api/v1/tenant/notifications/read-all"
request_json "read_all" "PATCH" "/api/v1/tenant/notifications/read-all" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "PATCH read-all"

request_json "unread_after_all" "GET" "/api/v1/tenant/notifications/unread-count" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "GET unread-count after read-all"
UNREAD_AFTER="$(jq -r '.data.unreadCount' "$LAST_BODY")"
assert_eq "$UNREAD_AFTER" "0" "unreadCount after read-all"

echo "==> 9. Smoke-check reused Phase 2/3/4 Tenant endpoints"
request_json "reuse_me" "GET" "/api/v1/users/me" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "reused GET /api/v1/users/me"
request_json "reuse_contracts" "GET" "/api/v1/tenant/contracts" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "reused GET /api/v1/tenant/contracts"
request_json "reuse_invoices" "GET" "/api/v1/tenant/invoices" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "reused GET /api/v1/tenant/invoices"
request_json "reuse_vehicles" "GET" "/api/v1/tenant/vehicles" "$TENANT_TOKEN"
assert_eq "$LAST_STATUS" "200" "reused GET /api/v1/tenant/vehicles"

echo "PASS: All Phase 5 Tenant Portal verification checks succeeded."
