# backend/app/models/face.py
# Matches the "face_embeddings" table.

from datetime import datetime

from sqlalchemy import ForeignKey, LargeBinary, String, func
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base


class FaceEmbedding(Base):
    __tablename__ = "face_embeddings"

    embedding_id: Mapped[int] = mapped_column(primary_key=True)
    employee_id: Mapped[int] = mapped_column(ForeignKey("employees.employee_id"))
    sample_number: Mapped[int]
    embedding_data: Mapped[bytes] = mapped_column(LargeBinary)  # numbers stored as bytes
    model_version: Mapped[str] = mapped_column(String(50))
    created_at: Mapped[datetime] = mapped_column(server_default=func.now())
