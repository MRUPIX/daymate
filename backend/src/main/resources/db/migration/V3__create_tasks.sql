CREATE TABLE tasks (
    id           BIGSERIAL PRIMARY KEY,
    user_id      UUID         NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    title        VARCHAR(200) NOT NULL,
    description  VARCHAR(1000),
    priority     VARCHAR(10)  NOT NULL CHECK (priority IN ('HIGH','MEDIUM','LOW')),
    category     VARCHAR(10)  NOT NULL CHECK (category IN ('WORK','PERSONAL','HEALTH')),
    due_date     DATE         NOT NULL,
    due_time     TIME,
    completed    BOOLEAN      NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_tasks_user_due  ON tasks (user_id, due_date);
CREATE INDEX idx_tasks_user_done ON tasks (user_id, completed_at);
