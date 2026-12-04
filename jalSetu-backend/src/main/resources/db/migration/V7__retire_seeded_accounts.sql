-- Preserve foreign-keyed workflow history while removing seeded identities and login access.
-- This applies only to accounts created by the old V2 seed.
UPDATE users
SET full_name = 'Deactivated account ' || id,
    email = 'deactivated-seed-' || id || '@invalid.local',
    phone = NULL,
    password_hash = '!DISABLED_SEEDED_ACCOUNT!',
    active = FALSE
WHERE LOWER(email) IN (
    'aarav.mehta@jalsetu.in',
    'priya.sharma@jalsetu.in',
    'rohan.patel@jalsetu.in'
);
