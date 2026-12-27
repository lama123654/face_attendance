# backend/app/routes/me.py
# The Employee section: an employee sees ONLY their own information.
# The employee is taken from the login token, never from the request,
# so nobody can ask for someone else's records.

import calendar
from datetime import date
from decimal import Decimal
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException, Query
from pydantic import BaseModel
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Attendance, Employee, OfficeSettings
from app.routes.attendance import _record
from app.schemas.attendance import AttendanceRecord
from app.schemas.employee import EmployeeDetail
from app.services.processing import process_attendance
from app.services.summary import summarize
from app.utils.clock import now
from app.utils.dependencies import get_current_employee

router = APIRouter(prefix="/me", tags=["Employee section"])

MonthQuery = Query(None, pattern=r"^\d{4}-(0[1-9]|1[0-2])$",
                   description="YYYY-MM, e.g. 2026-12. Default: this month")


class MonthSummary(BaseModel):
    month: str
    present_days: int
    absent_days: int
    late_arrivals: int
    early_departures: int
    missing_checkouts: int
    total_working_hours: Decimal
    total_overtime_hours: Decimal


class EmployeeDashboard(BaseModel):
    employee_code: str
    full_name: str
    designation: str
    today: Optional[AttendanceRecord]
    this_month: MonthSummary


def _month_range(month):
    month = month or now().strftime("%Y-%m")
    year, number = map(int, month.split("-"))
    if year < 2000 or year > 2100:
        raise HTTPException(status_code=422, detail="Please choose a realistic year")
    last_day = calendar.monthrange(year, number)[1]
    return month, date(year, number, 1), date(year, number, last_day)


def _my_records(db, employee, start, end):
    process_attendance(db, db.get(OfficeSettings, 1))
    return db.scalars(select(Attendance)
                      .where(Attendance.employee_id == employee.employee_id,
                             Attendance.attendance_date.between(start, end))
                      .order_by(Attendance.attendance_date.desc())).all()


def _summary(db, employee, month):
    month, start, end = _month_range(month)
    return MonthSummary(month=month, **summarize(_my_records(db, employee, start, end)))


@router.get("/profile", response_model=EmployeeDetail)
def my_profile(employee: Employee = Depends(get_current_employee)):
    return EmployeeDetail.from_employee(employee)


@router.get("/dashboard", response_model=EmployeeDashboard)
def my_dashboard(employee: Employee = Depends(get_current_employee), db: Session = Depends(get_db)):
    """Today's check-in/out and this month's totals."""
    summary = _summary(db, employee, None)
    today = db.scalar(select(Attendance).where(Attendance.employee_id == employee.employee_id,
                                               Attendance.attendance_date == now().date()))
    detail = EmployeeDetail.from_employee(employee)
    return EmployeeDashboard(
        employee_code=detail.employee_code, full_name=employee.full_name,
        designation=employee.designation,
        today=_record(today, employee) if today else None,
        this_month=summary,
    )


@router.get("/attendance", response_model=list[AttendanceRecord])
def my_attendance(month: Optional[str] = MonthQuery,
                  employee: Employee = Depends(get_current_employee), db: Session = Depends(get_db)):
    """My attendance history for one month, newest first."""
    _, start, end = _month_range(month)
    return [_record(r, employee) for r in _my_records(db, employee, start, end)]


@router.get("/summary", response_model=MonthSummary)
def my_summary(month: Optional[str] = MonthQuery,
               employee: Employee = Depends(get_current_employee), db: Session = Depends(get_db)):
    """My totals for one month."""
    return _summary(db, employee, month)
