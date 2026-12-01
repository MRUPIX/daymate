ALTER TABLE app_users ADD COLUMN email_verified_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE app_users ADD COLUMN password_changed_at TIMESTAMP WITH TIME ZONE;

-- Preserve access for accounts that existed before email verification was introduced.
UPDATE app_users
SET email_verified_at = created_at,
    password_changed_at = created_at;

ALTER TABLE app_users ALTER COLUMN password_changed_at SET NOT NULL;

CREATE TABLE auth_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    refresh_token_hash VARCHAR(64) NOT NULL UNIQUE,
    remember_me BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_used_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_auth_sessions_user_id ON auth_sessions(user_id);
CREATE INDEX idx_auth_sessions_expires_at ON auth_sessions(expires_at);

CREATE TABLE auth_action_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    purpose VARCHAR(32) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_auth_action_tokens_user_purpose
    ON auth_action_tokens(user_id, purpose);
CREATE INDEX idx_auth_action_tokens_expires_at ON auth_action_tokens(expires_at);

CREATE TABLE auth_rate_limit_events (
    id UUID PRIMARY KEY,
    scope_hash VARCHAR(64) NOT NULL,
    attempted_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_auth_rate_limit_scope_time
    ON auth_rate_limit_events(scope_hash, attempted_at);
CREATE INDEX idx_auth_rate_limit_attempted_at
    ON auth_rate_limit_events(attempted_at);
