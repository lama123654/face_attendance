# backend/app/schemas/admin.py

from datetime import datetime
from typing import Annotated

from pydantic import BaseModel, ConfigDict, EmailStr, Field, StringConstraints

from app.schemas.employee import Name

Username = Annotated[str, StringConstraints(strip_whitespace=True, min_length=3, max_length=50,
                                            pattern=r"^[A-Za-z0-9_.]+$")]


class AdminCreate(BaseModel):
    model_config = ConfigDict(extra="forbid")

    full_name: Name
    username: Username
    email: Annotated[EmailStr, Field(max_length=150)]
    password: Annotated[str, Field(min_length=8, max_length=72)]


class AdminDetail(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    admin_id: int
    full_name: str
    username: str
    email: str
    account_status: str
    created_at: datetime
