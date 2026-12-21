CREATE TABLE IF NOT EXISTS ophthalmologist.a2a_tasks (
    task_id VARCHAR(64) PRIMARY KEY,
    context_id VARCHAR(64) NOT NULL,
    state VARCHAR(32) NOT NULL,
    task TEXT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS a2a_tasks_context_id ON ophthalmologist.a2a_tasks (context_id);
