--liquibase formatted sql

--changeset pm:021-notification-settings
-- Without a row the usual settings apply.
CREATE TABLE notification_settings (
    user_id            BIGINT PRIMARY KEY REFERENCES users (id),
    task_reminder_days INT NOT NULL,
    CONSTRAINT ck_notification_settings_days CHECK (task_reminder_days BETWEEN 0 AND 30)
);
--rollback DROP TABLE notification_settings;

--changeset pm:021-overdue-alerts
-- The due date for which somebody was already told that the task is late. Tasks that are late today stay quiet.
ALTER TABLE tasks ADD COLUMN overdue_told_for DATE;
UPDATE tasks SET overdue_told_for = due_date WHERE status <> 'DONE' AND due_date < CURRENT_DATE;
--rollback DELETE FROM notifications WHERE type IN ('TASK_OVERDUE', 'TEAM_TASK_OVERDUE');
--rollback DELETE FROM notification_preferences WHERE type IN ('TASK_OVERDUE', 'TEAM_TASK_OVERDUE');
--rollback ALTER TABLE tasks DROP COLUMN overdue_told_for;
