# backend/app/routes/admins.py
# Admin account management. All admins have equal permissions.

from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import Admin
from app.schemas.admin import AdminCreate, AdminDetail
from app.utils.dependencies import get_current_admin
from app.utils.security import hash_secret

router = APIRouter(prefix="/admins", tags=["Admin accounts (admin)"],
                   dependencies=[Depends(get_current_admin)])


def _find(db, admin_id):
    admin = db.get(Admin, admin_id)
    if admin is None:
        raise HTTPException(status_code=404, detail="Admin not found")
    return admin


@router.get("", response_model=list[AdminDetail])
def list_admins(db: Session = Depends(get_db)):
    return db.scalars(select(Admin).order_by(Admin.admin_id)).all()


@router.post("", response_model=AdminDetail, status_code=201)
def create_admin(data: AdminCreate, db: Session = Depends(get_db)):
    if db.scalar(select(Admin.admin_id).where(Admin.username == data.username)):
        raise HTTPException(status_code=409, detail="This username is already taken")
    admin = Admin(full_name=data.full_name, username=data.username, email=data.email,
                  password_hash=hash_secret(data.password))
    db.add(admin)
    db.commit()
    db.refresh(admin)
    return admin


@router.post("/{admin_id}/deactivate", response_model=AdminDetail)
def deactivate_admin(admin_id: int, db: Session = Depends(get_db)):
    """The last active admin can't be deactivated, or nobody could log in."""
    admin = _find(db, admin_id)
    if admin.account_status == "ACTIVE":
        active = db.scalar(select(func.count()).select_from(Admin)
                           .where(Admin.account_status == "ACTIVE")
                           .with_for_update())
        if active <= 1:
            raise HTTPException(status_code=409, detail="You can't deactivate the last active admin")
        admin.account_status = "INACTIVE"
        db.commit()
    return admin


@router.post("/{admin_id}/reactivate", response_model=AdminDetail)
def reactivate_admin(admin_id: int, db: Session = Depends(get_db)):
    admin = _find(db, admin_id)
    admin.account_status = "ACTIVE"
    db.commit()
    return admin
