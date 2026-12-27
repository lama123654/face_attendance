-- database/update_missing_checkin.sql
-- Adds the "Missing check-in" status: an employee who forgot to check in
-- can still check out, and an admin later enters the check-in time.
-- Run ONCE as root, like update_overtime_setting.sql.

USE attendance_db;

-- 1. The new status value
ALTER TABLE attendance
  MODIFY attendance_status
    ENUM('PRESENT','ABSENT','MISSING_CHECKOUT','MISSING_CHECKIN') NOT NULL;

-- 2. A check-out may now exist without a check-in.
--    When both exist, check-out must still be after check-in.
ALTER TABLE attendance DROP CHECK chk_attendance_times;
ALTER TABLE attendance ADD CONSTRAINT chk_attendance_times
  CHECK (check_out_time IS NULL OR check_in_time IS NULL OR check_out_time > check_in_time);

-- 3. Who corrected a missing check-in, and why (like the check-out correction)
ALTER TABLE attendance
  ADD COLUMN checkin_corrected_by INT UNSIGNED NULL AFTER checkout_correction_reason,
  ADD COLUMN checkin_correction_reason VARCHAR(255) NULL AFTER checkin_corrected_by,
  ADD CONSTRAINT fk_attendance_checkin_corrected_by
    FOREIGN KEY (checkin_corrected_by) REFERENCES admins (admin_id);

-- Check: the status list now ends with MISSING_CHECKIN
SHOW COLUMNS FROM attendance LIKE 'attendance_status';
