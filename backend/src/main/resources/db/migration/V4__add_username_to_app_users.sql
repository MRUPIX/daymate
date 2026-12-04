-- Existing accounts keep their display names and can still sign in with email.
ALTER TABLE app_users ADD COLUMN username VARCHAR(100);
ALTER TABLE app_users ADD CONSTRAINT uk_app_users_username UNIQUE (username);
