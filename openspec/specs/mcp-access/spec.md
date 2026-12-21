# mcp-access Specification

## Purpose

MCP-Clients wie ChatGPT nutzen das Portal über den Endpunkt `/mcp` und führen dort dieselben Unterhaltungen wie über REST.

## Requirements

### Requirement: Portal-Tools anbieten
Das System SHALL über MCP die Tools `conversation_step`, `get_conversation_state` und `cancel_conversation` anbieten.

#### Scenario: Tools auflisten
- **WHEN** ein MCP-Client nach der Initialisierung `tools/list` aufruft
- **THEN** enthält die Antwort alle drei Tools

#### Scenario: Stand abfragen
- **WHEN** ein MCP-Client `get_conversation_state` mit einer bestehenden ID aufruft
- **THEN** enthält das strukturierte Ergebnis diese `conversationId`

### Requirement: Tool-Fehler verständlich melden
Das System SHALL einen fehlgeschlagenen Tool-Aufruf als MCP-Ergebnis mit gesetztem Fehlerkennzeichen und lesbarem Fehlertext beantworten.

#### Scenario: Unbekannte Unterhaltung
- **WHEN** ein MCP-Client `get_conversation_state` mit einer unbekannten ID aufruft
- **THEN** ist im Ergebnis `isError` gesetzt
- **AND** der Text nennt die unbekannte ID

### Requirement: Browser-Zugriff auf erlaubte Herkunft beschränken
Das System SHALL MCP-Preflight-Anfragen nur von konfigurierten Origins erlauben.

#### Scenario: ChatGPT fragt an
- **WHEN** eine Preflight-Anfrage von `https://chatgpt.com` eintrifft
- **THEN** erlaubt das System diesen Origin

#### Scenario: Fremde Herkunft
- **WHEN** eine Preflight-Anfrage von einem nicht konfigurierten Origin eintrifft
- **THEN** antwortet das System mit HTTP 403
