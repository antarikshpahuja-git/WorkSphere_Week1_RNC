-- =============================================================================
-- WorkSphere PostgreSQL Schema — V4 User Avatar Preset
-- Adds a controlled, backend-persisted built-in avatar preset to users.
-- Existing rows receive a stable, deterministic, gender-neutral initial preset
-- based strictly on (id % 6). Users can change their preset at any time.
-- =============================================================================

ALTER TABLE users
    ADD COLUMN avatar_preset VARCHAR(20);

UPDATE users
SET avatar_preset = CASE (id % 6)
    WHEN 0 THEN 'GIRL_1'
    WHEN 1 THEN 'GIRL_2'
    WHEN 2 THEN 'BOY_1'
    WHEN 3 THEN 'BOY_2'
    WHEN 4 THEN 'BOY_3'
    ELSE 'BOY_4'
END
WHERE avatar_preset IS NULL;

ALTER TABLE users
    ALTER COLUMN avatar_preset SET DEFAULT 'GIRL_1',
    ALTER COLUMN avatar_preset SET NOT NULL,
    ADD CONSTRAINT chk_users_avatar_preset
        CHECK (avatar_preset IN ('GIRL_1', 'GIRL_2', 'BOY_1', 'BOY_2', 'BOY_3', 'BOY_4'));
