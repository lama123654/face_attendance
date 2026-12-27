# backend/app/utils/clock.py
# The ONE place the backend reads the time. Attendance never trusts the
# phone's clock, because someone could change it to fake an early arrival.

from datetime import datetime
from zoneinfo import ZoneInfo

from app import config

OFFICE_ZONE = ZoneInfo(config.OFFICE_TIMEZONE)


def now():
    """Current office time, to the second, without time zone info (as MySQL stores it)."""
    return datetime.now(OFFICE_ZONE).replace(tzinfo=None, microsecond=0)
