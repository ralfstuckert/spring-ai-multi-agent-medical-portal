-- Counts the changes of a conversation, so that a request cannot overwrite a newer state
ALTER TABLE orchestrator.conversations
    ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;
