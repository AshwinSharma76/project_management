--liquibase formatted sql

--changeset pm:020-attendance-status
-- The mark is what somebody wrote by hand or in the sheet; the status also follows from the times and approved leave.
ALTER TABLE attendance ALTER COLUMN check_in_at DROP NOT NULL;
ALTER TABLE attendance ADD COLUMN mark VARCHAR(20);
ALTER TABLE attendance ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PRESENT';
ALTER TABLE attendance ADD COLUMN half_day_before_at TIMESTAMPTZ;
ALTER TABLE attendance ADD CONSTRAINT ck_attendance_check_out CHECK (check_out_at IS NULL OR check_in_at IS NOT NULL);
UPDATE attendance a SET status = 'HALF_DAY'
WHERE (SELECT count(*) FROM leave_slots s JOIN leave_requests r ON r.id = s.request_id
       WHERE s.user_id = a.user_id AND s.leave_date = a.work_date AND r.status = 'APPROVED') = 1;
--rollback DELETE FROM attendance_breaks WHERE attendance_id IN (SELECT id FROM attendance WHERE check_in_at IS NULL);
--rollback DELETE FROM attendance WHERE check_in_at IS NULL;
--rollback ALTER TABLE attendance DROP CONSTRAINT ck_attendance_check_out, DROP COLUMN half_day_before_at, DROP COLUMN status, DROP COLUMN mark;
--rollback ALTER TABLE attendance ALTER COLUMN check_in_at SET NOT NULL;

--changeset pm:020-shift-half-day
-- Null: two hours before the end of the shift.
ALTER TABLE shifts ADD COLUMN half_day_before TIME;
--rollback ALTER TABLE shifts DROP COLUMN half_day_before;

--changeset pm:020-attendance-permission-description
UPDATE permissions
SET description = 'Can upload the monthly attendance sheet, correct the attendance of users below their own level and set up shifts. Together with attendance approval, can decide on the corrections of all of them.'
WHERE code = 'ATTENDANCE_MANAGE';
--rollback SELECT 1;
