# backend/app/schemas/face.py
# The shape of face enrollment data.
#
# An "embedding" is a list of numbers (for MobileFaceNet usually 128 or 192)
# that describes a face. The app creates it; the backend only stores it.

import math
from datetime import datetime
from typing import Annotated, Optional

from pydantic import BaseModel, ConfigDict, Field, StringConstraints, field_validator, model_validator

SAMPLES_PER_EMPLOYEE = 5
MIN_EMBEDDING_SIZE = 64
MAX_EMBEDDING_SIZE = 1024

ModelVersion = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=50)]


class FaceSample(BaseModel):
    sample_number: int = Field(ge=1, le=SAMPLES_PER_EMPLOYEE)
    embedding: list[float] = Field(min_length=MIN_EMBEDDING_SIZE, max_length=MAX_EMBEDDING_SIZE)

    @field_validator("embedding")
    @classmethod
    def must_be_real_numbers(cls, values):
        if not all(math.isfinite(v) for v in values):
            raise ValueError("embedding contains an invalid number")
        if not any(v != 0 for v in values):
            raise ValueError("embedding can't be all zeros")
        return values


class EnrollmentRequest(BaseModel):
    """Sent by the app after capturing five face samples."""
    model_config = ConfigDict(extra="forbid")

    model_version: ModelVersion = Field(examples=["mobilefacenet-v1"])
    samples: list[FaceSample] = Field(min_length=SAMPLES_PER_EMPLOYEE,
                                      max_length=SAMPLES_PER_EMPLOYEE)

    @model_validator(mode="after")
    def check_samples(self):
        numbers = sorted(s.sample_number for s in self.samples)
        if numbers != list(range(1, SAMPLES_PER_EMPLOYEE + 1)):
            raise ValueError("samples must be numbered 1 to 5, each once")
        if len({len(s.embedding) for s in self.samples}) != 1:
            raise ValueError("all five embeddings must be the same size")
        return self


class EnrollmentStatus(BaseModel):
    employee_id: int
    employee_code: str
    enrolled: bool
    sample_count: int
    model_version: Optional[str]
    enrolled_at: Optional[datetime]


class EmployeeFaceTemplate(BaseModel):
    """One employee's stored samples, sent to the kiosk for matching."""
    employee_id: int
    employee_code: str
    full_name: str
    model_version: str
    embeddings: list[list[float]]
