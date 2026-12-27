# backend/app/database.py
# Opens the connection to MySQL. The rest of the backend uses get_db().

from sqlalchemy import URL, create_engine
from sqlalchemy.orm import DeclarativeBase, sessionmaker

from app import config

DATABASE_URL = URL.create(
    drivername="mysql+pymysql",
    username=config.DB_USER,
    password=config.DB_PASSWORD,
    host=config.DB_HOST,
    port=config.DB_PORT,
    database=config.DB_NAME,
    query={"charset": "utf8mb4"},
)

# pool_pre_ping checks that a connection is still alive before using it
engine = create_engine(DATABASE_URL, pool_pre_ping=True)
SessionLocal = sessionmaker(bind=engine, autoflush=False)


class Base(DeclarativeBase):
    """Every table model will be based on this class."""


def get_db():
    """Give one database session to a request, then close it."""
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
