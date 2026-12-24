# Wird von demo-stack.sh und smoke-test.sh eingebunden und braucht deren Funktion fail.

# Prüft die Wahl des Anbieters in MEDICAL_LLM und dessen Key und gibt die Wahl an die Dienste weiter.
# Setzt LLM_NAME auf den Namen des Anbieters.
check_language_model() {
  local key
  export MEDICAL_LLM="${MEDICAL_LLM:-openai}"
  case "$MEDICAL_LLM" in
    openai) key=OPENAI_API_KEY; LLM_NAME="OpenAI" ;;
    anthropic) key=ANTHROPIC_API_KEY; LLM_NAME="Claude" ;;
    *) fail "Unbekannter Anbieter in MEDICAL_LLM: $MEDICAL_LLM. Erlaubt sind openai und anthropic." ;;
  esac
  # "disabled" ist der Platzhalter der Dienste für einen fehlenden Key
  [[ -n "${!key:-}" && "${!key}" != "disabled" ]] \
    || fail "Umgebungsvariable $key fehlt; Orchestrator und Fachagenten brauchen sie für das Sprachmodell von $LLM_NAME."
}
