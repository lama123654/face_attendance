# backend/app/routes/attendance.py
# Check-in and check-out (kiosk), PIN backup (kiosk) and attendance records (admin).
#
# The rule "PIN only after 3 failed face attempts" is enforced by the kiosk app.
# The backend's part is: only the activated kiosk can call these APIs, every
# PIN use is saved as "PIN", and wrong PINs lock the PIN for a while.

from datetime import date, datetime, timedelta
from typing import Literal, Optional

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app import config
from app.database import get_db
from app.models import Admin, Attendance, Employee, EmployeeCredential, OfficeSettings
from app.schemas.attendance import (
    AttendanceAction, AttendanceRecord, AttendanceResult, CheckinCorrection, CheckoutCorrection, KioskEmployee,
    ManualEntry, PinCheck,
)
from app.services.attendance_rules import calculate_checkout, calculate_late_minutes
from app.services.processing import process_attendance
from app.utils.clock import now
from app.utils.dependencies import get_current_admin, get_current_kiosk
from app.utils.security import format_employee_code, parse_employee_code, verify_secret, waste_same_time

router = APIRouter(prefix="/attendance", tags=["Attendance"])

WRONG_PIN = "Incorrect Employee ID or PIN"


def _error(code, message):
    return HTTPException(status_code=code, detail=message)


def _settings(db):
    settings = db.get(OfficeSettings, 1)
    if settings is None:
        raise _error(500, "Office settings are missing. Run setup_database.sql again.")
    return settings


def _active_employee(db, employee_code):
    employee_id = parse_employee_code(employee_code)
    employee = db.get(Employee, employee_id) if employee_id else None
    if employee is None or employee.employment_status != "ACTIVE":
        return None
    return employee


def _check_pin(db, employee, pin):
    """Raise an error unless the PIN is right. Counts wrong attempts."""
    if employee is None:
        waste_same_time(pin)
        raise _error(401, WRONG_PIN)

    credential = db.scalar(select(EmployeeCredential)
                           .where(EmployeeCredential.employee_id == employee.employee_id)
                           .with_for_update())
    current = now()

    if credential.pin_locked_until and current < credential.pin_locked_until:
        until = credential.pin_locked_until.strftime("%H:%M")
        raise _error(429, f"Too many wrong PINs. Try again after {until} or ask an admin.")

    if credential.pin_hash is None or not verify_secret(pin, credential.pin_hash):
        if credential.pin_hash is None:
            waste_same_time(pin)
        credential.failed_pin_attempts += 1
        if credential.failed_pin_attempts >= config.PIN_MAX_ATTEMPTS:
            credential.failed_pin_attempts = 0
            credential.pin_locked_until = current + timedelta(minutes=config.PIN_LOCK_MINUTES)
        db.commit()
        raise _error(401, WRONG_PIN)

    credential.failed_pin_attempts = 0
    credential.pin_locked_until = None


def _identify(db, data):
    """Find the employee for a kiosk request and check the PIN if one is used."""
    employee = _active_employee(db, data.employee_code)
    if data.method == "PIN":
        _check_pin(db, employee, data.pin)
    elif employee is None:
        raise _error(404, "Employee not found or inactive")
    return employee


def _today_record(db, employee_id, day):
    # FOR UPDATE: if two requests arrive together, the second waits for the first
    return db.scalar(select(Attendance)
                     .where(Attendance.employee_id == employee_id,
                            Attendance.attendance_date == day)
                     .with_for_update())


def _result(employee, record, action, message):
    return AttendanceResult(
        employee_code=format_employee_code(employee.employee_id),
        full_name=employee.full_name,
        action=action,
        time=record.check_in_time if action == "CHECK_IN" else record.check_out_time,
        late_minutes=record.late_minutes,
        early_departure_minutes=record.early_departure_minutes,
        working_hours=record.working_hours,
        overtime_hours=record.overtime_hours,
        message=message,
    )


