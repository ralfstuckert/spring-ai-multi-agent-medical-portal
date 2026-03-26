CREATE SCHEMA IF NOT EXISTS orchestrator;

CREATE TABLE IF NOT EXISTS orchestrator.conversations (
    conversation_id VARCHAR(64) PRIMARY KEY,
    status VARCHAR(32) NOT NULL,
    route VARCHAR(32),
    workflow_phase VARCHAR(32) NOT NULL,
    workflow_context TEXT NOT NULL,
    known_facts TEXT NOT NULL,
    messages TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
