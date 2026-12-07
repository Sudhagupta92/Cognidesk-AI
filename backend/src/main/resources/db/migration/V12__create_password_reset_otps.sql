-- Single-use, 5-minute 6-digit password reset OTPs. Only the SHA-256 hex hash of each OTP
-- is stored, along with failed attempt tracking for brute-force protection.

CREATE TABLE password_reset_otps (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id         bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    otp_hash        varchar(64) NOT NULL,
    failed_attempts integer     NOT NULL DEFAULT 0,
    expires_at      timestamptz NOT NULL,
    used_at         timestamptz,
    created_at      timestamptz NOT NULL,

    CONSTRAINT password_reset_otps_hash_check CHECK (otp_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT password_reset_otps_attempts_check CHECK (failed_attempts >= 0),
    CONSTRAINT password_reset_otps_expiry_check CHECK (expires_at > created_at)
);

CREATE INDEX password_reset_otps_user_id_idx ON password_reset_otps (user_id);
CREATE INDEX password_reset_otps_expires_at_idx ON password_reset_otps (expires_at);
