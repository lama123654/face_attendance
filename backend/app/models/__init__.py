# backend/app/models/__init__.py
# Python classes that match the MySQL tables.

from app.models.admin import Admin
from app.models.employee import Employee, EmployeeCredential
from app.models.face import FaceEmbedding
from app.models.attendance import Attendance, OfficeSettings
