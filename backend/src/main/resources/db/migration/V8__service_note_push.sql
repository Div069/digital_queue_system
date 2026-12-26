ALTER TABLE token ADD COLUMN service_note VARCHAR(512);

CREATE TABLE push_subscription (
    id UUID PRIMARY KEY,
    token_id UUID NOT NULL REFERENCES token(id) ON DELETE CASCADE,
    endpoint TEXT NOT NULL,
    p256dh_key TEXT NOT NULL,
    auth_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_push_subscription_token_endpoint UNIQUE (token_id, endpoint)
);

CREATE INDEX idx_push_subscription_token ON push_subscription(token_id);