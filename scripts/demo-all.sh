#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ORCHESTRATOR_BASE_URL="${ORCHESTRATOR_BASE_URL:-http://localhost:9080}"
MCP_URL="${MCP_URL:-${ORCHESTRATOR_BASE_URL%/}/mcp}"
DENTIST_URL="${DENTIST_URL:-http://localhost:9081}"
OPHTHALMOLOGIST_URL="${OPHTHALMOLOGIST_URL:-http://localhost:9082}"
DENTIST_PROVIDER_A_MCP_URL="${DENTIST_PROVIDER_A_MCP_URL:-http://localhost:9093/mcp}"
DENTIST_PROVIDER_B_MCP_URL="${DENTIST_PROVIDER_B_MCP_URL:-http://localhost:9094/mcp}"
OPHTHALMOLOGIST_PROVIDER_A_MCP_URL="${OPHTHALMOLOGIST_PROVIDER_A_MCP_URL:-http://localhost:9095/mcp}"
OPHTHALMOLOGIST_PROVIDER_B_MCP_URL="${OPHTHALMOLOGIST_PROVIDER_B_MCP_URL:-http://localhost:9096/mcp}"
MCP_MESSAGE="${MCP_MESSAGE:-Morgen Zahnarzt in Berlin}"
DENTIST_MESSAGE="${DENTIST_MESSAGE:-Morgen Zahnarzt in Berlin}"
OPHTHALMOLOGIST_MESSAGE="${OPHTHALMOLOGIST_MESSAGE:-Morgen Augenarzt in Berlin}"
SKIP_ORCHESTRATOR=false
SKIP_AGENTS=false
SKIP_BACKENDS=false

fail() {
  printf '[demo-all] FEHLER: %s\n' "$*" >&2
  exit 1
}

require_command() {
  command -v "$1" >/dev/null 2>&1 || fail "Benötigtes Kommando fehlt: $1"
}

usage() {
  cat <<'EOF'
Usage:
  bash scripts/demo-all.sh [options]
  bash scripts/demo-all.sh help

Options:
  --orchestrator-url <url>                   Base URL des Orchestrators. Default: http://localhost:9080
  --mcp-url <url>                            Vollständige MCP-URL. Default: <orchestrator-url>/mcp
  --dentist-url <url>                        Base URL des Dentist-Agents. Default: http://localhost:9081
  --ophthalmologist-url <url>                Base URL des Ophthalmologist-Agents. Default: http://localhost:9082
  --dentist-provider-a-mcp-url <url>         MCP-URL des Dentist-Provider-A-Servers. Default: http://localhost:9093/mcp
  --dentist-provider-b-mcp-url <url>         MCP-URL des Dentist-Provider-B-Servers. Default: http://localhost:9094/mcp
  --ophthalmologist-provider-a-mcp-url <url> MCP-URL des Ophthalmologist-Provider-A-Servers. Default: http://localhost:9095/mcp
  --ophthalmologist-provider-b-mcp-url <url> MCP-URL des Ophthalmologist-Provider-B-Servers. Default: http://localhost:9096/mcp
  --mcp-message <text>                       Demo-Nachricht für den Orchestrator via MCP
  --dentist-message <text>                   Demo-Nachricht für den Dentist-Agent
  --ophthalmologist-message <text>           Demo-Nachricht für den Ophthalmologist-Agent
  --skip-orchestrator                        Überspringt Orchestrator-Checks
  --skip-agents                              Überspringt direkte Agent-Checks
  --skip-backends                            Überspringt direkte Mock-MCP-Checks
EOF
}

log() {
  printf '[demo-all] %s\n' "$*"
}

