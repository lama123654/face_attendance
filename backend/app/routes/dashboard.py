# backend/app/routes/dashboard.py
# Today's numbers for the admin dashboard. The app refreshes this every 10-15 seconds.

from decimal import Decimal

from fastapi import APIRouter, Depends
from pydantic import BaseModel
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Attendance, Employee, OfficeSettings
from app.routes.attendance import _record
from app.schemas.attendance import AttendanceRecord
from app.services.attendance_rules import is_working_day
from app.services.processing import process_attendance
from app.utils.clock import now
from app.utils.dependencies import get_current_admin

router = APIRouter(prefix="/dashboard", tags=["Dashboard (admin)"],
                   dependencies=[Depends(get_current_admin)])


class Dashboard(BaseModel):
    date: str
    is_working_day: bool
    total_employees: int          # active employees
    present_today: int            # checked in today
    not_arrived_yet: int          # active, no check-in today (includes absent)
    absent_today: int             # marked ABSENT
    currently_inside: int         # checked in, not yet out
    late_arrivals: int
    early_departures: int
    missing_checkouts: int        # all unresolved, any date
    overtime_hours_today: Decimal
    todays_attendance: list[AttendanceRecord]


@router.get("", response_model=Dashboard)
def dashboard(db: Session = Depends(get_db)):
    settings = db.get(OfficeSettings, 1)
    process_attendance(db, settings)
    today = now().date()

    total = db.scalar(select(func.count()).select_from(Employee)
                      .where(Employee.employment_status == "ACTIVE"))
    rows = db.execute(select(Attendance, Employee)
                      .join(Employee, Employee.employee_id == Attendance.employee_id)
                      .where(Attendance.attendance_date == today)
                      .order_by(Attendance.check_in_time.desc())).all()
    records = [r for r, _ in rows]
    # "Came" includes someone who checked out without checking in (MISSING_CHECKIN)
    came = [r for r in records if r.check_in_time is not None or r.check_out_time is not None]
    active_came = sum(1 for r, e in rows
                      if (r.check_in_time or r.check_out_time) and e.employment_status == "ACTIVE")

    return Dashboard(
        date=today.isoformat(),
        is_working_day=is_working_day(settings, today),
        total_employees=total,
        present_today=len(came),
        not_arrived_yet=max(total - active_came, 0),
        absent_today=sum(1 for r in records if r.attendance_status == "ABSENT"),
        currently_inside=sum(1 for r in came if r.check_out_time is None),
        late_arrivals=sum(1 for r in came if r.late_minutes > 0),
        early_departures=sum(1 for r in came if r.early_departure_minutes > 0),
        missing_checkouts=db.scalar(select(func.count()).select_from(Attendance)
                                    .where(Attendance.attendance_status == "MISSING_CHECKOUT")),
        overtime_hours_today=sum((r.overtime_hours or Decimal(0) for r in came), Decimal("0.00")),
        todays_attendance=[_record(r, e) for r, e in rows],
    )
