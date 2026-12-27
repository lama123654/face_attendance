# backend/app/services/processing.py
# Marks missing checkouts and absences. Runs automatically whenever the
# dashboard or attendance records are opened, so no scheduler is needed.
# Running it many times is safe: it never creates duplicates.
#
# Rules
# - Missing checkout: checked in, not out, and the office end time has passed
#   (or the day is over). A later same-day checkout still clears it.
# - Absent: an ACTIVE employee with no record on a working day, after the
#   absence marking time, from their joining date onwards.
# - Missing check-in: a check-out with no check-in is saved as MISSING_CHECKIN
#   by the check-out API; it counts as "came" for the holiday rule below.
# - Holiday rule: if NOBODY checked in (or out) that day, the office is treated as
#   closed (e.g. a public holiday) and nobody is marked absent.

from datetime import datetime, timedelta

from sqlalchemy import text

from app.services.attendance_rules import is_working_day
from app.utils.clock import now

DAYS_TO_CHECK = 31


def _mark_missing_checkouts(db, settings, current):
    office_end_today = datetime.combine(current.date(), settings.office_end_time)
    db.execute(text("""
        UPDATE attendance
        SET attendance_status = 'MISSING_CHECKOUT'
        WHERE check_in_time IS NOT NULL
          AND check_out_time IS NULL
          AND attendance_status = 'PRESENT'
          AND (attendance_date < :today OR (attendance_date = :today AND :now >= :office_end))
    """), {"today": current.date(), "now": current, "office_end": office_end_today})


def _mark_absences(db, settings, current):
    # Never go back before the system's first real check-in
    first_day = db.execute(text(
        "SELECT MIN(attendance_date) FROM attendance "
        "WHERE check_in_time IS NOT NULL OR check_out_time IS NOT NULL"
    )).scalar()
    if first_day is None:
        return

    day = max(first_day, current.date() - timedelta(days=DAYS_TO_CHECK))
    while day <= current.date():
        ready = day < current.date() or current.time() >= settings.absence_marking_time
        if ready and is_working_day(settings, day):
            anyone_came = db.execute(text(
                "SELECT 1 FROM attendance WHERE attendance_date = :d "
                "AND (check_in_time IS NOT NULL OR check_out_time IS NOT NULL) LIMIT 1"
            ), {"d": day}).first()
            if anyone_came:
                # INSERT IGNORE skips anyone who already has a record that day
                db.execute(text("""
                    INSERT IGNORE INTO attendance (employee_id, attendance_date, attendance_status)
                    SELECT e.employee_id, :d, 'ABSENT'
                    FROM employees e
                    WHERE e.employment_status = 'ACTIVE' AND e.joining_date <= :d
                """), {"d": day})
        day += timedelta(days=1)


def process_attendance(db, settings):
    current = now()
    _mark_missing_checkouts(db, settings, current)
    _mark_absences(db, settings, current)
    db.commit()
