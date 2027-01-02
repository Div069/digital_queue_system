-- Every queue belongs to a business that owners set up themselves.

ALTER TABLE business
    ADD COLUMN slug     VARCHAR(60),
    ADD COLUMN type     VARCHAR(16) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN timing   VARCHAR(16) NOT NULL DEFAULT 'PREPARE_FIRST',
    ADD COLUMN timezone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    ADD COLUMN status   VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    ADD CONSTRAINT business_type_check CHECK (type IN ('CAFE', 'SALON', 'MART', 'OTHER')),
    ADD CONSTRAINT business_timing_check CHECK (timing IN ('PREPARE_FIRST', 'TIMED_SERVICE', 'CALL_ONLY')),
    ADD CONSTRAINT business_status_check CHECK (status IN ('DRAFT', 'LIVE'));

-- Businesses from before this migration are already in use, so they stay live.
UPDATE business SET status = 'LIVE', slug = 'b-' || id::text;
UPDATE business SET slug = 'demo', type = 'SALON' WHERE id = '11111111-1111-4111-8111-111111111111';

ALTER TABLE business ALTER COLUMN slug SET NOT NULL;
CREATE UNIQUE INDEX uq_business_slug ON business (slug);

CREATE TABLE staff_user (
    id            UUID PRIMARY KEY,
    business_id   UUID         NOT NULL REFERENCES business (id),
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT staff_user_role_check CHECK (role IN ('OWNER', 'STAFF'))
);
CREATE UNIQUE INDEX uq_staff_user_username ON staff_user (username);
CREATE INDEX ix_staff_user_business ON staff_user (business_id);

-- What customers are asked when they join, and the answers they can pick.
-- Removed rows are archived because past tickets still point at them.
CREATE TABLE question (
    id          UUID PRIMARY KEY,
    business_id UUID         NOT NULL REFERENCES business (id),
    prompt      VARCHAR(120) NOT NULL,
    multiple    BOOLEAN      NOT NULL,
    quantities  BOOLEAN      NOT NULL,
    required    BOOLEAN      NOT NULL,
    position    INT          NOT NULL,
    archived    BOOLEAN      NOT NULL DEFAULT false
);
CREATE INDEX ix_question_business ON question (business_id) WHERE archived = false;

CREATE TABLE choice (
    id          UUID PRIMARY KEY,
    question_id UUID        NOT NULL REFERENCES question (id),
    name        VARCHAR(80) NOT NULL,
    price_minor INT CHECK (price_minor >= 0),
    minutes     INT CHECK (minutes > 0),
    available   BOOLEAN     NOT NULL DEFAULT true,
    position    INT         NOT NULL,
    archived    BOOLEAN     NOT NULL DEFAULT false
);
CREATE INDEX ix_choice_question ON choice (question_id) WHERE archived = false;

-- A counter with no rows for a question handles every answer to it.
CREATE TABLE counter_choice (
    counter_id UUID NOT NULL REFERENCES counter (id),
    choice_id  UUID NOT NULL REFERENCES choice (id),
    PRIMARY KEY (counter_id, choice_id)
);

-- Name and price are copied so later menu edits don't change existing tickets.
CREATE TABLE token_choice (
    id          UUID PRIMARY KEY,
    token_id    UUID        NOT NULL REFERENCES token (id) ON DELETE CASCADE,
    choice_id   UUID        NOT NULL REFERENCES choice (id),
    name        VARCHAR(80) NOT NULL,
    price_minor INT,
    quantity    INT         NOT NULL CHECK (quantity > 0),
    position    INT         NOT NULL
);
CREATE INDEX ix_token_choice_token ON token_choice (token_id);

ALTER TABLE counter ADD COLUMN position INT NOT NULL DEFAULT 0;
UPDATE counter c SET position = r.n
FROM (SELECT id, row_number() OVER (PARTITION BY queue_id ORDER BY id) AS n FROM counter) r
WHERE r.id = c.id;

-- A salon customer is in the chair after the code is checked; the counter isn't free yet.
ALTER TABLE token DROP CONSTRAINT token_status_check;
ALTER TABLE token ADD CONSTRAINT token_status_check
    CHECK (status IN ('WAITING', 'CALLED', 'IN_SERVICE', 'SERVED', 'CANCELLED', 'NO_SHOW'));
