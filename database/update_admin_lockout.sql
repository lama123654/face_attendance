-- database/update_admin_lockout.sql
-- Admin login lockout: after 5 wrong passwords an admin account is locked
-- for 15 minutes (like the kiosk PIN). Run ONCE as root.

USE attendance_db;

ALTER TABLE admins
  ADD COLUMN failed_login_attempts INT UNSIGNED NOT NULL DEFAULT 0 AFTER account_status,
  ADD COLUMN login_locked_until    DATETIME NULL AFTER failed_login_attempts;

-- Check: both new columns are listed
SHOW COLUMNS FROM admins LIKE '%login%';
