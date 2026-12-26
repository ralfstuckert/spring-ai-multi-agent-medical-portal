#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$(mktemp -d "${TMPDIR:-/tmp}/multiagent-smoke.XXXXXX")"
PIDS=()
TEMP_FILES=()
STOP_POSTGRES_ON_EXIT=false
DROP_SMOKE_DB_ON_EXIT=false
SMOKE_DB_NAME=""

cleanup() {
  local exit_code=$?

  for pid in "${PIDS[@]:-}"; do
    if kill -0 "$pid" 2>/dev/null; then
      kill "$pid" 2>/dev/null || true
      wait "$pid" 2>/dev/null || true
    fi
  done

  if [[ "$DROP_SMOKE_DB_ON_EXIT" == "true" && -n "$SMOKE_DB_NAME" ]]; then
    docker exec multiagent-postgres \
      psql -U multiagent -d postgres \
      -v ON_ERROR_STOP=1 \
      -c "DROP DATABASE IF EXISTS ${SMOKE_DB_NAME} WITH (FORCE);" >/dev/null 2>&1 || true
  fi

  if [[ "$STOP_POSTGRES_ON_EXIT" == "true" ]]; then
    (
      cd "$ROOT_DIR"
      docker compose stop postgres >/dev/null 2>&1 || true
    )
  fi

  rm -f "${TEMP_FILES[@]:-}" 2>/dev/null || true

  exit "$exit_code"
}
trap cleanup EXIT

log() {
  printf '[smoke] %s\n' "$*"
}

fail() {
  printf '[smoke] FEHLER: %s\n' "$*" >&2
  exit 1
}

source "$ROOT_DIR/scripts/language-model.sh"

require_command() {
  command -v "$1" >/dev/null 2>&1 || fail "Benötigtes Kommando fehlt: $1"
}

ensure_port_available() {
  local port="$1"
  if lsof -iTCP:"$port" -sTCP:LISTEN -n -P >/dev/null 2>&1; then
    fail "Port $port ist bereits belegt. Bitte laufende Prozesse beenden und erneut starten."
  fi
}

wait_for_postgres() {
  local attempts=40
  local status=""

  for _ in $(seq 1 "$attempts"); do
    status="$(docker inspect -f '{{.State.Health.Status}}' multiagent-postgres 2>/dev/null || true)"
    if [[ "$status" == "healthy" ]]; then
      log "Postgres ist healthy."
      return 0
    fi
    sleep 2
  done

  fail "Postgres wurde nicht healthy. Letzter Health-Status: ${status:-unbekannt}"
}

prepare_smoke_database() {
  SMOKE_DB_NAME="multiagent_smoke_$(date +%s)"
  docker exec multiagent-postgres \
    psql -U multiagent -d postgres \
    -v ON_ERROR_STOP=1 \
    -c "CREATE DATABASE ${SMOKE_DB_NAME};" >/dev/null
  DROP_SMOKE_DB_ON_EXIT=true
  export ORCHESTRATOR_DB_URL="jdbc:postgresql://localhost:5432/${SMOKE_DB_NAME}"
  export DENTIST_DB_URL="jdbc:postgresql://localhost:5432/${SMOKE_DB_NAME}"
  export OPHTHALMOLOGIST_DB_URL="jdbc:postgresql://localhost:5432/${SMOKE_DB_NAME}"
  log "Temporäre Smoke-Datenbank ${SMOKE_DB_NAME} angelegt."
}

wait_for_http_status() {
  local name="$1"
  local url="$2"
  local status_pattern="$3"
  local log_file="${4:-}"
  local attempts=60
  local status=""

  for _ in $(seq 1 "$attempts"); do
    status="$(curl -sS -o /dev/null -w '%{http_code}' "$url" || true)"
    if [[ "$status" =~ $status_pattern ]]; then
      log "$name antwortet auf $url mit HTTP $status."
      return 0
    fi
    sleep 2
  done

  if [[ -n "$log_file" && -f "$log_file" ]]; then
    printf '[smoke] Letzte Logzeilen aus %s:\n' "$log_file" >&2
    tail -n 60 "$log_file" >&2 || true
  fi
  fail "$name ist nicht rechtzeitig erreichbar geworden. Letzter HTTP-Status: ${status:-000}"
}

