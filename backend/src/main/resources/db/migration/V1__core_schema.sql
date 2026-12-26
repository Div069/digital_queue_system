-- MVP core tables (DOCUMENTATION §8.1) — business, queue, token

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE business (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name       TEXT        NOT NULL,
    settings   JSONB       NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE queue (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id          UUID        NOT NULL REFERENCES business (id),
    prefix               VARCHAR(16) NOT NULL DEFAULT 'A',
    status               VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    tv_display_key_hash  TEXT,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT queue_status_check CHECK (status IN ('OPEN', 'PAUSED', 'CLOSED'))
);

CREATE INDEX ix_queue_business ON queue (business_id);

CREATE TABLE token (
    id                            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    queue_id                      UUID         NOT NULL REFERENCES queue (id),
    service_date                  DATE         NOT NULL,
    daily_seq                     INT          NOT NULL,
    display_number                VARCHAR(32)  NOT NULL,
    phone_hash                    VARCHAR(128) NOT NULL,
    phone_encrypted               BYTEA,
    display_name                  VARCHAR(256),
    status                        VARCHAR(32)  NOT NULL,
    sort_score                    BIGINT       NOT NULL,
    counter_id                    UUID,
    customer_access_secret_hash   VARCHAR(128) NOT NULL,
    joined_at                     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    called_at                     TIMESTAMPTZ,
    verified_at                   TIMESTAMPTZ,
    served_at                     TIMESTAMPTZ,
    no_show_count                 INT          NOT NULL DEFAULT 0,
    CONSTRAINT token_status_check CHECK (status IN ('WAITING', 'CALLED', 'SERVED', 'CANCELLED', 'NO_SHOW'))
);

-- One active token per phone per queue (race-safe enroll)
CREATE UNIQUE INDEX uq_token_active_phone_per_queue
    ON token (queue_id, phone_hash)
    WHERE status IN ('WAITING', 'CALLED');

-- Daily numbering
CREATE UNIQUE INDEX uq_token_daily_seq
    ON token (queue_id, service_date, daily_seq);

-- Fast "who is next" (FIFO via sort_score)
CREATE INDEX ix_token_waiting_order
    ON token (queue_id, sort_score)
    WHERE status = 'WAITING';

CREATE INDEX ix_token_queue_status ON token (queue_id, status);