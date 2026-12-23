-- The last A2UI surface of the assigned agent as JSON, for a view that is loaded again
ALTER TABLE orchestrator.conversations
    ADD COLUMN surface TEXT;
