CREATE TABLE IF NOT EXISTS dentist.agent_checkpoints (
    run_id VARCHAR(64) PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL,
    snapshot TEXT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
