-- test_database.sql
-- Checks the rules with temporary data, then undoes everything.
-- Four errors are EXPECTED: they prove the rules work.

USE attendance_db;
START TRANSACTION;

-- A: these should work
INSERT INTO employees (full_name, email, phone, designation, joining_date) VALUES ('Test Person', 'test@example.com', '9800000000', 'Tester', '2026-01-01');
SET @emp = LAST_INSERT_ID();
INSERT INTO attendance (employee_id, attendance_date, check_in_time, attendance_status) VALUES (@emp, '2026-12-20', '2026-12-20 09:00:00', 'PRESENT');

-- B: second record on the same date: should FAIL with error 1062
INSERT INTO attendance (employee_id, attendance_date, check_in_time, attendance_status) VALUES (@emp, '2026-12-20', '2026-12-20 09:05:00', 'PRESENT');

-- C: checkout before check-in: should FAIL with error 3819
UPDATE attendance SET check_out_time = '2026-12-20 08:00:00' WHERE employee_id = @emp;

-- D: sixth face sample: should FAIL with error 3819
INSERT INTO face_embeddings (employee_id, sample_number, embedding_data, model_version) VALUES (@emp, 6, 'x', 'test');

-- E: login for an employee who doesn't exist: should FAIL with error 1452
INSERT INTO employee_credentials (employee_id, password_hash) VALUES (999999, 'x');

-- Undo all test data
ROLLBACK;
SELECT COUNT(*) AS should_be_zero FROM employees;
