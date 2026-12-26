--liquibase formatted sql

--changeset pm:019-create-rate-limits
-- Requests per minute to the login and OTP endpoints, shared by all instances. The key contains a hash of the address.
CREATE TABLE rate_limits (
    limit_key    VARCHAR(80) PRIMARY KEY,
    window_start TIMESTAMPTZ NOT NULL,
    hits         INT         NOT NULL
);
CREATE INDEX idx_rate_limits_window ON rate_limits (window_start);
--rollback DROP TABLE rate_limits;
