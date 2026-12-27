# backend/app/services/summary.py
# Totals for a set of attendance records (used by employee summaries and reports).

from decimal import Decimal


def summarize(records):
    # "Came" = checked in, or checked out without checking in (MISSING_CHECKIN)
    came = [r for r in records if r.check_in_time is not None or r.check_out_time is not None]
    return {
        "present_days": len(came),
        "absent_days": sum(1 for r in records if r.attendance_status == "ABSENT"),
        "late_arrivals": sum(1 for r in came if r.late_minutes > 0),
        "early_departures": sum(1 for r in came if r.early_departure_minutes > 0),
        "missing_checkouts": sum(1 for r in records if r.attendance_status == "MISSING_CHECKOUT"),
        "missing_checkins": sum(1 for r in records if r.attendance_status == "MISSING_CHECKIN"),
        "total_working_hours": sum((r.working_hours or Decimal(0) for r in came), Decimal("0.00")),
        "total_overtime_hours": sum((r.overtime_hours or Decimal(0) for r in came), Decimal("0.00")),
    }
