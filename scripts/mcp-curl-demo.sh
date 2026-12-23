#!/usr/bin/env bash
set -euo pipefail

MCP_URL="${MCP_URL:-http://localhost:9080/mcp}"
ORIGIN="${MCP_ORIGIN:-https://chatgpt.com}"
CLIENT_NAME="${MCP_CLIENT_NAME:-mcp-curl-demo}"
CLIENT_VERSION="${MCP_CLIENT_VERSION:-1.0.0}"
PROTOCOL_VERSION="${MCP_PROTOCOL_VERSION:-2025-06-18}"

TEMP_FILES=()

cleanup() {
  rm -f "${TEMP_FILES[@]:-}" 2>/dev/null || true
}
trap cleanup EXIT

fail() {
  printf '[mcp-demo] FEHLER: %s\n' "$*" >&2
  exit 1
}

require_command() {
  command -v "$1" >/dev/null 2>&1 || fail "Benötigtes Kommando fehlt: $1"
}

usage() {
  cat <<'EOF'
Usage:
  bash scripts/mcp-curl-demo.sh [options] list-tools
  bash scripts/mcp-curl-demo.sh [options] call-tool --tool "<tool-name>" --arguments-json '<json>'
  bash scripts/mcp-curl-demo.sh [options] step --message "<text>" [--conversation-id <id>]
  bash scripts/mcp-curl-demo.sh [options] state --conversation-id <id>
  bash scripts/mcp-curl-demo.sh [options] cancel --conversation-id <id>
  bash scripts/mcp-curl-demo.sh [options] preflight
  bash scripts/mcp-curl-demo.sh help

Options:
  --url <mcp-url>                Full MCP endpoint URL. Default: http://localhost:9080/mcp
  --origin <origin>              Origin header for MCP/CORS requests. Default: https://chatgpt.com
  --protocol-version <version>   MCP protocol version. Default: 2025-06-18
  --tool <tool-name>             Tool-Name für den generischen call-tool-Befehl
  --arguments-json <json>        JSON-Objekt für call-tool, z. B. '{"city":"Berlin"}'
  --conversation-id <id>         Existing conversation id for step/state/cancel
  --message <text>               User message for step

Examples:
  bash scripts/mcp-curl-demo.sh list-tools
  bash scripts/mcp-curl-demo.sh --url http://localhost:9093/mcp call-tool --tool search_dentist_appointments --arguments-json '{"city":"Berlin","appointmentDate":"2027-01-15"}'
  bash scripts/mcp-curl-demo.sh step --message "Ich brauche morgen einen Zahnarzttermin in Berlin"
  bash scripts/mcp-curl-demo.sh state --conversation-id <conversation-id>
  bash scripts/mcp-curl-demo.sh --url http://localhost:9093/mcp list-tools
EOF
}

pretty_print_json() {
  local json_payload="$1"
  printf '%s' "$json_payload" | python3 -c '
import json
import sys

payload = sys.stdin.read()
if not payload.strip():
    sys.exit(0)

try:
    parsed = json.loads(payload)
except json.JSONDecodeError:
    print(payload)
    sys.exit(0)

print(json.dumps(parsed, ensure_ascii=False, indent=2))
'
}

extract_header() {
  local headers_file="$1"
  local header_name="$2"
  python3 - "$headers_file" "$header_name" <<'PY'
import sys

headers_path, header_name = sys.argv[1], sys.argv[2].lower()
with open(headers_path, encoding="utf-8") as handle:
    for raw_line in handle:
        line = raw_line.strip()
        if not line or ":" not in line:
            continue
        name, value = line.split(":", 1)
        if name.lower() == header_name:
            print(value.strip())
            break
PY
}

extract_payload() {
  local headers_file="$1"
  local body_file="$2"
  python3 - "$headers_file" "$body_file" <<'PY'
import sys

headers_path, body_path = sys.argv[1], sys.argv[2]
content_type = ""

with open(headers_path, encoding="utf-8") as headers_handle:
    for raw_line in headers_handle:
        line = raw_line.strip()
        if line.lower().startswith("content-type:"):
            content_type = line.split(":", 1)[1].strip().lower()
            break

with open(body_path, encoding="utf-8") as body_handle:
    body = body_handle.read()

if "text/event-stream" in content_type:
    data_lines = []
    for raw_line in body.splitlines():
        if raw_line.startswith("data:"):
            data_lines.append(raw_line[5:].lstrip())
    print("\n".join(data_lines))
else:
    print(body)
PY
}

ensure_success_jsonrpc() {
  local payload="$1"
  printf '%s' "$payload" | python3 -c '
import json
import sys

payload = sys.stdin.read()
if not payload.strip():
    sys.exit(0)

document = json.loads(payload)
if document.get("error") is not None:
    print(json.dumps(document["error"], ensure_ascii=False, indent=2), file=sys.stderr)
    sys.exit(1)
'
}

