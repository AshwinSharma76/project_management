--liquibase formatted sql

--changeset pm:010-create-login-failures
CREATE TABLE login_failures (
    login_key       VARCHAR(80) PRIMARY KEY,
    failures        INT         NOT NULL,
    last_failure_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_login_failures_time ON login_failures (last_failure_at);
--rollback DROP TABLE login_failures;