wait_for_mcp_tools() {
  local name="$1"
  local url="$2"
  local first_tool="$3"
  local second_tool="$4"
  local log_file="${5:-}"
  local attempts=40
  local output=""

  for _ in $(seq 1 "$attempts"); do
    if output="$(bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --origin http://localhost --url "$url" list-tools 2>/dev/null)"; then
      if [[ "$output" == *"$first_tool"* && "$output" == *"$second_tool"* ]]; then
        log "$name exponiert die erwarteten MCP-Tools auf $url."
        return 0
      fi
    fi
    sleep 2
  done

  if [[ -n "$log_file" && -f "$log_file" ]]; then
    printf '[smoke] Letzte Logzeilen aus %s:\n' "$log_file" >&2
    tail -n 60 "$log_file" >&2 || true
  fi
  fail "$name exponiert nicht rechtzeitig die erwarteten MCP-Tools."
}

json_get() {
  local path="$1"
  python3 -c '
import json
import sys

value = json.load(sys.stdin)
for part in sys.argv[1].split("."):
    if not part:
        continue
    if part.isdigit():
        value = value[int(part)]
    else:
        value = value[part]

if isinstance(value, bool):
    print("true" if value else "false")
elif value is None:
    print("")
elif isinstance(value, (dict, list)):
    print(json.dumps(value, ensure_ascii=False))
else:
    print(value)
' "$path"
}

assert_json_equals() {
  local json_payload="$1"
  local path="$2"
  local expected="$3"
  local actual

  actual="$(printf '%s' "$json_payload" | json_get "$path")"
  if [[ "$actual" != "$expected" ]]; then
    printf '[smoke] Unerwarteter JSON-Wert für %s. Erwartet: %s, erhalten: %s\n' "$path" "$expected" "$actual" >&2
    printf '[smoke] Antwort: %s\n' "$json_payload" >&2
    exit 1
  fi
}

assert_json_not_empty() {
  local json_payload="$1"
  local path="$2"
  local actual

  actual="$(printf '%s' "$json_payload" | json_get "$path")"
  if [[ -z "$actual" ]]; then
    printf '[smoke] JSON-Feld %s ist leer.\n' "$path" >&2
    printf '[smoke] Antwort: %s\n' "$json_payload" >&2
    exit 1
  fi
}

assert_contains() {
  local haystack="$1"
  local needle="$2"
  if [[ "$haystack" != *"$needle"* ]]; then
    printf '[smoke] Erwarteter Text fehlt: %s\n' "$needle" >&2
    printf '[smoke] Inhalt: %s\n' "$haystack" >&2
    exit 1
  fi
}

check_mcp_preflight() {
  local headers_file
  local body_file
  local status=""

  headers_file="$(mktemp)"
  body_file="$(mktemp)"
  TEMP_FILES+=("$headers_file" "$body_file")

  status="$(curl -sS -o "$body_file" -D "$headers_file" -w '%{http_code}' \
    -X OPTIONS \
    -H 'Origin: https://chatgpt.com' \
    -H 'Access-Control-Request-Method: POST' \
    -H 'Access-Control-Request-Headers: content-type,mcp-session-id,mcp-protocol-version' \
    http://localhost:9080/mcp/actions)"

  [[ "$status" == "204" ]] || fail "MCP-Preflight liefert HTTP $status statt 204."
  grep -qi '^Access-Control-Allow-Origin: https://chatgpt.com' "$headers_file" || fail "MCP-Preflight erlaubt den ChatGPT-Origin nicht."
  grep -qi '^Access-Control-Allow-Methods: .*POST' "$headers_file" || fail "MCP-Preflight erlaubt POST nicht."
  grep -qi '^Access-Control-Allow-Headers: .*mcp-session-id' "$headers_file" || fail "MCP-Preflight erlaubt den Session-Header nicht."
  log "MCP-Preflight für ChatGPT ist erreichbar."
}

