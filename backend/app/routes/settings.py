# backend/app/routes/settings.py
# The one shared office schedule.

from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import OfficeSettings
from app.schemas.settings import OfficeSettingsData
from app.utils.dependencies import get_current_admin

router = APIRouter(prefix="/settings", tags=["Office settings (admin)"],
                   dependencies=[Depends(get_current_admin)])


def _to_data(settings):
    return OfficeSettingsData(
        office_start_time=settings.office_start_time,
        office_end_time=settings.office_end_time,
        late_grace_minutes=settings.late_grace_minutes,
        min_overtime_minutes=settings.min_overtime_minutes,
        working_days=settings.working_days.split(","),
        absence_marking_time=settings.absence_marking_time,
    )


@router.get("", response_model=OfficeSettingsData)
def get_settings(db: Session = Depends(get_db)):
    return _to_data(db.get(OfficeSettings, 1))


@router.put("", response_model=OfficeSettingsData)
def update_settings(data: OfficeSettingsData, db: Session = Depends(get_db)):
    """Change the schedule. Records already completed keep their old
    calculations; new check-ins and check-outs use the new values."""
    settings = db.get(OfficeSettings, 1)
    settings.office_start_time = data.office_start_time
    settings.office_end_time = data.office_end_time
    settings.late_grace_minutes = data.late_grace_minutes
    settings.min_overtime_minutes = data.min_overtime_minutes
    settings.working_days = ",".join(data.working_days)
    settings.absence_marking_time = data.absence_marking_time
    db.commit()
    return _to_data(settings)