curl_request() {
  local method="$1"
  local url="$2"
  local body="${3:-}"
  local headers_file
  local body_file
  local status

  headers_file="$(mktemp)"
  body_file="$(mktemp)"
  TEMP_FILES+=("$headers_file" "$body_file")

  if [[ -n "$body" ]]; then
    status="$(curl -sS -o "$body_file" -D "$headers_file" -w '%{http_code}' \
      -X "$method" \
      -H "Origin: $ORIGIN" \
      -H 'Accept: application/json, text/event-stream' \
      -H 'Content-Type: application/json' \
      "$url" \
      -d "$body")"
  else
    status="$(curl -sS -o "$body_file" -D "$headers_file" -w '%{http_code}' \
      -X "$method" \
      -H "Origin: $ORIGIN" \
      -H 'Accept: application/json, text/event-stream' \
      "$url")"
  fi

  printf '%s\n%s\n%s\n' "$status" "$headers_file" "$body_file"
}

build_initialize_payload() {
  python3 - "$PROTOCOL_VERSION" "$CLIENT_NAME" "$CLIENT_VERSION" <<'PY'
import json
import sys

protocol_version, client_name, client_version = sys.argv[1], sys.argv[2], sys.argv[3]
print(json.dumps({
    "jsonrpc": "2.0",
    "id": "initialize-1",
    "method": "initialize",
    "params": {
        "protocolVersion": protocol_version,
        "capabilities": {},
        "clientInfo": {
            "name": client_name,
            "version": client_version,
        },
    },
}, ensure_ascii=False))
PY
}

build_tool_call_payload() {
  local request_id="$1"
  local tool_name="$2"
  local arguments_json="$3"

  python3 - "$request_id" "$tool_name" "$arguments_json" <<'PY'
import json
import sys

request_id, tool_name, arguments_json = sys.argv[1], sys.argv[2], sys.argv[3]
print(json.dumps({
    "jsonrpc": "2.0",
    "id": request_id,
    "method": "tools/call",
    "params": {
        "name": tool_name,
        "arguments": json.loads(arguments_json),
    },
}, ensure_ascii=False))
PY
}

SESSION_ID=""

bootstrap_session() {
  local initialize_payload
  local initialize_response
  local initialize_status
  local initialize_headers
  local initialize_body
  local initialize_json

  initialize_payload="$(build_initialize_payload)"
  initialize_response="$(curl_request POST "$MCP_URL" "$initialize_payload")"
  initialize_status="$(printf '%s' "$initialize_response" | sed -n '1p')"
  initialize_headers="$(printf '%s' "$initialize_response" | sed -n '2p')"
  initialize_body="$(printf '%s' "$initialize_response" | sed -n '3p')"

  [[ "$initialize_status" =~ ^2[0-9][0-9]$ ]] || fail "Initialize fehlgeschlagen mit HTTP $initialize_status."

  SESSION_ID="$(extract_header "$initialize_headers" 'Mcp-Session-Id')"
  [[ -n "$SESSION_ID" ]] || fail "Kein Mcp-Session-Id-Header in der Initialize-Antwort gefunden."

  initialize_json="$(extract_payload "$initialize_headers" "$initialize_body")"
  ensure_success_jsonrpc "$initialize_json"

  PROTOCOL_VERSION="$(
    printf '%s' "$initialize_json" | python3 -c '
import json
import sys

document = json.load(sys.stdin)
print(document["result"]["protocolVersion"])
'
  )"

  local initialized_payload
  initialized_payload='{"jsonrpc":"2.0","method":"notifications/initialized"}'

  local notification_headers
  local notification_body
  local notification_status

  notification_headers="$(mktemp)"
  notification_body="$(mktemp)"
  TEMP_FILES+=("$notification_headers" "$notification_body")

  notification_status="$(curl -sS -o "$notification_body" -D "$notification_headers" -w '%{http_code}' \
    -X POST \
    -H "Origin: $ORIGIN" \
    -H 'Accept: application/json, text/event-stream' \
    -H 'Content-Type: application/json' \
    -H "Mcp-Session-Id: $SESSION_ID" \
    -H "MCP-Protocol-Version: $PROTOCOL_VERSION" \
    "$MCP_URL" \
    -d "$initialized_payload")"

  [[ "$notification_status" =~ ^2[0-9][0-9]$ ]] || fail "notifications/initialized fehlgeschlagen mit HTTP $notification_status."
}

