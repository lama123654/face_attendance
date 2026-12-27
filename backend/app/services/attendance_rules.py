# backend/app/services/attendance_rules.py
# The office rules for lateness, early departure, working hours and overtime.
# Kept separate from the APIs so they are easy to read, test and explain.

from datetime import datetime
from decimal import ROUND_HALF_UP, Decimal

# Python's weekday(): Monday = 0 ... Sunday = 6
DAY_CODES = ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"]


def is_working_day(settings, day):
    return DAY_CODES[day.weekday()] in settings.working_days.split(",")


def _minutes(start, end):
    """Whole minutes from start to end (negative if end is earlier)."""
    return int((end - start).total_seconds() // 60)


def _hours(seconds):
    return Decimal(max(seconds, 0) / 3600).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def calculate_late_minutes(settings, check_in):
    """Minutes after the start time, but only if beyond the grace period.
    Example: start 09:00, grace 10 -> 09:10 is on time, 09:15 is 15 minutes late."""
    if not is_working_day(settings, check_in.date()):
        return 0
    start = datetime.combine(check_in.date(), settings.office_start_time)
    late = _minutes(start, check_in)
    return late if late > settings.late_grace_minutes else 0


def _overtime_hours(settings, extra_seconds):
    """Extra time shorter than the minimum is not overtime.
    Once it reaches the minimum, ALL of it counts.
    Example with a 30-minute minimum: 12 min -> 0 h, 45 min -> 0.75 h."""
    if extra_seconds < settings.min_overtime_minutes * 60:
        return _hours(0)
    return _hours(extra_seconds)


def calculate_checkout(settings, check_in, check_out):
    """Early departure, working hours and overtime for a completed day.
    Overtime counts only time after the office end time.
    On a non-working day, all hours worked count as overtime."""
    worked_seconds = (check_out - check_in).total_seconds()

    if not is_working_day(settings, check_in.date()):
        return {
            "early_departure_minutes": 0,
            "working_hours": _hours(worked_seconds),
            "overtime_hours": _overtime_hours(settings, worked_seconds),
        }

    office_end = datetime.combine(check_in.date(), settings.office_end_time)
    overtime_from = max(office_end, check_in)  # someone may arrive after closing
    return {
        "early_departure_minutes": max(_minutes(check_out, office_end), 0),
        "working_hours": _hours(worked_seconds),
        "overtime_hours": _overtime_hours(settings, (check_out - overtime_from).total_seconds()),
    }
