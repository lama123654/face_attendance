# backend/app/routes/face.py
# Face enrollment (admin) and face templates for recognition (kiosk).

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import delete, func, select
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Employee, FaceEmbedding
from app.schemas.face import (
    SAMPLES_PER_EMPLOYEE, EmployeeFaceTemplate, EnrollmentRequest, EnrollmentStatus,
)
from app.utils.dependencies import get_current_admin, get_current_kiosk
from app.utils.embeddings import bytes_to_embedding, embedding_to_bytes
from app.utils.security import format_employee_code

router = APIRouter(prefix="/face", tags=["Face enrollment"])


def _find_employee(db, employee_id):
    employee = db.get(Employee, employee_id)
    if employee is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Employee not found")
    return employee


def _status(db, employee):
    count, version, enrolled_at = db.execute(
        select(func.count(), func.max(FaceEmbedding.model_version), func.max(FaceEmbedding.created_at))
        .where(FaceEmbedding.employee_id == employee.employee_id)
    ).one()
    return EnrollmentStatus(
        employee_id=employee.employee_id,
        employee_code=format_employee_code(employee.employee_id),
        enrolled=count == SAMPLES_PER_EMPLOYEE,
        sample_count=count,
        model_version=version,
        enrolled_at=enrolled_at,
    )


@router.post("/enroll/{employee_id}", response_model=EnrollmentStatus,
             dependencies=[Depends(get_current_admin)])
def enroll_face(employee_id: int, data: EnrollmentRequest, db: Session = Depends(get_db)):
    """Save five face samples for an employee. Replaces any old samples."""
    employee = _find_employee(db, employee_id)
    if employee.employment_status != "ACTIVE":
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST,
                            detail="Reactivate this employee before enrolling their face")

    # Old samples are removed and new ones added in one transaction,
    # so the employee never ends up with a mix of old and new samples.
    db.execute(delete(FaceEmbedding).where(FaceEmbedding.employee_id == employee_id))
    for sample in data.samples:
        db.add(FaceEmbedding(
            employee_id=employee_id,
            sample_number=sample.sample_number,
            embedding_data=embedding_to_bytes(sample.embedding),
            model_version=data.model_version,
        ))
    db.commit()
    return _status(db, employee)


@router.get("/status/{employee_id}", response_model=EnrollmentStatus,
            dependencies=[Depends(get_current_admin)])
def enrollment_status(employee_id: int, db: Session = Depends(get_db)):
    """Show whether an employee's face is enrolled."""
    return _status(db, _find_employee(db, employee_id))


@router.delete("/enroll/{employee_id}", response_model=EnrollmentStatus,
               dependencies=[Depends(get_current_admin)])
def remove_enrollment(employee_id: int, db: Session = Depends(get_db)):
    """Delete an employee's face samples (for example, to enroll again later)."""
    employee = _find_employee(db, employee_id)
    db.execute(delete(FaceEmbedding).where(FaceEmbedding.employee_id == employee_id))
    db.commit()
    return _status(db, employee)


@router.get("/templates", response_model=list[EmployeeFaceTemplate],
            dependencies=[Depends(get_current_kiosk)])
def face_templates(db: Session = Depends(get_db)):
    """Face samples of all ACTIVE, fully enrolled employees.
    Only an activated kiosk can download these."""
    rows = db.execute(
        select(Employee, FaceEmbedding)
        .join(FaceEmbedding, FaceEmbedding.employee_id == Employee.employee_id)
        .where(Employee.employment_status == "ACTIVE")
        .order_by(Employee.employee_id, FaceEmbedding.sample_number)
    ).all()

    templates = {}
    for employee, sample in rows:
        if employee.employee_id not in templates:
            templates[employee.employee_id] = EmployeeFaceTemplate(
                employee_id=employee.employee_id,
                employee_code=format_employee_code(employee.employee_id),
                full_name=employee.full_name,
                model_version=sample.model_version,
                embeddings=[],
            )
        templates[employee.employee_id].embeddings.append(bytes_to_embedding(sample.embedding_data))

    return [t for t in templates.values() if len(t.embeddings) == SAMPLES_PER_EMPLOYEE]