def _checkout_without_checkin(db, employee, record, data, current):
    """The employee forgot to check in. Save the check-out anyway and mark the
    day MISSING_CHECKIN; an admin adds the real check-in time later.
    Hours, lateness and overtime stay empty until then (the start is unknown)."""
    if record is not None and record.check_out_time is not None:
        raise _error(409, f"{employee.full_name} already checked out today at "
                          f"{record.check_out_time.strftime('%H:%M')}")

    def fill(row):
        row.check_out_time = current
        row.attendance_status = "MISSING_CHECKIN"   # an ABSENT row is replaced
        row.checkout_verification_method = data.method
        row.early_departure_minutes = 0
        row.working_hours = None
        row.overtime_hours = None

    if record is None:
        record = Attendance(employee_id=employee.employee_id, attendance_date=current.date())
        db.add(record)
    fill(record)
    try:
        db.commit()
    except IntegrityError:
        # Absence marking created today's row a moment earlier: fill that one
        db.rollback()
        record = _today_record(db, employee.employee_id, current.date())
        if record is None or record.check_in_time is not None or record.check_out_time is not None:
            raise _error(409, "Attendance changed at the same moment. Please try again.")
        fill(record)
        db.commit()

    message = (f"Goodbye, {employee.full_name}. Checked out at {current.strftime('%H:%M')}. "
               "You didn't check in today, so ask an admin to add your check-in time.")
    return _result(employee, record, "CHECK_OUT", message)

# ---------- Kiosk ----------

@router.post("/pin-verify", response_model=KioskEmployee,
             dependencies=[Depends(get_current_kiosk)])
def verify_pin(data: PinCheck, db: Session = Depends(get_db)):
    """Kiosk PIN screen: check the Employee ID and PIN, then show who it is.
    The kiosk sends the PIN again with Check In / Check Out."""
    employee = _active_employee(db, data.employee_code)
    _check_pin(db, employee, data.pin)
    db.commit()
    return KioskEmployee(employee_id=employee.employee_id,
                         employee_code=format_employee_code(employee.employee_id),
                         full_name=employee.full_name, designation=employee.designation)


@router.post("/check-in", response_model=AttendanceResult,
             dependencies=[Depends(get_current_kiosk)])
def check_in(data: AttendanceAction, db: Session = Depends(get_db)):
    employee = _identify(db, data)
    settings = _settings(db)
    current = now()

    record = _today_record(db, employee.employee_id, current.date())
    if record is not None and record.check_in_time is not None:
        raise _error(409, f"{employee.full_name} already checked in today at "
                          f"{record.check_in_time.strftime('%H:%M')}")
    if record is not None and record.check_out_time is not None:
        # Checked out earlier today without checking in (MISSING_CHECKIN)
        raise _error(409, f"{employee.full_name} already checked out today at "
                          f"{record.check_out_time.strftime('%H:%M')}. "
                          "Ask an admin to add your check-in time.")

    if record is None:
        record = Attendance(employee_id=employee.employee_id, attendance_date=current.date())
        db.add(record)

    # An ABSENT record (if absence was already marked) becomes PRESENT
    record.check_in_time = current
    record.attendance_status = "PRESENT"
    record.late_minutes = calculate_late_minutes(settings, current)
    record.verification_method = data.method

    try:
        db.commit()
    except IntegrityError:
        # Someone else created today's row a moment earlier: either another
        # check-in, or absence marking. An ABSENT row is simply filled in.
        db.rollback()
        record = _today_record(db, employee.employee_id, current.date())
        if record is None or record.check_in_time is not None:
            raise _error(409, f"{employee.full_name} already checked in today")
        record.check_in_time = current
        record.attendance_status = "PRESENT"
        record.late_minutes = calculate_late_minutes(settings, current)
        record.verification_method = data.method
        db.commit()

    message = f"Welcome, {employee.full_name}. Checked in at {current.strftime('%H:%M')}."
    if record.late_minutes:
        message += f" You are {record.late_minutes} minutes late."
    return _result(employee, record, "CHECK_IN", message)


@router.post("/check-out", response_model=AttendanceResult,
             dependencies=[Depends(get_current_kiosk)])
