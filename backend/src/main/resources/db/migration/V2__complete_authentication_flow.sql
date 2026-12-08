ALTER TABLE app_users ADD COLUMN email_verified_at DATETIME(6);
ALTER TABLE app_users ADD COLUMN password_changed_at DATETIME(6);

-- Preserve access for accounts that existed before email verification was introduced.
UPDATE app_users
SET email_verified_at = created_at,
    password_changed_at = created_at
WHERE password_changed_at IS NULL;

ALTER TABLE app_users MODIFY COLUMN password_changed_at DATETIME(6) NOT NULL;

CREATE TABLE auth_sessions (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    refresh_token_hash VARCHAR(64) NOT NULL UNIQUE,
    remember_me BOOLEAN NOT NULL,
    created_at DATETIME(6) NOT NULL,
    last_used_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6),
    CONSTRAINT fk_auth_sessions_user FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_auth_sessions_user_id ON auth_sessions(user_id);
CREATE INDEX idx_auth_sessions_expires_at ON auth_sessions(expires_at);

CREATE TABLE auth_action_tokens (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    purpose VARCHAR(32) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6),
    CONSTRAINT fk_auth_action_tokens_user FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_auth_action_tokens_user_purpose
    ON auth_action_tokens(user_id, purpose);
CREATE INDEX idx_auth_action_tokens_expires_at ON auth_action_tokens(expires_at);

CREATE TABLE auth_rate_limit_events (
    id VARCHAR(36) PRIMARY KEY,
    scope_hash VARCHAR(64) NOT NULL,
    attempted_at DATETIME(6) NOT NULL
) ENGINE=InnoDB;

CREATE INDEX idx_auth_rate_limit_scope_time
    ON auth_rate_limit_events(scope_hash, attempted_at);
CREATE INDEX idx_auth_rate_limit_attempted_at
    ON auth_rate_limit_events(attempted_at);
