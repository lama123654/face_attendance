# backend/app/routes/auth.py
# Login APIs for admins and employees.

from datetime import timedelta

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import Session

from app import config
from app.database import get_db
from app.models import Admin, Employee, EmployeeCredential
from app.schemas.auth import (
    AdminInfo, AdminLoginRequest, AdminLoginResponse,
    EmployeeInfo, EmployeeLoginRequest, EmployeeLoginResponse,
)
from app.schemas.employee import ChangePasswordRequest
from app.utils.clock import now
from app.utils.dependencies import get_current_admin, get_current_employee
from app.utils.security import (
    create_access_token, format_employee_code, hash_secret, parse_employee_code,
    verify_secret, waste_same_time,
)

router = APIRouter(prefix="/auth", tags=["Authentication"])


def _wrong_login(message):
    return HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail=message)


def _locked(until):
    return HTTPException(
        status_code=status.HTTP_429_TOO_MANY_REQUESTS,
        detail=f"Too many wrong passwords. This admin account is locked until "
               f"{until.strftime('%H:%M')}. Try again then.",
    )


def _inactive(message):
    return HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail=message)


def _employee_info(employee):
    return EmployeeInfo(
        employee_id=employee.employee_id,
        employee_code=format_employee_code(employee.employee_id),
        full_name=employee.full_name,
        designation=employee.designation,
    )


@router.post("/admin/login", response_model=AdminLoginResponse)
def admin_login(data: AdminLoginRequest, db: Session = Depends(get_db)):
    """Admin logs in with username and password."""
    admin = db.scalar(select(Admin).where(Admin.username == data.username.strip()))

    # The same message for both cases, so nobody can guess usernames
    if admin is None:
        waste_same_time(data.password)
        raise _wrong_login("Incorrect username or password")

    # Locked after too many wrong passwords: refused even with the right one
    current = now()
    if admin.login_locked_until and current < admin.login_locked_until:
        waste_same_time(data.password)
        raise _locked(admin.login_locked_until)

    if not verify_secret(data.password, admin.password_hash):
        admin.failed_login_attempts += 1
        if admin.failed_login_attempts >= config.ADMIN_MAX_LOGIN_ATTEMPTS:
            admin.failed_login_attempts = 0
            admin.login_locked_until = current + timedelta(minutes=config.ADMIN_LOCK_MINUTES)
            db.commit()
            raise _locked(admin.login_locked_until)
        db.commit()
        raise _wrong_login("Incorrect username or password")

    if admin.account_status != "ACTIVE":
        raise _inactive("This admin account is inactive")

    # Correct password: start counting again from zero
    admin.failed_login_attempts = 0
    admin.login_locked_until = None
    db.commit()

    return AdminLoginResponse(
        access_token=create_access_token(admin.admin_id, "admin"),
        expires_in_hours=config.TOKEN_EXPIRE_HOURS,
        admin=AdminInfo.model_validate(admin),
    )


@router.post("/employee/login", response_model=EmployeeLoginResponse)
def employee_login(data: EmployeeLoginRequest, db: Session = Depends(get_db)):
    """Employee logs in with Employee ID (e.g. EMP001) and password."""
    employee_id = parse_employee_code(data.employee_code)
    employee = db.get(Employee, employee_id) if employee_id else None
    credential = None
    if employee is not None:
        credential = db.scalar(
            select(EmployeeCredential).where(EmployeeCredential.employee_id == employee_id)
        )

    if credential is None:
        waste_same_time(data.password)
        raise _wrong_login("Incorrect Employee ID or password")
    if not verify_secret(data.password, credential.password_hash):
        raise _wrong_login("Incorrect Employee ID or password")
    if employee.employment_status != "ACTIVE":
        raise _inactive("This employee account is inactive")

    return EmployeeLoginResponse(
        access_token=create_access_token(employee.employee_id, "employee"),
        expires_in_hours=config.TOKEN_EXPIRE_HOURS,
        must_change_password=credential.must_change_password,
        employee=_employee_info(employee),
    )


@router.get("/admin/me", response_model=AdminInfo)
def who_am_i_admin(admin: Admin = Depends(get_current_admin)):
    """Test that an admin token works."""
    return admin


@router.get("/employee/me", response_model=EmployeeInfo)
def who_am_i_employee(employee: Employee = Depends(get_current_employee)):
    """Test that an employee token works."""
    return _employee_info(employee)


@router.post("/employee/change-password")
def change_employee_password(
    data: ChangePasswordRequest,
    employee: Employee = Depends(get_current_employee),
    db: Session = Depends(get_db),
):
    """Employee changes their own password (required after first login)."""
    credential = db.scalar(
        select(EmployeeCredential).where(EmployeeCredential.employee_id == employee.employee_id)
    )
    if not verify_secret(data.current_password, credential.password_hash):
        raise HTTPException(status_code=400, detail="Current password is incorrect")
    if data.new_password == data.current_password:
        raise HTTPException(status_code=400, detail="New password must be different")

    credential.password_hash = hash_secret(data.new_password)
    credential.must_change_password = False
    db.commit()
    return {"message": "Password changed"}


@router.post("/admin/change-password")
def change_admin_password(
    data: ChangePasswordRequest,
    admin: Admin = Depends(get_current_admin),
    db: Session = Depends(get_db),
):
    """Admin changes their own password."""
    if not verify_secret(data.current_password, admin.password_hash):
        raise HTTPException(status_code=400, detail="Current password is incorrect")
    if data.new_password == data.current_password:
        raise HTTPException(status_code=400, detail="New password must be different")
    admin.password_hash = hash_secret(data.new_password)
    db.commit()
    return {"message": "Password changed"}
