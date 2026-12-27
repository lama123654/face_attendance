-- update_overtime_setting.sql
-- Adds the minimum overtime setting. Run ONCE, as root, on port 3308.
-- Extra time shorter than this after closing is not counted as overtime.

USE attendance_db;

ALTER TABLE office_settings
  ADD COLUMN min_overtime_minutes SMALLINT UNSIGNED NOT NULL DEFAULT 30
  AFTER late_grace_minutes;

SELECT * FROM office_settings;