def check_out(data: AttendanceAction, db: Session = Depends(get_db)):
    employee = _identify(db, data)
    settings = _settings(db)
    current = now()

    record = _today_record(db, employee.employee_id, current.date())
    if record is None or record.check_in_time is None:
        return _checkout_without_checkin(db, employee, record, data, current)
    if record.check_out_time is not None:
        raise _error(409, f"{employee.full_name} already checked out today at "
                          f"{record.check_out_time.strftime('%H:%M')}")
    if current - record.check_in_time < timedelta(minutes=1):
        raise _error(409, "You checked in less than a minute ago. Please wait before checking out.")

    record.check_out_time = current
    record.attendance_status = "PRESENT"   # also clears MISSING_CHECKOUT
    record.checkout_verification_method = data.method
    for field, value in calculate_checkout(settings, record.check_in_time, current).items():
        setattr(record, field, value)
    db.commit()

    message = f"Goodbye, {employee.full_name}. Checked out at {current.strftime('%H:%M')}."
    if record.early_departure_minutes:
        message += f" You left {record.early_departure_minutes} minutes early."
    return _result(employee, record, "CHECK_OUT", message)


# ---------- Admin ----------

@router.get("", response_model=list[AttendanceRecord],
            dependencies=[Depends(get_current_admin)])
def list_attendance(
    date_from: Optional[date] = Query(None, description="Default: today"),
    date_to: Optional[date] = Query(None, description="Default: same as date_from"),
    employee_id: Optional[int] = None,
    attendance_status: Optional[Literal["PRESENT", "ABSENT", "MISSING_CHECKOUT", "MISSING_CHECKIN"]] = None,
    late_only: bool = False,
    db: Session = Depends(get_db),
):
    """Attendance records, filtered by date range, employee and status."""
    process_attendance(db, _settings(db))
    date_from = date_from or now().date()
    date_to = date_to or date_from
    if date_to < date_from:
        raise _error(422, "date_to must be on or after date_from")
    if (date_to - date_from).days > 366:
        raise _error(422, "Please choose a range of one year or less")

    query = (select(Attendance, Employee)
             .join(Employee, Employee.employee_id == Attendance.employee_id)
             .where(Attendance.attendance_date.between(date_from, date_to))
             .order_by(Attendance.attendance_date.desc(), Employee.employee_id))
    if employee_id:
        query = query.where(Attendance.employee_id == employee_id)
    if attendance_status:
        query = query.where(Attendance.attendance_status == attendance_status)
    if late_only:
        query = query.where(Attendance.late_minutes > 0)

    return [_record(record, employee) for record, employee in db.execute(query)]


def _record(record, employee):
    return AttendanceRecord(
        employee_code=format_employee_code(employee.employee_id),
        full_name=employee.full_name,
        **{c: getattr(record, c) for c in AttendanceRecord.model_fields
           if c not in ("employee_code", "full_name")},
    )


@router.post("/{attendance_id}/correct-checkin", response_model=AttendanceRecord)
def correct_checkin(attendance_id: int, data: CheckinCorrection,
                    admin: Admin = Depends(get_current_admin), db: Session = Depends(get_db)):
    """Admin enters the real check-in time for a day the employee checked out
    without checking in (MISSING_CHECKIN). Hours, lateness and overtime are
    then calculated as for a normal day."""
    record = db.get(Attendance, attendance_id, with_for_update=True)
    if record is None:
        raise _error(404, "Attendance record not found")
    if record.attendance_status != "MISSING_CHECKIN" or record.check_out_time is None:
        raise _error(409, "Only a record marked 'Missing check-in' can have its check-in corrected")

    check_in = data.check_in_time.replace(second=0, microsecond=0)
    if check_in.date() != record.attendance_date:
        raise _error(422, "The check-in must be on the same day as the record")
    if check_in >= record.check_out_time:
        raise _error(422, "Check-in must be before the check-out time")
    if check_in > now():
        raise _error(422, "Check-in can't be in the future")

    settings = _settings(db)
    record.check_in_time = check_in
    record.attendance_status = "PRESENT"
    record.verification_method = "MANUAL"
    record.late_minutes = calculate_late_minutes(settings, check_in)
    record.checkin_corrected_by = admin.admin_id
    record.checkin_correction_reason = data.reason
    for field, value in calculate_checkout(settings, check_in, record.check_out_time).items():
        setattr(record, field, value)
    db.commit()
    return _record(record, db.get(Employee, record.employee_id))


