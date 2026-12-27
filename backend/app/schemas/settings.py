# backend/app/schemas/settings.py

from datetime import time
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, model_validator

Day = Literal["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"]
DAY_ORDER = ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"]


class OfficeSettingsData(BaseModel):
    model_config = ConfigDict(extra="forbid")

    office_start_time: time = Field(examples=["09:00"])
    office_end_time: time = Field(examples=["17:00"])
    late_grace_minutes: int = Field(ge=0, le=120)
    min_overtime_minutes: int = Field(ge=0, le=240,
                                      description="Shorter extra time after closing is not overtime")
    working_days: list[Day] = Field(min_length=1, max_length=7, examples=[DAY_ORDER[:6]])
    absence_marking_time: time = Field(examples=["12:00"])

    @model_validator(mode="after")
    def check_times(self):
        if self.office_end_time <= self.office_start_time:
            raise ValueError("office_end_time must be after office_start_time")
        if not self.office_start_time <= self.absence_marking_time <= self.office_end_time:
            raise ValueError("absence_marking_time must be between the start and end times")
        if len(set(self.working_days)) != len(self.working_days):
            raise ValueError("each working day may appear only once")
        self.working_days = sorted(self.working_days, key=DAY_ORDER.index)
        return self
