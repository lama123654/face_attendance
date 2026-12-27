-- setup_database.sql
-- Creates the database, all six tables and the default office settings.
-- Run ONCE, as root, on port 3308.

CREATE DATABASE IF NOT EXISTS attendance_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE attendance_db;

-- 1. Employees: the central table
CREATE TABLE employees (
  employee_id        INT UNSIGNED NOT NULL AUTO_INCREMENT,
  full_name          VARCHAR(100) NOT NULL,
  email              VARCHAR(150) NOT NULL,
  phone              VARCHAR(20)  NOT NULL,
  designation        VARCHAR(100) NOT NULL,
  joining_date       DATE         NOT NULL,
  profile_photo      VARCHAR(255) NULL,            -- file path, not the image
  employment_status  ENUM('ACTIVE','INACTIVE') NOT NULL DEFAULT 'ACTIVE',
  created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (employee_id),
  UNIQUE KEY uq_employees_email (email),
  KEY idx_employees_name (full_name)
) ENGINE=InnoDB;

-- 2. Employee login and backup PIN: one row per employee
--    Passwords and PINs are stored as hashes, never as plain text
CREATE TABLE employee_credentials (
  credential_id         INT UNSIGNED NOT NULL AUTO_INCREMENT,
  employee_id           INT UNSIGNED NOT NULL,
  password_hash         VARCHAR(255) NOT NULL,
  must_change_password  BOOLEAN NOT NULL DEFAULT TRUE,
  pin_hash              VARCHAR(255) NULL,
  failed_pin_attempts   TINYINT UNSIGNED NOT NULL DEFAULT 0,
  pin_locked_until      DATETIME NULL,
  PRIMARY KEY (credential_id),
  UNIQUE KEY uq_credentials_employee (employee_id),
  CONSTRAINT fk_credentials_employee
    FOREIGN KEY (employee_id) REFERENCES employees (employee_id)
) ENGINE=InnoDB;

-- 3. Admin accounts
CREATE TABLE admins (
  admin_id        INT UNSIGNED NOT NULL AUTO_INCREMENT,
  full_name       VARCHAR(100) NOT NULL,
  username        VARCHAR(50)  NOT NULL,
  email           VARCHAR(150) NOT NULL,
  password_hash   VARCHAR(255) NOT NULL,
  account_status  ENUM('ACTIVE','INACTIVE') NOT NULL DEFAULT 'ACTIVE',
  failed_login_attempts INT UNSIGNED NOT NULL DEFAULT 0,  -- wrong passwords in a row
  login_locked_until    DATETIME NULL,                     -- locked until this time
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (admin_id),
  UNIQUE KEY uq_admins_username (username)
) ENGINE=InnoDB;

-- 4. Face embeddings: samples 1 to 5 per employee
CREATE TABLE face_embeddings (
  embedding_id    INT UNSIGNED NOT NULL AUTO_INCREMENT,
  employee_id     INT UNSIGNED NOT NULL,
  sample_number   TINYINT UNSIGNED NOT NULL,
  embedding_data  BLOB NOT NULL,
  model_version   VARCHAR(50) NOT NULL,
  created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (embedding_id),
  UNIQUE KEY uq_embeddings_sample (employee_id, sample_number),
  CONSTRAINT fk_embeddings_employee
    FOREIGN KEY (employee_id) REFERENCES employees (employee_id),
  CONSTRAINT chk_embeddings_sample CHECK (sample_number BETWEEN 1 AND 5)
) ENGINE=InnoDB;

-- 5. Attendance: one row per employee per date
CREATE TABLE attendance (
  attendance_id               INT UNSIGNED NOT NULL AUTO_INCREMENT,
  employee_id                 INT UNSIGNED NOT NULL,
  attendance_date             DATE NOT NULL,
  check_in_time               DATETIME NULL,       -- empty when absent
  check_out_time              DATETIME NULL,
  attendance_status           ENUM('PRESENT','ABSENT','MISSING_CHECKOUT','MISSING_CHECKIN') NOT NULL,
  late_minutes                SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  early_departure_minutes     SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  working_hours               DECIMAL(5,2) NULL,   -- empty until checkout
  overtime_hours              DECIMAL(5,2) NULL,
  verification_method           ENUM('FACE','PIN','MANUAL') NULL,  -- check-in
  checkout_verification_method  ENUM('FACE','PIN','MANUAL') NULL,
  created_by_admin_id         INT UNSIGNED NULL,   -- only for manual entries
  manual_entry_reason         VARCHAR(255) NULL,
  checkout_corrected_by       INT UNSIGNED NULL,
  checkout_correction_reason  VARCHAR(255) NULL,
  checkin_corrected_by        INT UNSIGNED NULL,   -- forgot to check in, admin added it
  checkin_correction_reason   VARCHAR(255) NULL,
  updated_at                  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (attendance_id),
  UNIQUE KEY uq_attendance_employee_date (employee_id, attendance_date),
  KEY idx_attendance_date_status (attendance_date, attendance_status),
  CONSTRAINT fk_attendance_employee
    FOREIGN KEY (employee_id) REFERENCES employees (employee_id),
  CONSTRAINT fk_attendance_created_by
    FOREIGN KEY (created_by_admin_id) REFERENCES admins (admin_id),
  CONSTRAINT fk_attendance_corrected_by
    FOREIGN KEY (checkout_corrected_by) REFERENCES admins (admin_id),
  CONSTRAINT fk_attendance_checkin_corrected_by
    FOREIGN KEY (checkin_corrected_by) REFERENCES admins (admin_id),
  CONSTRAINT chk_attendance_times
    CHECK (check_out_time IS NULL OR check_in_time IS NULL
           OR check_out_time > check_in_time)
) ENGINE=InnoDB;

-- 6. Office settings: only one row (setting_id = 1) is possible
CREATE TABLE office_settings (
  setting_id            TINYINT UNSIGNED NOT NULL DEFAULT 1,
  office_start_time     TIME NOT NULL,
  office_end_time       TIME NOT NULL,
  late_grace_minutes    SMALLINT UNSIGNED NOT NULL DEFAULT 10,
  working_days          SET('SUN','MON','TUE','WED','THU','FRI','SAT') NOT NULL,
  absence_marking_time  TIME NOT NULL,
  PRIMARY KEY (setting_id),
  CONSTRAINT chk_settings_single_row CHECK (setting_id = 1),
  CONSTRAINT chk_settings_times CHECK (office_end_time > office_start_time)
) ENGINE=InnoDB;

-- Default office settings (can be changed later in the app)
INSERT INTO office_settings
  (setting_id, office_start_time, office_end_time, late_grace_minutes, working_days, absence_marking_time)
VALUES
  (1, '09:00:00', '17:00:00', 10, 'SUN,MON,TUE,WED,THU,FRI', '12:00:00');
