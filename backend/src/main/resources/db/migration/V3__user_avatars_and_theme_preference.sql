-- =============================================================================
-- WorkSphere PostgreSQL Schema — V3 User Avatars & Theme Preference
-- Adds lightweight avatar lookup metadata and theme preference to users,
-- and stores bounded, re-encoded avatar bytes in a separate user_avatars table
-- so ordinary user queries never load binary image blobs.
-- =============================================================================

ALTER TABLE users
    ADD COLUMN avatar_key UUID,
    ADD COLUMN theme_preference VARCHAR(10) NOT NULL DEFAULT 'LIGHT';

ALTER TABLE users
    ADD CONSTRAINT uq_users_avatar_key UNIQUE (avatar_key),
    ADD CONSTRAINT chk_users_theme_preference
        CHECK (theme_preference IN ('LIGHT', 'DARK', 'SYSTEM'));

CREATE TABLE user_avatars (
    user_id      BIGINT      PRIMARY KEY,
    content_type VARCHAR(30) NOT NULL,
    byte_size    INTEGER     NOT NULL,
    data         BYTEA       NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_user_avatars_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_user_avatars_content_type
        CHECK (content_type IN ('image/jpeg', 'image/png')),
    CONSTRAINT chk_user_avatars_byte_size
        CHECK (byte_size > 0 AND byte_size <= 524288 AND octet_length(data) = byte_size)
);