print_section() {
  printf '\n[demo-all] %s\n' "$*"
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

extract_conversation_id() {
  python3 -c '
import json
import sys

document = json.load(sys.stdin)
value = document.get("conversationId")
if not value:
    raise SystemExit(1)
print(value)
'
}

command="${1:-}"
if [[ "$command" == "help" ]]; then
  usage
  exit 0
fi

while [[ $# -gt 0 ]]; do
  case "$1" in
    help)
      usage
      exit 0
      ;;
    --orchestrator-url)
      [[ $# -ge 2 ]] || fail "--orchestrator-url erwartet einen Wert."
      ORCHESTRATOR_BASE_URL="$2"
      MCP_URL="${ORCHESTRATOR_BASE_URL%/}/mcp"
      shift 2
      ;;
    --mcp-url)
      [[ $# -ge 2 ]] || fail "--mcp-url erwartet einen Wert."
      MCP_URL="$2"
      shift 2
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
    --dentist-provider-a-mcp-url)
      [[ $# -ge 2 ]] || fail "--dentist-provider-a-mcp-url erwartet einen Wert."
      DENTIST_PROVIDER_A_MCP_URL="$2"
      shift 2
      ;;
    --dentist-provider-b-mcp-url)
      [[ $# -ge 2 ]] || fail "--dentist-provider-b-mcp-url erwartet einen Wert."
      DENTIST_PROVIDER_B_MCP_URL="$2"
      shift 2
      ;;
    --ophthalmologist-provider-a-mcp-url)
      [[ $# -ge 2 ]] || fail "--ophthalmologist-provider-a-mcp-url erwartet einen Wert."
      OPHTHALMOLOGIST_PROVIDER_A_MCP_URL="$2"
      shift 2
      ;;
    --ophthalmologist-provider-b-mcp-url)
      [[ $# -ge 2 ]] || fail "--ophthalmologist-provider-b-mcp-url erwartet einen Wert."
      OPHTHALMOLOGIST_PROVIDER_B_MCP_URL="$2"
      shift 2
      ;;
    --mcp-message)
      [[ $# -ge 2 ]] || fail "--mcp-message erwartet einen Wert."
      MCP_MESSAGE="$2"
      shift 2
      ;;
    --dentist-message)
      [[ $# -ge 2 ]] || fail "--dentist-message erwartet einen Wert."
      DENTIST_MESSAGE="$2"
      shift 2
      ;;
    --ophthalmologist-message)
      [[ $# -ge 2 ]] || fail "--ophthalmologist-message erwartet einen Wert."
      OPHTHALMOLOGIST_MESSAGE="$2"
      shift 2
      ;;
    --skip-orchestrator)
      SKIP_ORCHESTRATOR=true
      shift
      ;;
    --skip-agents)
      SKIP_AGENTS=true
      shift
      ;;
    --skip-backends)
      SKIP_BACKENDS=true
      shift
      ;;
    *)
      fail "Unbekanntes Argument: $1"
      ;;
  esac
done

require_command bash
require_command curl
require_command python3

if [[ "$SKIP_ORCHESTRATOR" == "false" ]]; then
  print_section "Orchestrator"
  log "Prüfe Root-Endpoint auf ${ORCHESTRATOR_BASE_URL%/}/"
  root_response="$(curl -sS "${ORCHESTRATOR_BASE_URL%/}/")"
  if [[ "$root_response" == \{* || "$root_response" == \[* ]]; then
    pretty_print_json "$root_response"
  else
    printf '%s\n' "$root_response"
  fi

  log "Prüfe MCP-Preflight"
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --url "$MCP_URL" preflight

  log "Liste MCP-Tools"
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --url "$MCP_URL" list-tools

  log "Erzeuge Conversation via REST für nachfolgenden MCP-Step"
  create_response="$(curl -sS -X POST "${ORCHESTRATOR_BASE_URL%/}/api/conversations")"
  conversation_id="$(printf '%s' "$create_response" | extract_conversation_id)" || fail "Conversation-ID konnte nicht aus der REST-Antwort gelesen werden."
  pretty_print_json "$create_response"

  log "Führe MCP conversation_step für $conversation_id aus"
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" \
    --url "$MCP_URL" \
    step \
    --conversation-id "$conversation_id" \
    --message "$MCP_MESSAGE"

  log "Lese Conversation-State für $conversation_id via MCP"
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" \
    --url "$MCP_URL" \
    state \
    --conversation-id "$conversation_id"
fi

if [[ "$SKIP_AGENTS" == "false" ]]; then
  print_section "Dentist-Agent"
  bash "$ROOT_DIR/scripts/a2a-curl-demo.sh" --dentist-url "$DENTIST_URL" dentist-card
  bash "$ROOT_DIR/scripts/a2a-curl-demo.sh" \
    --dentist-url "$DENTIST_URL" \
    dentist \
    --message "$DENTIST_MESSAGE"

  print_section "Ophthalmologist-Agent"
  bash "$ROOT_DIR/scripts/a2a-curl-demo.sh" --ophthalmologist-url "$OPHTHALMOLOGIST_URL" ophthalmologist-card
  bash "$ROOT_DIR/scripts/a2a-curl-demo.sh" \
    --ophthalmologist-url "$OPHTHALMOLOGIST_URL" \
    ophthalmologist \
    --message "$OPHTHALMOLOGIST_MESSAGE"
fi

if [[ "$SKIP_BACKENDS" == "false" ]]; then
  print_section "Provider MCP Backends"
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --origin http://localhost --url "$DENTIST_PROVIDER_A_MCP_URL" list-tools
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --origin http://localhost --url "$DENTIST_PROVIDER_B_MCP_URL" list-tools
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --origin http://localhost --url "$OPHTHALMOLOGIST_PROVIDER_A_MCP_URL" list-tools
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --origin http://localhost --url "$OPHTHALMOLOGIST_PROVIDER_B_MCP_URL" list-tools

  log "Führe Beispiel-Tool-Calls gegen Dentist- und Ophthalmologist-Provider-A aus"
  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" \
    --origin http://localhost \
    --url "$DENTIST_PROVIDER_A_MCP_URL" \
    call-tool \
    --tool search_dentist_appointments \
    --arguments-json '{"city":"Berlin","appointmentDate":"2026-03-23"}'

  bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" \
    --origin http://localhost \
    --url "$OPHTHALMOLOGIST_PROVIDER_A_MCP_URL" \
    call-tool \
    --tool search_ophthalmologist_appointments \
    --arguments-json '{"city":"Berlin","appointmentDate":"2026-03-23"}'
fi

print_section "Fertig"
log "Demo-Checks abgeschlossen."
