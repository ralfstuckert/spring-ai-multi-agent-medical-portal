CREATE SCHEMA IF NOT EXISTS ophthalmologist;

CREATE TABLE IF NOT EXISTS ophthalmologist.sessions (
    conversation_id VARCHAR(64) PRIMARY KEY,
    city VARCHAR(255),
    appointment_date VARCHAR(32),
    last_results TEXT NOT NULL,
    selected_option TEXT,
    phase VARCHAR(32) NOT NULL,
    booking TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
