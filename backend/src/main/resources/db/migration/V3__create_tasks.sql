CREATE TABLE tasks (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id      VARCHAR(36)  NOT NULL,
    title        VARCHAR(200) NOT NULL,
    description  VARCHAR(1000),
    priority     VARCHAR(10)  NOT NULL CHECK (priority IN ('HIGH','MEDIUM','LOW')),
    category     VARCHAR(10)  NOT NULL CHECK (category IN ('WORK','PERSONAL','HEALTH')),
    due_date     DATE         NOT NULL,
    due_time     TIME,
    completed    BOOLEAN      NOT NULL DEFAULT FALSE,
    completed_at DATETIME(6),
    created_at   DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_tasks_user FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_tasks_user_due  ON tasks (user_id, due_date);
CREATE INDEX idx_tasks_user_done ON tasks (user_id, completed_at);
