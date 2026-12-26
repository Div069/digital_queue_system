ALTER TABLE token
    ADD COLUMN wait_estimate_seconds INT,
    ADD COLUMN wait_finalized_at TIMESTAMPTZ,
    ADD COLUMN prep_estimate_seconds INT,
    ADD COLUMN prep_started_at TIMESTAMPTZ;