@router.post("/{attendance_id}/correct-checkout", response_model=AttendanceRecord)
def correct_checkout(attendance_id: int, data: CheckoutCorrection,
                     admin: Admin = Depends(get_current_admin), db: Session = Depends(get_db)):
    """Admin enters the real checkout time for a record without one,
    after checking when the employee actually left."""
    record = db.get(Attendance, attendance_id, with_for_update=True)
    if record is None:
        raise _error(404, "Attendance record not found")
    if record.check_in_time is None:
        raise _error(409, "This record has no check-in, so there is nothing to correct")
    if record.check_out_time is not None:
        raise _error(409, "This record already has a checkout")

    checkout = data.check_out_time.replace(second=0, microsecond=0)
    if checkout <= record.check_in_time:
        raise _error(422, "Checkout must be after the check-in time")
    if checkout - record.check_in_time > timedelta(hours=24):
        raise _error(422, "Checkout must be within 24 hours of check-in")
    if checkout > now():
        raise _error(422, "Checkout can't be in the future")

    record.check_out_time = checkout
    record.attendance_status = "PRESENT"
    record.checkout_verification_method = "MANUAL"
    record.checkout_corrected_by = admin.admin_id
    record.checkout_correction_reason = data.reason
    for field, value in calculate_checkout(_settings(db), record.check_in_time, checkout).items():
        setattr(record, field, value)
    db.commit()
    return _record(record, db.get(Employee, record.employee_id))


@router.post("/manual", response_model=AttendanceRecord, status_code=201)
def manual_entry(data: ManualEntry, admin: Admin = Depends(get_current_admin),
                 db: Session = Depends(get_db)):
    """Admin adds attendance by hand, e.g. when the kiosk or server was down.
    Replaces an ABSENT mark; refused if the employee already checked in."""
    employee = db.get(Employee, data.employee_id)
    if employee is None:
        raise _error(404, "Employee not found")
    if data.attendance_date < employee.joining_date:
        raise _error(422, "The date is before the employee's joining date")

    check_in = datetime.combine(data.attendance_date, data.check_in_time.replace(second=0, microsecond=0))
    check_out = (datetime.combine(data.attendance_date, data.check_out_time.replace(second=0, microsecond=0))
                 if data.check_out_time else None)
    if check_out and check_out <= check_in:
        raise _error(422, "Check-out must be after check-in")
    if (check_out or check_in) > now():
        raise _error(422, "Times can't be in the future")

    record = _today_record(db, employee.employee_id, data.attendance_date)
    if record is not None and record.check_in_time is not None:
        raise _error(409, "This employee already has attendance for that date")
    if record is not None and record.attendance_status == "MISSING_CHECKIN":
        raise _error(409, "This employee checked out that day without checking in. "
                          "Use 'Correct check-in' on that record instead.")
    if record is None:
        record = Attendance(employee_id=employee.employee_id, attendance_date=data.attendance_date)
        db.add(record)

    settings = _settings(db)
    record.check_in_time = check_in
    record.check_out_time = check_out
    record.attendance_status = "PRESENT"
    record.late_minutes = calculate_late_minutes(settings, check_in)
    record.verification_method = "MANUAL"
    record.created_by_admin_id = admin.admin_id
    record.manual_entry_reason = data.reason
    if check_out:
        record.checkout_verification_method = "MANUAL"
        for field, value in calculate_checkout(settings, check_in, check_out).items():
            setattr(record, field, value)
    db.commit()
    process_attendance(db, settings)  # marks it MISSING_CHECKOUT if a past day has no checkout
    db.refresh(record)
    return _record(record, employee)
