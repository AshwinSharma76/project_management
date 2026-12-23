--liquibase formatted sql

--changeset pm:016-create-attendance-breaks
-- From a check-out to the next check-in of the same day. Days recorded before have none.
CREATE TABLE attendance_breaks (
    attendance_id BIGINT      NOT NULL REFERENCES attendance (id),
    start_at      TIMESTAMPTZ NOT NULL,
    end_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_attendance_breaks UNIQUE (attendance_id, start_at),
    CONSTRAINT ck_attendance_breaks_times CHECK (end_at > start_at)
);
--rollback DROP TABLE attendance_breaks;

--changeset pm:016-planned-breaks
ALTER TABLE shifts ADD COLUMN break_minutes INT NOT NULL DEFAULT 0;
ALTER TABLE attendance ADD COLUMN planned_break_minutes INT NOT NULL DEFAULT 0;
--rollback ALTER TABLE attendance DROP COLUMN planned_break_minutes;
--rollback ALTER TABLE shifts DROP COLUMN break_minutes;

--changeset pm:016-correction-breaks
CREATE TABLE attendance_correction_breaks (
    correction_id BIGINT      NOT NULL REFERENCES attendance_corrections (id),
    start_at      TIMESTAMPTZ NOT NULL,
    end_at        TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_attendance_correction_breaks UNIQUE (correction_id, start_at),
    CONSTRAINT ck_attendance_correction_breaks_times CHECK (end_at > start_at)
);
ALTER TABLE attendance_corrections ADD COLUMN old_break_minutes INT NOT NULL DEFAULT 0;
--rollback ALTER TABLE attendance_corrections DROP COLUMN old_break_minutes;
--rollback DROP TABLE attendance_correction_breaks;