find_boot_jar() {
  local module="$1"
  find "$ROOT_DIR/$module/target" -maxdepth 1 -name '*.jar' ! -name '*.original' | head -n 1
}

start_jar() {
  local name="$1"
  local module="$2"
  local log_file="$LOG_DIR/${name}.log"
  local jar_file
  shift 2

  jar_file="$(find_boot_jar "$module")"
  [[ -n "$jar_file" ]] || fail "Kein ausführbares JAR für $module gefunden."

  log "Starte $name über $(basename "$jar_file") ..."
  java -jar "$jar_file" "$@" >"$log_file" 2>&1 &
  PIDS+=("$!")
}

# Steht der Fachagent $1 im Verzeichnis der Registry?
wait_for_registration() {
  local name="$1"
  for _ in $(seq 1 60); do
    if curl -fsS "http://localhost:9083/.well-known/ai-catalog.json" 2>/dev/null \
      | grep -q "\"urn:air:medical-portal.example:$name\""; then
      log "$name ist bei der Registry angemeldet."
      return 0
    fi
    sleep 1
  done
  tail -n 60 "$LOG_DIR/$name.log" >&2 || true
  fail "$name hat sich nicht rechtzeitig bei der Registry angemeldet."
}

check_sse_stream() {
  local conversation_id="$1"
  local headers_file
  local body_file
  local curl_exit=0

  headers_file="$(mktemp)"
  body_file="$(mktemp)"
  TEMP_FILES+=("$headers_file" "$body_file")

  curl -sS -N --max-time 2 \
    -D "$headers_file" \
    "http://localhost:9080/api/conversations/$conversation_id/events" \
    -o "$body_file" || curl_exit=$?

  if [[ "$curl_exit" -ne 0 && "$curl_exit" -ne 28 ]]; then
    fail "SSE-Stream für Conversation $conversation_id konnte nicht geöffnet werden."
  fi

  grep -qi '^Content-Type: text/event-stream' "$headers_file" || fail "SSE-Endpoint liefert keinen text/event-stream Content-Type."
  grep -q 'event:conversation' "$body_file" || fail "SSE-Stream enthält kein conversation-Event."
  grep -q "$conversation_id" "$body_file" || fail "SSE-Stream enthält nicht die erwartete Conversation-ID."
  log "SSE-Stream für $conversation_id ist erreichbar."
}

post_json() {
  local url="$1"
  local body="${2:-}"
  local response=""
  local response_file
  local status=""

  response_file="$(mktemp)"
  TEMP_FILES+=("$response_file")

  if [[ -n "$body" ]]; then
    status="$(curl -sS -o "$response_file" -w '%{http_code}' -H 'Content-Type: application/json' -d "$body" "$url")"
  else
    status="$(curl -sS -o "$response_file" -w '%{http_code}' -X POST "$url")"
  fi

  response="$(cat "$response_file")"
  [[ "$status" =~ ^2[0-9][0-9]$ ]] || fail "HTTP $status von $url: $response"
  [[ -n "$response" ]] || fail "Leere HTTP-Antwort von $url mit HTTP $status"
  printf '%s' "$response"
}

require_command docker
require_command curl
require_command mvn
require_command python3
require_command lsof
require_command java
check_language_model
log "Sprachmodell: $LLM_NAME (MEDICAL_LLM=$MEDICAL_LLM)"

for port in 9080 9081 9082 9083 9093 9094 9095 9096; do
  ensure_port_available "$port"
done