run_session_request() {
  local body="$1"
  local headers_file
  local body_file
  local status

  headers_file="$(mktemp)"
  body_file="$(mktemp)"
  TEMP_FILES+=("$headers_file" "$body_file")

  status="$(curl -sS -o "$body_file" -D "$headers_file" -w '%{http_code}' \
    -X POST \
    -H "Origin: $ORIGIN" \
    -H 'Accept: application/json, text/event-stream' \
    -H 'Content-Type: application/json' \
    -H "Mcp-Session-Id: $SESSION_ID" \
    -H "MCP-Protocol-Version: $PROTOCOL_VERSION" \
    "$MCP_URL" \
    -d "$body")"

  [[ "$status" =~ ^2[0-9][0-9]$ ]] || fail "MCP-Request fehlgeschlagen mit HTTP $status."

  local payload
  payload="$(extract_payload "$headers_file" "$body_file")"
  ensure_success_jsonrpc "$payload"
  pretty_print_json "$payload"
}

command=""

conversation_id=""
message=""
tool_name=""
arguments_json="{}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    help|preflight|list-tools|call-tool|step|state|cancel)
      [[ -z "$command" ]] || fail "Mehrere Befehle angegeben: $command und $1"
      command="$1"
      shift
      ;;
    --url)
      [[ $# -ge 2 ]] || fail "--url erwartet einen Wert."
      MCP_URL="$2"
      shift 2
      ;;
    --origin)
      [[ $# -ge 2 ]] || fail "--origin erwartet einen Wert."
      ORIGIN="$2"
      shift 2
      ;;
    --protocol-version)
      [[ $# -ge 2 ]] || fail "--protocol-version erwartet einen Wert."
      PROTOCOL_VERSION="$2"
      shift 2
      ;;
    --tool)
      [[ $# -ge 2 ]] || fail "--tool erwartet einen Wert."
      tool_name="$2"
      shift 2
      ;;
    --arguments-json)
      [[ $# -ge 2 ]] || fail "--arguments-json erwartet einen Wert."
      arguments_json="$2"
      shift 2
      ;;
    --conversation-id)
      [[ $# -ge 2 ]] || fail "--conversation-id erwartet einen Wert."
      conversation_id="$2"
      shift 2
      ;;
    --message)
      [[ $# -ge 2 ]] || fail "--message erwartet einen Wert."
      message="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      fail "Unbekanntes Argument: $1"
      ;;
  esac
done

command="${command:-help}"

require_command curl
require_command python3

case "$command" in
  help)
    usage
    ;;
  preflight)
    headers_file="$(mktemp)"
    body_file="$(mktemp)"
    TEMP_FILES+=("$headers_file" "$body_file")
    status="$(curl -sS -o "$body_file" -D "$headers_file" -w '%{http_code}' \
      -X OPTIONS \
      -H "Origin: $ORIGIN" \
      -H 'Access-Control-Request-Method: POST' \
      -H 'Access-Control-Request-Headers: content-type,mcp-session-id,mcp-protocol-version' \
      "${MCP_URL%/}/actions")"
    printf 'HTTP %s\n' "$status"
    sed -n '/^Access-Control-/Ip;/^Vary:/Ip' "$headers_file"
    ;;
  list-tools)
    bootstrap_session
    run_session_request '{"jsonrpc":"2.0","id":"tools-1","method":"tools/list","params":{}}'
    ;;
  call-tool)
    [[ -n "$tool_name" ]] || fail "--tool ist für den call-tool-Befehl erforderlich."
    bootstrap_session
    request_payload="$(build_tool_call_payload "call-tool-1" "$tool_name" "$arguments_json")"
    run_session_request "$request_payload"
    ;;
  step)
    [[ -n "$message" ]] || fail "--message ist für den step-Befehl erforderlich."
    bootstrap_session
    arguments_json="$(
      python3 - "$conversation_id" "$message" <<'PY'
import json
import sys

conversation_id, message = sys.argv[1], sys.argv[2]
print(json.dumps({
    "conversationId": conversation_id or None,
    "userMessage": message,
}, ensure_ascii=False))
PY
    )"
    request_payload="$(build_tool_call_payload "call-step-1" "conversation_step" "$arguments_json")"
    run_session_request "$request_payload"
    ;;
  state)
    [[ -n "$conversation_id" ]] || fail "--conversation-id ist für den state-Befehl erforderlich."
    bootstrap_session
    arguments_json="$(python3 - "$conversation_id" <<'PY'
import json
import sys

print(json.dumps({"conversationId": sys.argv[1]}, ensure_ascii=False))
PY
    )"
    request_payload="$(build_tool_call_payload "call-state-1" "get_conversation_state" "$arguments_json")"
    run_session_request "$request_payload"
    ;;
  cancel)
    [[ -n "$conversation_id" ]] || fail "--conversation-id ist für den cancel-Befehl erforderlich."
    bootstrap_session
    arguments_json="$(python3 - "$conversation_id" <<'PY'
import json
import sys

print(json.dumps({"conversationId": sys.argv[1]}, ensure_ascii=False))
PY
    )"
    request_payload="$(build_tool_call_payload "call-cancel-1" "cancel_conversation" "$arguments_json")"
    run_session_request "$request_payload"
    ;;
  *)
    fail "Unbekannter Befehl: $command"
    ;;
esac
