# backend/app/routes/kiosk.py
# Turns a tablet into the official attendance kiosk.
#
# The Attendance section has no login, and every phone has the same app,
# so the backend only trusts a device that an admin has activated.
# To cancel ALL kiosk activations (e.g. a stolen tablet), change SECRET_KEY
# in .env and restart. This also logs out every admin and employee.

from fastapi import APIRouter, Depends
from pydantic import BaseModel

from app import config
from app.models import Admin
from app.utils.dependencies import get_current_admin, get_current_kiosk
from app.utils.security import create_access_token

router = APIRouter(prefix="/kiosk", tags=["Kiosk"])


class KioskActivation(BaseModel):
    kiosk_token: str
    expires_in_days: int
    activated_by: str


@router.post("/activate", response_model=KioskActivation)
def activate_kiosk(admin: Admin = Depends(get_current_admin)):
    """An admin, logged in on the tablet, makes it the attendance kiosk.
    The app stores the returned token on that tablet."""
    days = config.KIOSK_TOKEN_EXPIRE_DAYS
    return KioskActivation(
        kiosk_token=create_access_token(0, "kiosk", hours=days * 24),
        expires_in_days=days,
        activated_by=admin.username,
    )


@router.get("/check")
def check_kiosk(_: int = Depends(get_current_kiosk)):
    """The kiosk calls this on start-up to confirm it is still activated."""
    return {"kiosk": "active"}
