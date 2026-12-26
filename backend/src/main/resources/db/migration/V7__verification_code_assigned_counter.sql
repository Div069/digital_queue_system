ALTER TABLE claim
    ADD COLUMN verification_code_hash VARCHAR(64);

CREATE UNIQUE INDEX uq_claim_verification_code_active
    ON claim (verification_code_hash)
    WHERE active = true AND verification_code_hash IS NOT NULL;

ALTER TABLE token
    ADD COLUMN assigned_counter_id UUID;