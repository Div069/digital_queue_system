-- Single demo business + queue (stable IDs for local testing / Milestone 2 APIs)

INSERT INTO business (id, name, settings)
VALUES ('11111111-1111-4111-8111-111111111111', 'Demo Salon', '{}'::jsonb);

INSERT INTO queue (id, business_id, prefix, status, tv_display_key_hash)
VALUES (
    '22222222-2222-4222-8222-222222222222',
    '11111111-1111-4111-8111-111111111111',
    'A',
    'OPEN',
    NULL
);