-- Demo queue: default to 3 active counters so new joins spread (admin can change count when pipeline empty).
INSERT INTO counter (id, queue_id, label, active)
VALUES (
    '33333333-3333-4333-8333-333333333334',
    '22222222-2222-4222-8222-222222222222',
    'Counter 2',
    true
)
ON CONFLICT (id) DO NOTHING;

INSERT INTO counter (id, queue_id, label, active)
VALUES (
    '33333333-3333-4333-8333-333333333335',
    '22222222-2222-4222-8222-222222222222',
    'Counter 3',
    true
)
ON CONFLICT (id) DO NOTHING;