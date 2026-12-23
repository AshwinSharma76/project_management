--liquibase formatted sql

--changeset pm:013-comment-threads
ALTER TABLE task_comments ADD COLUMN parent_id BIGINT REFERENCES task_comments (id);
ALTER TABLE task_comments ADD COLUMN edited_at TIMESTAMPTZ;
ALTER TABLE task_comments ADD COLUMN deleted_at TIMESTAMPTZ;
CREATE INDEX idx_task_comments_parent ON task_comments (parent_id);
CREATE TABLE comment_mentions (
    comment_id BIGINT NOT NULL REFERENCES task_comments (id),
    user_id    BIGINT NOT NULL REFERENCES users (id),
    PRIMARY KEY (comment_id, user_id)
);
--rollback DROP TABLE comment_mentions;
--rollback ALTER TABLE task_comments DROP COLUMN deleted_at, DROP COLUMN edited_at, DROP COLUMN parent_id;

--changeset pm:013-comment-told
-- Who was already told about a mention, so that taking it out and putting it back tells nobody again.
CREATE TABLE comment_told (
    comment_id BIGINT NOT NULL REFERENCES task_comments (id),
    user_id    BIGINT NOT NULL REFERENCES users (id),
    PRIMARY KEY (comment_id, user_id)
);
--rollback DROP TABLE comment_told;
