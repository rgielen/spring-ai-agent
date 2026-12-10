CREATE TABLE IF NOT EXISTS AI_AGENT_CHECKPOINT (
    session_id VARCHAR(255) NOT NULL,
    run_id     VARCHAR(255) NOT NULL,
    snapshot   BLOB         NOT NULL,
    updated_at TIMESTAMP    NOT NULL,
    PRIMARY KEY (session_id, run_id)
);
