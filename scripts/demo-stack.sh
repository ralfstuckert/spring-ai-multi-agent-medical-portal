#!/usr/bin/env bash
# Startet, prüft und stoppt den ganzen Stack des Portals für eine Vorführung.
#
#   bash scripts/demo-stack.sh start [--skip-build]
#   bash scripts/demo-stack.sh status
#   bash scripts/demo-stack.sh stop
#
# MEDICAL_LLM wählt den Anbieter des Sprachmodells: openai (ohne Angabe) oder anthropic. Gebraucht wird
# nur dessen Key, OPENAI_API_KEY oder ANTHROPIC_API_KEY.
# Prozess-IDs und Logs liegen in .demo/ im Projektverzeichnis.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
STATE_DIR="$ROOT_DIR/.demo"
POSTGRES_MARKER="$STATE_DIR/postgres-started"
READY_TIMEOUT_SECONDS=120
STOP_TIMEOUT_SECONDS=20

# name|modul|port|bereit-prüfung|argumente
SERVICES="dentist-provider-a|provider-mcp-mock|9093|mcp|--spring.profiles.active=dentist-a
dentist-provider-b|provider-mcp-mock|9094|mcp|--spring.profiles.active=dentist-b
ophthalmologist-provider-a|provider-mcp-mock|9095|mcp|--spring.profiles.active=ophthalmologist-a
ophthalmologist-provider-b|provider-mcp-mock|9096|mcp|--spring.profiles.active=ophthalmologist-b
dentist-agent|dentist-agent-service|9081|card|
ophthalmologist-agent|ophthalmologist-agent-service|9082|card|
orchestrator|orchestrator-service|9080|health|"

log() {
  printf '[demo] %s\n' "$*"
}

fail() {
  printf '[demo] FEHLER: %s\n' "$*" >&2
  exit 1
}

source "$ROOT_DIR/scripts/language-model.sh"

field() {
  printf '%s' "$1" | cut -d'|' -f"$2"
}

find_boot_jar() {
  find "$ROOT_DIR/$1/target" -maxdepth 1 -name '*.jar' ! -name '*.original' 2>/dev/null | head -n 1
}

pid_file() {
  printf '%s/%s.pid' "$STATE_DIR" "$1"
}

log_file() {
  printf '%s/%s.log' "$STATE_DIR" "$1"
}

# Prozess-ID eines Dienstes, nur wenn der Prozess noch läuft und das JAR des Dienstes ausführt
running_pid() {
  local name="$1" module="$2" file pid command
  file="$(pid_file "$name")"
  [[ -f "$file" ]] || return 1
  pid="$(cat "$file")"
  command="$(ps -o command= -p "$pid" 2>/dev/null || true)"
  [[ "$command" == *"java -jar $ROOT_DIR/$module/target/"* ]] || return 1
  printf '%s' "$pid"
}

port_busy() {
  lsof -iTCP:"$1" -sTCP:LISTEN -n -P >/dev/null 2>&1
}

is_ready() {
  local port="$1" check="$2"
  case "$check" in
    mcp)
      bash "$ROOT_DIR/scripts/mcp-curl-demo.sh" --origin http://localhost --url "http://localhost:$port/mcp" list-tools 2>/dev/null \
        | grep -q 'appointments'
      ;;
    card)
      curl -fsS -o /dev/null "http://localhost:$port/.well-known/agent-card.json" 2>/dev/null
      ;;
    health)
      curl -fsS -o /dev/null "http://localhost:$port/actuator/health" 2>/dev/null
      ;;
  esac
}

show_log_tail() {
  local file
  file="$(log_file "$1")"
  if [[ -f "$file" ]]; then
    printf '[demo] Letzte Zeilen aus %s:\n' "$file" >&2
    tail -n 40 "$file" >&2 || true
  fi
}

any_running() {
  local line
  while IFS= read -r line; do
    running_pid "$(field "$line" 1)" "$(field "$line" 2)" >/dev/null && return 0
  done <<< "$SERVICES"
  return 1
}

check_preconditions() {
  local command line port busy=""
  for command in docker java curl lsof mvn; do
    command -v "$command" >/dev/null 2>&1 || fail "Benötigtes Kommando fehlt: $command"
  done
  check_language_model
  any_running && fail "Der Stack läuft schon. Zustand: bash scripts/demo-stack.sh status"
  while IFS= read -r line; do
    port="$(field "$line" 3)"
    port_busy "$port" && busy="$busy $port"
  done <<< "$SERVICES"
  [[ -z "$busy" ]] || fail "Port belegt:$busy. Bitte den Prozess darauf beenden und erneut starten."
}

build() {
  log "Baue die JARs (beim ersten Mal lädt Maven auch Node und npm-Pakete, das dauert) ..."
  if ! (cd "$ROOT_DIR" && mvn -q -Dkotlin.compiler.incremental=false -DskipTests package >"$STATE_DIR/build.log" 2>&1); then
    tail -n 60 "$STATE_DIR/build.log" >&2 || true
    fail "Build fehlgeschlagen, ganzes Log: $STATE_DIR/build.log"
  fi
}

