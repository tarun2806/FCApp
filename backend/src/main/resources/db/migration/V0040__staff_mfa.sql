ALTER TABLE users
    ADD COLUMN mfa_enabled BOOLEAN NOT NULL DEFAULT FALSE AFTER password_hash,
    ADD COLUMN mfa_secret_enc VARCHAR(512) NULL AFTER mfa_enabled,
    ADD COLUMN mfa_pending_secret_enc VARCHAR(512) NULL AFTER mfa_secret_enc,
    ADD COLUMN mfa_last_used_step BIGINT NULL AFTER mfa_pending_secret_enc,
    ADD COLUMN mfa_enrolled_at TIMESTAMP NULL AFTER mfa_last_used_step;

CREATE TABLE user_mfa_recovery_codes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    used_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mfa_recovery_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_mfa_recovery_user_used (user_id, used_at)
);

CREATE TABLE staff_mfa_challenges (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    consumed_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mfa_challenge_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    UNIQUE KEY uk_mfa_challenge_token (token_hash),
    INDEX idx_mfa_challenge_expires (expires_at)
);