build_log="$LOG_DIR/build.log"
log "Baue ausführbare JARs ..."
(
  cd "$ROOT_DIR"
  mvn -q -Dkotlin.compiler.incremental=false -DskipTests clean package >"$build_log" 2>&1
) || {
  printf '[smoke] Letzte Logzeilen aus %s:\n' "$build_log" >&2
  tail -n 80 "$build_log" >&2 || true
  fail "Build für Smoke-Test ist fehlgeschlagen."
}
log "Build abgeschlossen."

postgres_running_before="$(docker inspect -f '{{.State.Running}}' multiagent-postgres 2>/dev/null || true)"
if [[ "$postgres_running_before" != "true" ]]; then
  STOP_POSTGRES_ON_EXIT=true
fi

log "Starte Postgres über docker compose ..."
(
  cd "$ROOT_DIR"
  docker compose up -d postgres >/dev/null
)
wait_for_postgres
prepare_smoke_database

start_jar agent-registry-service agent-registry-service
start_jar dentist-provider-a-mcp-mock provider-mcp-mock --spring.profiles.active=dentist-a
start_jar dentist-provider-b-mcp-mock provider-mcp-mock --spring.profiles.active=dentist-b
start_jar ophthalmologist-provider-a-mcp-mock provider-mcp-mock --spring.profiles.active=ophthalmologist-a
start_jar ophthalmologist-provider-b-mcp-mock provider-mcp-mock --spring.profiles.active=ophthalmologist-b
start_jar dentist-agent-service dentist-agent-service
start_jar ophthalmologist-agent-service ophthalmologist-agent-service
ophthalmologist_pid="${PIDS[${#PIDS[@]}-1]}"
start_jar orchestrator-service orchestrator-service

wait_for_mcp_tools "Dentist Provider A" "http://localhost:9093/mcp" "search_dentist_appointments" "book_dentist_appointment" "$LOG_DIR/dentist-provider-a-mcp-mock.log"
wait_for_mcp_tools "Dentist Provider B" "http://localhost:9094/mcp" "search_dentist_appointments" "book_dentist_appointment" "$LOG_DIR/dentist-provider-b-mcp-mock.log"
wait_for_mcp_tools "Ophthalmologist Provider A" "http://localhost:9095/mcp" "search_ophthalmologist_appointments" "book_ophthalmologist_appointment" "$LOG_DIR/ophthalmologist-provider-a-mcp-mock.log"
wait_for_mcp_tools "Ophthalmologist Provider B" "http://localhost:9096/mcp" "search_ophthalmologist_appointments" "book_ophthalmologist_appointment" "$LOG_DIR/ophthalmologist-provider-b-mcp-mock.log"
wait_for_http_status "Dentist Agent" "http://localhost:9081/.well-known/agent-card.json" '^200$' "$LOG_DIR/dentist-agent-service.log"
wait_for_http_status "Ophthalmologist Agent" "http://localhost:9082/.well-known/agent-card.json" '^200$' "$LOG_DIR/ophthalmologist-agent-service.log"
wait_for_registration dentist-agent-service
wait_for_registration ophthalmologist-agent-service
wait_for_http_status "Orchestrator" "http://localhost:9080/actuator/health" '^200$' "$LOG_DIR/orchestrator-service.log"
wait_for_http_status "Orchestrator Root" "http://localhost:9080/" '^200$' "$LOG_DIR/orchestrator-service.log"

dentist_card="$(curl -fsS http://localhost:9081/.well-known/agent-card.json)"
ophthalmologist_card="$(curl -fsS http://localhost:9082/.well-known/agent-card.json)"
orchestrator_root="$(curl -fsS http://localhost:9080/)"
assert_json_equals "$dentist_card" "name" "dentist-agent-service"
assert_json_equals "$ophthalmologist_card" "name" "ophthalmologist-agent-service"
for card in "$dentist_card" "$ophthalmologist_card"; do
  assert_json_equals "$card" "supportedInterfaces.0.protocolBinding" "HTTP+JSON"
  assert_json_equals "$card" "supportedInterfaces.0.protocolVersion" "1.0"
