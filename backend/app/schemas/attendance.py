# backend/app/schemas/attendance.py
# The shape of attendance data.

from datetime import date, datetime, time
from decimal import Decimal
from typing import Annotated, Literal, Optional

from pydantic import BaseModel, ConfigDict, Field, StringConstraints, model_validator

Pin = Annotated[str, StringConstraints(pattern=r"^\d{6}$")]
EmployeeCode = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=20)]


class AttendanceAction(BaseModel):
    """Sent by the kiosk when an employee taps Check In or Check Out."""
    model_config = ConfigDict(extra="forbid")

    employee_code: EmployeeCode = Field(examples=["EMP001"])
    method: Literal["FACE", "PIN"]
    pin: Optional[Pin] = Field(None, description="Required only when method is PIN")

    @model_validator(mode="after")
    def pin_needed_for_pin_method(self):
        if self.method == "PIN" and self.pin is None:
            raise ValueError("pin is required when method is PIN")
        if self.method == "FACE" and self.pin is not None:
            raise ValueError("pin must not be sent when method is FACE")
        return self


class PinCheck(BaseModel):
    model_config = ConfigDict(extra="forbid")

    employee_code: EmployeeCode = Field(examples=["EMP001"])
    pin: Pin


class SetPin(BaseModel):
    pin: Pin = Field(examples=["482915"])


class KioskEmployee(BaseModel):
    employee_id: int
    employee_code: str
    full_name: str
    designation: str


class AttendanceResult(BaseModel):
    """What the kiosk shows after a successful check-in or check-out."""
    employee_code: str
    full_name: str
    action: Literal["CHECK_IN", "CHECK_OUT"]
    time: datetime
    late_minutes: int
    early_departure_minutes: int
    working_hours: Optional[Decimal]
    overtime_hours: Optional[Decimal]
    message: str


class AttendanceRecord(BaseModel):
    attendance_id: int
    employee_id: int
    employee_code: str
    full_name: str
    attendance_date: date
    check_in_time: Optional[datetime]
    check_out_time: Optional[datetime]
    attendance_status: str
    late_minutes: int
    early_departure_minutes: int
    working_hours: Optional[Decimal]
    overtime_hours: Optional[Decimal]
    verification_method: Optional[str]
    checkout_verification_method: Optional[str]


Reason = Annotated[str, StringConstraints(strip_whitespace=True, min_length=5, max_length=255)]


class CheckoutCorrection(BaseModel):
    model_config = ConfigDict(extra="forbid")

    check_out_time: datetime = Field(examples=["2026-12-23T17:30:00"])
    reason: Reason = Field(examples=["Forgot to check out; confirmed with CCTV"])


class CheckinCorrection(BaseModel):
    """Admin enters the real check-in time for a check-out without a check-in."""
    model_config = ConfigDict(extra="forbid")

    check_in_time: datetime = Field(examples=["2026-12-23T09:10:00"])
    reason: Reason = Field(examples=["Forgot to check in; arrived 09:10, confirmed by manager"])


class ManualEntry(BaseModel):
    model_config = ConfigDict(extra="forbid")

    employee_id: int
    attendance_date: date
    check_in_time: time = Field(examples=["09:05"])
    check_out_time: Optional[time] = Field(None, examples=["17:00"])
    reason: Reason = Field(examples=["Kiosk was not working"])
