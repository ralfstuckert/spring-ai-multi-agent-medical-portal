#!/usr/bin/env bash
set -euo pipefail

DENTIST_URL="${DENTIST_URL:-http://localhost:8081}"
OPHTHALMOLOGIST_URL="${OPHTHALMOLOGIST_URL:-http://localhost:8082}"
PHASE="${A2A_PHASE:-ROUTING}"
CHANNEL="${A2A_CHANNEL:-REST}"

fail() {
  printf '[a2a-demo] FEHLER: %s\n' "$*" >&2
  exit 1
}

require_command() {
  command -v "$1" >/dev/null 2>&1 || fail "Benötigtes Kommando fehlt: $1"
}

usage() {
  cat <<'EOF'
Usage:
  bash scripts/a2a-curl-demo.sh [options] dentist-card
  bash scripts/a2a-curl-demo.sh [options] ophthalmologist-card
  bash scripts/a2a-curl-demo.sh [options] dentist --message "<text>" [--conversation-id <id>]
  bash scripts/a2a-curl-demo.sh [options] ophthalmologist --message "<text>" [--conversation-id <id>]
  bash scripts/a2a-curl-demo.sh [options] send --url <agent-url> --message "<text>" [--conversation-id <id>]
  bash scripts/a2a-curl-demo.sh help

Options:
  --dentist-url <url>                Base URL des Dentist-Agents. Default: http://localhost:8081
  --ophthalmologist-url <url>        Base URL des Ophthalmologist-Agents. Default: http://localhost:8082
  --url <url>                        Base URL für den generischen send-Befehl
  --conversation-id <id>             Context-/Task-Id der A2A-Message; Default wird automatisch erzeugt
  --message <text>                   User-Nachricht für den Agenten
  --phase <phase>                    workflowState.phase im DataPart. Default: ROUTING
  --channel <channel>                channel im DataPart. Default: REST

Examples:
  bash scripts/a2a-curl-demo.sh dentist-card
  bash scripts/a2a-curl-demo.sh dentist --message "Morgen Zahnarzt in Berlin"
  bash scripts/a2a-curl-demo.sh ophthalmologist --message "Morgen Augenarzt in Berlin"
  bash scripts/a2a-curl-demo.sh send --url http://localhost:8081 --message "Morgen Zahnarzt in Hamburg"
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

ensure_success_response() {
  local payload="$1"
  printf '%s' "$payload" | python3 -c '
import json
import sys

payload = sys.stdin.read()
if not payload.strip():
    sys.exit(0)

document = json.loads(payload)
if "task" not in document and "msg" not in document:
    print(json.dumps(document, ensure_ascii=False, indent=2), file=sys.stderr)
    sys.exit(1)
'
}

http_get_json() {
  local url="$1"
  local response

  response="$(curl -sS "$url")"
  pretty_print_json "$response"
}

build_send_payload() {
  local conversation_id="$1"
  local message="$2"
  local phase="$3"
  local channel="$4"

  python3 - "$conversation_id" "$message" "$phase" "$channel" <<'PY'
import json
import sys

conversation_id, message, phase, channel = sys.argv[1:5]
print(json.dumps({
    "message": {
        "messageId": f"{conversation_id}-message",
        "contextId": conversation_id,
        "taskId": conversation_id,
        "role": "ROLE_USER",
        "content": [
            {
                "text": message
            },
            {
                "data": {
                    "data": {
                        "workflowState": {
                            "phase": phase,
                            "context": {}
                        },
                        "knownFacts": [],
                        "channel": channel
                    }
                }
            },
        ],
        "metadata": {
            "conversationId": conversation_id
        }
    }
}, ensure_ascii=False))
PY
}

post_send_message() {
  local base_url="$1"
  local conversation_id="$2"
  local message="$3"
  local payload
  local response

  payload="$(build_send_payload "$conversation_id" "$message" "$PHASE" "$CHANNEL")"
  response="$(curl -sS "${base_url%/}/v1/message:send" \
    -H 'Content-Type: application/json' \
    -d "$payload")"
  ensure_success_response "$response"
  pretty_print_json "$response"
}

command=""
base_url=""
conversation_id=""
message=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    help|dentist-card|ophthalmologist-card|dentist|ophthalmologist|send)
      [[ -z "$command" ]] || fail "Mehrere Befehle angegeben: $command und $1"
      command="$1"
      shift
      ;;
    --dentist-url)
      [[ $# -ge 2 ]] || fail "--dentist-url erwartet einen Wert."
      DENTIST_URL="$2"
      shift 2
      ;;
    --ophthalmologist-url)
      [[ $# -ge 2 ]] || fail "--ophthalmologist-url erwartet einen Wert."
      OPHTHALMOLOGIST_URL="$2"
      shift 2
      ;;
    --url)
      [[ $# -ge 2 ]] || fail "--url erwartet einen Wert."
      base_url="$2"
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
    --phase)
      [[ $# -ge 2 ]] || fail "--phase erwartet einen Wert."
      PHASE="$2"
      shift 2
      ;;
    --channel)
      [[ $# -ge 2 ]] || fail "--channel erwartet einen Wert."
      CHANNEL="$2"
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

if [[ -z "$conversation_id" ]]; then
  case "$command" in
    dentist) conversation_id="demo-dentist-$(date +%s)" ;;
    ophthalmologist) conversation_id="demo-ophthalmologist-$(date +%s)" ;;
    send) conversation_id="demo-a2a-$(date +%s)" ;;
  esac
fi

case "$command" in
  help)
    usage
    ;;
  dentist-card)
    http_get_json "${DENTIST_URL%/}/.well-known/agent-card.json"
    ;;
  ophthalmologist-card)
    http_get_json "${OPHTHALMOLOGIST_URL%/}/.well-known/agent-card.json"
    ;;
  dentist)
    [[ -n "$message" ]] || fail "--message ist für den dentist-Befehl erforderlich."
    post_send_message "$DENTIST_URL" "$conversation_id" "$message"
    ;;
  ophthalmologist)
    [[ -n "$message" ]] || fail "--message ist für den ophthalmologist-Befehl erforderlich."
    post_send_message "$OPHTHALMOLOGIST_URL" "$conversation_id" "$message"
    ;;
  send)
    [[ -n "$base_url" ]] || fail "--url ist für den send-Befehl erforderlich."
    [[ -n "$message" ]] || fail "--message ist für den send-Befehl erforderlich."
    post_send_message "$base_url" "$conversation_id" "$message"
    ;;
  *)
    fail "Unbekannter Befehl: $command"
    ;;
esac