done
assert_contains "$orchestrator_root" "orchestrator-mcp-server"
assert_contains "$orchestrator_root" "/mcp"
check_mcp_preflight
log "A2A-1.0-AgentCards sind erreichbar."

a2a_send() {
  local base_url="$1"
  local context_id="$2"
  local task_id="$3"
  local text="$4"
  local payload

  payload="$(python3 - "$context_id" "$task_id" "$text" <<'PY'
import json
import sys
import uuid

context_id, task_id, text = sys.argv[1:4]
message = {"messageId": str(uuid.uuid4()), "contextId": context_id, "role": "ROLE_USER", "parts": [{"text": text}]}
if task_id:
    message["taskId"] = task_id
print(json.dumps({"message": message}, ensure_ascii=False))
PY
)"
  # Without this header an A2A 1.0 server treats the request as protocol version 0.3
  curl -fsS -H 'Content-Type: application/json' -H 'A2A-Version: 1.0' -d "$payload" "${base_url%/}/message:send" \
    || fail "A2A-Nachricht an $base_url fehlgeschlagen"
}

a2a_context="smoke-a2a-$(date +%s)"
a2a_search="$(a2a_send http://localhost:9081 "$a2a_context" "" "Morgen Zahnarzt in Berlin")"
assert_json_equals "$a2a_search" "task.status.state" "TASK_STATE_INPUT_REQUIRED"
a2a_task_id="$(printf '%s' "$a2a_search" | json_get "task.id")"
a2a_selection="$(a2a_send http://localhost:9081 "$a2a_context" "$a2a_task_id" "1")"
assert_json_equals "$a2a_selection" "task.id" "$a2a_task_id"
assert_json_equals "$a2a_selection" "task.status.state" "TASK_STATE_INPUT_REQUIRED"
a2a_booking="$(a2a_send http://localhost:9081 "$a2a_context" "$a2a_task_id" "ja")"
assert_json_equals "$a2a_booking" "task.status.state" "TASK_STATE_COMPLETED"
assert_contains "$a2a_booking" "DEN-PROV-A-DPA-1"
log "A2A-Task direkt am Dentist-Agent bis zur Buchung abgeschlossen."

dentist_conversation="$(post_json "http://localhost:9080/api/conversations")"
assert_json_not_empty "$dentist_conversation" "conversationId"
dentist_conversation_id="$(printf '%s' "$dentist_conversation" | json_get "conversationId")"
check_sse_stream "$dentist_conversation_id"

dentist_search="$(post_json "http://localhost:9080/api/conversations/$dentist_conversation_id/messages" '{"userMessage":"Morgen Zahnarzt in Berlin"}')"
assert_json_equals "$dentist_search" "route" "dentist-agent-service"
assert_json_equals "$dentist_search" "status" "ACTIVE"
assert_json_equals "$dentist_search" "workflowPhase" "SEARCH_RESULTS_READY"
assert_contains "$dentist_search" "Praxisverbund Zahn"

dentist_selection="$(post_json "http://localhost:9080/api/conversations/$dentist_conversation_id/messages" '{"userMessage":"1"}')"
assert_json_equals "$dentist_selection" "workflowPhase" "AWAITING_CONFIRMATION"
assert_contains "$dentist_selection" "vorgemerkt"

# Another time of the same practice replaces the held one; nothing is booked yet
dentist_change="$(post_json "http://localhost:9080/api/conversations/$dentist_conversation_id/messages" '{"userMessage":"lieber 09:50"}')"
assert_json_equals "$dentist_change" "workflowPhase" "AWAITING_CONFIRMATION"
assert_contains "$dentist_change" "DPA-2"