start_postgres() {
  local status=""
  if [[ "$(docker inspect -f '{{.State.Running}}' multiagent-postgres 2>/dev/null || true)" == "true" ]]; then
    log "Postgres läuft schon und bleibt nach stop an."
  else
    log "Starte Postgres ..."
    (cd "$ROOT_DIR" && docker compose up -d postgres >/dev/null 2>&1)
    touch "$POSTGRES_MARKER"
  fi
  for _ in $(seq 1 40); do
    status="$(docker inspect -f '{{.State.Health.Status}}' multiagent-postgres 2>/dev/null || true)"
    [[ "$status" == "healthy" ]] && return 0
    sleep 2
  done
  fail "Postgres wurde nicht bereit, Status: ${status:-unbekannt}"
}

start_services() {
  local line name module args jar
  while IFS= read -r line; do
    name="$(field "$line" 1)"
    module="$(field "$line" 2)"
    args="$(field "$line" 5)"
    jar="$(find_boot_jar "$module")"
    [[ -n "$jar" ]] || fail "Kein ausführbares JAR für $module. Ohne --skip-build starten."
    # shellcheck disable=SC2086 # args ist leer oder ein einzelnes Argument
    nohup java -jar "$jar" $args >"$(log_file "$name")" 2>&1 &
    printf '%s' "$!" >"$(pid_file "$name")"
    log "$name gestartet (Port $(field "$line" 3))."
  done <<< "$SERVICES"
}

await_ready() {
  local deadline=$(( $(date +%s) + READY_TIMEOUT_SECONDS )) line name module pending
  log "Warte, bis alle Dienste bereit sind ..."
  while true; do
    pending=""
    while IFS= read -r line; do
      name="$(field "$line" 1)"
      module="$(field "$line" 2)"
      if ! running_pid "$name" "$module" >/dev/null; then
        show_log_tail "$name"
        return_failure "$name wurde beendet, bevor er bereit war."
      fi
      is_ready "$(field "$line" 3)" "$(field "$line" 4)" || pending="$pending $name"
    done <<< "$SERVICES"
    [[ -z "$pending" ]] && return 0
    if (( $(date +%s) > deadline )); then
      for name in $pending; do show_log_tail "$name"; done
      return_failure "Nicht bereit nach ${READY_TIMEOUT_SECONDS} s:$pending"
    fi
    sleep 2
  done
}

# Beendet beim gescheiterten Start die schon gestarteten Dienste
return_failure() {
  printf '[demo] FEHLER: %s\n' "$1" >&2
  log "Beende die schon gestarteten Dienste ..."
  stop_services
  exit 1
}

stop_pid() {
  local pid="$1"
  kill "$pid" 2>/dev/null || return 0
  for _ in $(seq 1 "$STOP_TIMEOUT_SECONDS"); do
    kill -0 "$pid" 2>/dev/null || return 0
    sleep 1
  done
  kill -9 "$pid" 2>/dev/null || true
}

stop_services() {
  local line name module pid stopped=0
  while IFS= read -r line; do
    name="$(field "$line" 1)"
    module="$(field "$line" 2)"
    if pid="$(running_pid "$name" "$module")"; then
      stop_pid "$pid"
      log "$name gestoppt."
      stopped=$((stopped + 1))
    fi
    rm -f "$(pid_file "$name")"
  done <<< "$SERVICES"
  if [[ -f "$POSTGRES_MARKER" ]]; then
    (cd "$ROOT_DIR" && docker compose stop postgres >/dev/null 2>&1) || true
    rm -f "$POSTGRES_MARKER"
    log "Postgres gestoppt, die Daten bleiben erhalten."
    stopped=$((stopped + 1))
  fi
  (( stopped > 0 )) || log "Der Stack läuft nicht, nichts zu stoppen."
}

cmd_start() {
  local skip_build=false
  case "${1:-}" in
    "") ;;
    --skip-build) skip_build=true ;;
    *) fail "Unbekannte Option: $1" ;;
  esac
  check_preconditions
  log "Sprachmodell: $LLM_NAME (MEDICAL_LLM=$MEDICAL_LLM)"
  mkdir -p "$STATE_DIR"
  rm -f "$STATE_DIR"/*.pid
  [[ "$skip_build" == "true" ]] || build
  trap 'return_failure "Start abgebrochen."' INT TERM
  start_postgres
  start_services
  await_ready
  trap - INT TERM
  log "Der Stack ist bereit."
  log "MCP:  http://localhost:9080/mcp (zum Beispiel in Claude Desktop oder MCPJam)"
  log "REST: http://localhost:9080/api/conversations"
  log "Logs: $STATE_DIR"
  log "Stoppen: bash scripts/demo-stack.sh stop"
}

cmd_status() {
  local line name module state postgres
  postgres="$(docker inspect -f '{{if .State.Running}}{{.State.Health.Status}}{{end}}' multiagent-postgres 2>/dev/null || true)"
  printf '%-28s %-12s %s\n' "postgres" "${postgres:-gestoppt}" ""
  while IFS= read -r line; do
    name="$(field "$line" 1)"
    module="$(field "$line" 2)"
    if ! running_pid "$name" "$module" >/dev/null; then
      state="gestoppt"
    elif is_ready "$(field "$line" 3)" "$(field "$line" 4)"; then
      state="bereit"
    else
      state="startet"
    fi
    printf '%-28s %-12s %s\n' "$name" "$state" "$(log_file "$name")"
  done <<< "$SERVICES"
}

case "${1:-}" in
  start) shift; cmd_start "$@" ;;
  stop) stop_services ;;
  status) cmd_status ;;
  *) printf 'Aufruf: bash scripts/demo-stack.sh start [--skip-build] | status | stop\n' >&2; exit 2 ;;
esac
