# backend/app/schemas/auth.py
# The shape of the data the app sends and receives when logging in.

from pydantic import BaseModel, ConfigDict, Field


class AdminLoginRequest(BaseModel):
    username: str = Field(min_length=1, max_length=50)
    password: str = Field(min_length=1, max_length=128)


class EmployeeLoginRequest(BaseModel):
    employee_code: str = Field(min_length=1, max_length=20, examples=["EMP001"])
    password: str = Field(min_length=1, max_length=128)


class AdminInfo(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    admin_id: int
    full_name: str
    username: str
    email: str


class EmployeeInfo(BaseModel):
    employee_id: int
    employee_code: str
    full_name: str
    designation: str


class AdminLoginResponse(BaseModel):
    access_token: str
    token_type: str = "bearer"
    expires_in_hours: int
    admin: AdminInfo


class EmployeeLoginResponse(BaseModel):
    access_token: str
    token_type: str = "bearer"
    expires_in_hours: int
    must_change_password: bool
    employee: EmployeeInfo