dentist_booking="$(post_json "http://localhost:9080/api/conversations/$dentist_conversation_id/messages" '{"userMessage":"ja"}')"
assert_json_equals "$dentist_booking" "status" "COMPLETED"
assert_json_equals "$dentist_booking" "workflowPhase" "BOOKED"
assert_contains "$dentist_booking" "DEN-PROV-A-DPA-2"
log "Dentist-Flow erfolgreich gebucht."

ophthalmologist_conversation="$(post_json "http://localhost:9080/api/conversations")"
assert_json_not_empty "$ophthalmologist_conversation" "conversationId"
ophthalmologist_conversation_id="$(printf '%s' "$ophthalmologist_conversation" | json_get "conversationId")"

ophthalmologist_search="$(post_json "http://localhost:9080/api/conversations/$ophthalmologist_conversation_id/messages" '{"userMessage":"Morgen Augenarzt in Berlin"}')"
assert_json_equals "$ophthalmologist_search" "route" "ophthalmologist-agent-service"
assert_json_equals "$ophthalmologist_search" "status" "ACTIVE"
assert_json_equals "$ophthalmologist_search" "workflowPhase" "SEARCH_RESULTS_READY"
assert_contains "$ophthalmologist_search" "Augenzentrum"

ophthalmologist_selection="$(post_json "http://localhost:9080/api/conversations/$ophthalmologist_conversation_id/messages" '{"userMessage":"1"}')"
assert_json_equals "$ophthalmologist_selection" "workflowPhase" "AWAITING_CONFIRMATION"
assert_contains "$ophthalmologist_selection" "vorgemerkt"

ophthalmologist_booking="$(post_json "http://localhost:9080/api/conversations/$ophthalmologist_conversation_id/messages" '{"userMessage":"ja"}')"
assert_json_equals "$ophthalmologist_booking" "status" "COMPLETED"
assert_json_equals "$ophthalmologist_booking" "workflowPhase" "BOOKED"
assert_contains "$ophthalmologist_booking" "OPH-PROV-A-OPA-1"
log "Ophthalmologist-Flow erfolgreich gebucht."

unclear_conversation_id="$(post_json "http://localhost:9080/api/conversations" | json_get "conversationId")"
unclear_answer="$(post_json "http://localhost:9080/api/conversations/$unclear_conversation_id/messages" '{"userMessage":"Ich brauche einen Termin"}')"
assert_json_equals "$unclear_answer" "route" ""
assert_json_equals "$unclear_answer" "workflowPhase" "ROUTING"
assert_contains "$unclear_answer" "?"
log "Rückfrage bei unklarem Anliegen."

# The ophthalmologist agent joins during a conversation
kill "$ophthalmologist_pid"
wait "$ophthalmologist_pid" 2>/dev/null || true
joining_conversation_id="$(post_json "http://localhost:9080/api/conversations" | json_get "conversationId")"
joining_url="http://localhost:9080/api/conversations/$joining_conversation_id/messages"
joining_message='{"userMessage":"Ich brauche morgen einen Augenarzttermin in Berlin"}'
without_agent="$(post_json "$joining_url" "$joining_message")"
assert_json_equals "$without_agent" "route" ""
assert_json_equals "$without_agent" "workflowPhase" "ROUTING"
# It says what the portal can help with instead
grep -qiE 'zahn(arzt|ärzt|med)' <<< "$without_agent" || fail "Antwort nennt die Zahnarzttermine nicht: $without_agent"

start_jar ophthalmologist-agent-service ophthalmologist-agent-service
wait_for_registration ophthalmologist-agent-service
with_agent="$(post_json "$joining_url" "$joining_message")"
assert_json_equals "$with_agent" "route" "ophthalmologist-agent-service"
assert_json_equals "$with_agent" "workflowPhase" "SEARCH_RESULTS_READY"
log "Augenarzt-Agent kam während der Unterhaltung dazu."

log "Smoke-Test erfolgreich. Log-Verzeichnis: $LOG_DIR"
