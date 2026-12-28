--liquibase formatted sql

--changeset pm:023-chat-mentions
ALTER TABLE chat_messages ADD COLUMN mention_all BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE chat_mentions (
    message_id BIGINT NOT NULL REFERENCES chat_messages (id) ON DELETE CASCADE,
    user_id    BIGINT NOT NULL REFERENCES users (id),
    PRIMARY KEY (message_id, user_id)
);
--rollback DROP TABLE chat_mentions;
--rollback ALTER TABLE chat_messages DROP COLUMN mention_all;

--changeset pm:023-chat-notifications
ALTER TABLE notifications ADD COLUMN chat_room_id BIGINT REFERENCES chat_rooms (id) ON DELETE CASCADE;
ALTER TABLE notifications ADD COLUMN chat_message_id BIGINT REFERENCES chat_messages (id) ON DELETE CASCADE;
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_subject;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_subject CHECK (num_nonnulls(task_id, leave_request_id, attendance_correction_id, chat_message_id) = 1 AND (chat_room_id IS NULL) = (chat_message_id IS NULL));
CREATE INDEX idx_notifications_chat ON notifications (chat_room_id, user_id) WHERE chat_room_id IS NOT NULL;
CREATE INDEX idx_notifications_chat_message ON notifications (chat_message_id) WHERE chat_message_id IS NOT NULL;
--rollback DELETE FROM notifications WHERE chat_message_id IS NOT NULL;
--rollback DELETE FROM notification_preferences WHERE type = 'CHAT_MENTION';
--rollback ALTER TABLE notifications DROP CONSTRAINT ck_notifications_subject, DROP COLUMN chat_message_id, DROP COLUMN chat_room_id;
--rollback ALTER TABLE notifications ADD CONSTRAINT ck_notifications_subject CHECK (num_nonnulls(task_id, leave_request_id, attendance_correction_id) = 1);
