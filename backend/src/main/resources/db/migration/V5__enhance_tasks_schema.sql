ALTER TABLE tasks ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE;

UPDATE tasks
SET updated_at = created_at
WHERE updated_at IS NULL;

ALTER TABLE tasks ALTER COLUMN updated_at SET NOT NULL;
ALTER TABLE tasks ALTER COLUMN updated_at SET DEFAULT now();

CREATE INDEX idx_tasks_user_due_completed ON tasks (user_id, due_date, completed);
CREATE INDEX idx_tasks_user_category ON tasks (user_id, category);
