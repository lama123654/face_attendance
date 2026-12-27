# backend/app/schemas/employee.py
# The shape of employee data sent to and from the API.

from datetime import date, datetime
from typing import Annotated, Optional

from pydantic import BaseModel, ConfigDict, EmailStr, Field, StringConstraints

from app.utils.security import format_employee_code

# Text that is trimmed of spaces at both ends before it is checked
Name = Annotated[str, StringConstraints(strip_whitespace=True, min_length=2, max_length=100)]
Phone = Annotated[str, StringConstraints(strip_whitespace=True, pattern=r"^\+?[0-9][0-9 -]{6,18}$")]
Email = Annotated[EmailStr, Field(max_length=150)]
Password = Annotated[str, Field(min_length=8, max_length=72)]


class EmployeeCreate(BaseModel):
    """What the admin fills in to register an employee."""
    model_config = ConfigDict(extra="forbid")

    full_name: Name
    email: Email
    phone: Phone = Field(examples=["9800000000"])
    designation: Name
    joining_date: date
    initial_password: Password


class EmployeeUpdate(BaseModel):
    """Only the fields that are sent are changed."""
    model_config = ConfigDict(extra="forbid")

    full_name: Optional[Name] = None
    email: Optional[Email] = None
    phone: Optional[Phone] = None
    designation: Optional[Name] = None
    joining_date: Optional[date] = None


class EmployeeDetail(BaseModel):
    employee_id: int
    employee_code: str
    full_name: str
    email: str
    phone: str
    designation: str
    joining_date: date
    profile_photo: Optional[str]
    employment_status: str
    created_at: datetime
    updated_at: datetime

    @classmethod
    def from_employee(cls, employee):
        return cls(
            employee_id=employee.employee_id,
            employee_code=format_employee_code(employee.employee_id),
            full_name=employee.full_name,
            email=employee.email,
            phone=employee.phone,
            designation=employee.designation,
            joining_date=employee.joining_date,
            profile_photo=employee.profile_photo,
            employment_status=employee.employment_status,
            created_at=employee.created_at,
            updated_at=employee.updated_at,
        )


class ChangePasswordRequest(BaseModel):
    current_password: str = Field(min_length=1, max_length=128)
    new_password: Password
