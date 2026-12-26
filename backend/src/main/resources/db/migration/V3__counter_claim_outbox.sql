CREATE TABLE counter (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    queue_id   UUID        NOT NULL REFERENCES queue (id),
    label      VARCHAR(64) NOT NULL,
    active     BOOLEAN     NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_counter_queue ON counter (queue_id);

CREATE TABLE claim (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    token_id    UUID        NOT NULL REFERENCES token (id),
    counter_id  UUID        NOT NULL REFERENCES counter (id),
    active      BOOLEAN     NOT NULL DEFAULT true,
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    hmac_tag    VARCHAR(128) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_claim_token_active ON claim (token_id) WHERE active = true;

CREATE TABLE outbox (
    id              BIGSERIAL PRIMARY KEY,
    aggregate_type  VARCHAR(64)  NOT NULL,
    aggregate_id    UUID         NOT NULL,
    event_type      VARCHAR(64)  NOT NULL,
    payload         JSONB        NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at    TIMESTAMPTZ
);

CREATE INDEX ix_outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;