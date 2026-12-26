ALTER TABLE queue
    ADD COLUMN default_wait_minutes INT,
    ADD COLUMN wait_published_at TIMESTAMPTZ;