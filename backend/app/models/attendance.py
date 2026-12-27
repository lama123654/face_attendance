# backend/app/models/attendance.py
# Matches the "attendance" and "office_settings" tables.

from datetime import date, datetime, time
from decimal import Decimal
from typing import Optional

from sqlalchemy import ForeignKey, Numeric, String, Time, func
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base


class Attendance(Base):
    __tablename__ = "attendance"

    attendance_id: Mapped[int] = mapped_column(primary_key=True)
    employee_id: Mapped[int] = mapped_column(ForeignKey("employees.employee_id"))
    attendance_date: Mapped[date]
    check_in_time: Mapped[Optional[datetime]]
    check_out_time: Mapped[Optional[datetime]]
    attendance_status: Mapped[str] = mapped_column(String(20))  # PRESENT, ABSENT, MISSING_CHECKOUT, MISSING_CHECKIN
    late_minutes: Mapped[int] = mapped_column(default=0)
    early_departure_minutes: Mapped[int] = mapped_column(default=0)
    working_hours: Mapped[Optional[Decimal]] = mapped_column(Numeric(5, 2))
    overtime_hours: Mapped[Optional[Decimal]] = mapped_column(Numeric(5, 2))
    verification_method: Mapped[Optional[str]] = mapped_column(String(10))           # check-in
    checkout_verification_method: Mapped[Optional[str]] = mapped_column(String(10))
    created_by_admin_id: Mapped[Optional[int]] = mapped_column(ForeignKey("admins.admin_id"))
    manual_entry_reason: Mapped[Optional[str]] = mapped_column(String(255))
    checkout_corrected_by: Mapped[Optional[int]] = mapped_column(ForeignKey("admins.admin_id"))
    checkout_correction_reason: Mapped[Optional[str]] = mapped_column(String(255))
    checkin_corrected_by: Mapped[Optional[int]] = mapped_column(ForeignKey("admins.admin_id"))
    checkin_correction_reason: Mapped[Optional[str]] = mapped_column(String(255))
    updated_at: Mapped[datetime] = mapped_column(server_default=func.now(), onupdate=func.now())


class OfficeSettings(Base):
    __tablename__ = "office_settings"

    setting_id: Mapped[int] = mapped_column(primary_key=True)
    office_start_time: Mapped[time] = mapped_column(Time)
    office_end_time: Mapped[time] = mapped_column(Time)
    late_grace_minutes: Mapped[int]
    min_overtime_minutes: Mapped[int]
    working_days: Mapped[str] = mapped_column(String(30))  # e.g. "SUN,MON,TUE,WED,THU,FRI"
    absence_marking_time: Mapped[time] = mapped_column(Time)
