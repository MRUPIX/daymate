ALTER TABLE tasks ADD COLUMN updated_at DATETIME(6);

UPDATE tasks
SET updated_at = created_at
WHERE updated_at IS NULL;

ALTER TABLE tasks MODIFY COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

CREATE INDEX idx_tasks_user_due_completed ON tasks (user_id, due_date, completed);
CREATE INDEX idx_tasks_user_category ON tasks (user_id, category);
