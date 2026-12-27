# backend/app/routes/employees.py
# Employee management APIs. Only a logged-in admin can use them.

from typing import Literal, Optional

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import or_, select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Employee, EmployeeCredential
from app.schemas.attendance import SetPin
from app.schemas.employee import EmployeeCreate, EmployeeDetail, EmployeeUpdate
from app.utils.dependencies import get_current_admin
from app.utils.security import hash_secret, parse_employee_code

router = APIRouter(
    prefix="/employees",
    tags=["Employees (admin)"],
    dependencies=[Depends(get_current_admin)],  # every API here needs an admin token
)

EMAIL_TAKEN = "Another employee already uses this email"


def _find_employee(db, employee_id):
    employee = db.get(Employee, employee_id)
    if employee is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Employee not found")
    return employee


def _check_email_free(db, email, own_id=None):
    """Checked before saving, so a rejected email doesn't use up an Employee ID."""
    query = select(Employee.employee_id).where(Employee.email == email)
    if own_id is not None:
        query = query.where(Employee.employee_id != own_id)
    if db.scalar(query) is not None:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail=EMAIL_TAKEN)


def _save(db, employee):
    """Save changes. A duplicate email becomes a clear 409 error."""
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail=EMAIL_TAKEN)
    db.refresh(employee)


@router.post("", response_model=EmployeeDetail, status_code=status.HTTP_201_CREATED)
def register_employee(data: EmployeeCreate, db: Session = Depends(get_db)):
    """Register an employee and create their first login password.
    The Employee ID (EMP001...) is created automatically."""
    _check_email_free(db, data.email)
    employee = Employee(
        full_name=data.full_name,
        email=data.email,
        phone=data.phone,
        designation=data.designation,
        joining_date=data.joining_date,
    )
    db.add(employee)
    try:
        db.flush()  # MySQL creates the employee_id here
    except IntegrityError:
        db.rollback()
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail=EMAIL_TAKEN)

    # Saved in the same transaction: either both rows are saved or neither
    db.add(EmployeeCredential(
        employee_id=employee.employee_id,
        password_hash=hash_secret(data.initial_password),
        must_change_password=True,
    ))
    _save(db, employee)
    return EmployeeDetail.from_employee(employee)


@router.get("", response_model=list[EmployeeDetail])
def list_employees(
    search: Optional[str] = Query(None, max_length=100,
                                  description="Name, email, or Employee ID such as EMP001"),
    employment_status: Optional[Literal["ACTIVE", "INACTIVE"]] = None,
    db: Session = Depends(get_db),
):
    """List employees, with optional search and status filter."""
    query = select(Employee).order_by(Employee.employee_id)

    if employment_status:
        query = query.where(Employee.employment_status == employment_status)

    if search and search.strip():
        text = search.strip()
        conditions = [
            Employee.full_name.contains(text, autoescape=True),
            Employee.email.contains(text, autoescape=True),
        ]
        employee_id = parse_employee_code(text)
        if employee_id:
            conditions.append(Employee.employee_id == employee_id)
        query = query.where(or_(*conditions))

    return [EmployeeDetail.from_employee(e) for e in db.scalars(query)]


@router.get("/{employee_id}", response_model=EmployeeDetail)
def get_employee(employee_id: int, db: Session = Depends(get_db)):
    """Show one employee's details."""
    return EmployeeDetail.from_employee(_find_employee(db, employee_id))


@router.patch("/{employee_id}", response_model=EmployeeDetail)
def update_employee(employee_id: int, data: EmployeeUpdate, db: Session = Depends(get_db)):
    """Change an employee's details. Send only the fields to change."""
    employee = _find_employee(db, employee_id)
    changes = data.model_dump(exclude_unset=True)
    if changes.get("email"):
        _check_email_free(db, changes["email"], own_id=employee_id)

    for field, value in changes.items():
        if value is None:
            raise HTTPException(status_code=422, detail=f"{field} can't be empty")
        setattr(employee, field, value)

    _save(db, employee)
    return EmployeeDetail.from_employee(employee)


@router.post("/{employee_id}/deactivate", response_model=EmployeeDetail)
def deactivate_employee(employee_id: int, db: Session = Depends(get_db)):
    """Stop an employee from logging in. Their records are kept."""
    employee = _find_employee(db, employee_id)
    employee.employment_status = "INACTIVE"
    _save(db, employee)
    return EmployeeDetail.from_employee(employee)


@router.post("/{employee_id}/reactivate", response_model=EmployeeDetail)
def reactivate_employee(employee_id: int, db: Session = Depends(get_db)):
    """Allow a deactivated employee to log in again."""
    employee = _find_employee(db, employee_id)
    employee.employment_status = "ACTIVE"
    _save(db, employee)
    return EmployeeDetail.from_employee(employee)


WEAK_PINS = {"123456", "654321", "123123", "112233", "121212"}


@router.post("/{employee_id}/pin")
def set_employee_pin(employee_id: int, data: SetPin, db: Session = Depends(get_db)):
    """Set or reset the employee's 6-digit backup PIN for the kiosk.
    This also removes any lock caused by wrong PINs."""
    _find_employee(db, employee_id)
    if len(set(data.pin)) == 1 or data.pin in WEAK_PINS:
        raise HTTPException(status_code=422, detail="This PIN is too easy to guess")

    credential = db.scalar(select(EmployeeCredential)
                           .where(EmployeeCredential.employee_id == employee_id))
    credential.pin_hash = hash_secret(data.pin)
    credential.failed_pin_attempts = 0
    credential.pin_locked_until = None
    db.commit()
    return {"message": "PIN set"}
