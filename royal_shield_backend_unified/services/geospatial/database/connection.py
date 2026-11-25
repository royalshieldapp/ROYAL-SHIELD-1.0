"""
Database connection manager for Royal Shield Backend
Provides SQLAlchemy engine and session management
"""
from sqlalchemy import create_engine
from sqlalchemy.ext.declarative import declarative_base
from sqlalchemy.orm import sessionmaker, Session
from contextlib import contextmanager
from typing import Generator
import logging

from config.settings import settings

logger = logging.getLogger(__name__)

database_url = settings.database_url
engine_kwargs = {
    "pool_pre_ping": True,
    "echo": settings.is_development,
}

if database_url.startswith("sqlite"):
    engine_kwargs["connect_args"] = {"check_same_thread": False}
else:
    engine_kwargs.update(
        {
            "pool_size": 10,
            "max_overflow": 20,
        }
    )

from pathlib import Path
BACKEND_DIR = Path(__file__).resolve().parents[3]
FALLBACK_DB_PATH = BACKEND_DIR / "dev.db"

# SQLAlchemy engine
try:
    engine = create_engine(database_url, **engine_kwargs)
except (ImportError, ModuleNotFoundError) as err:
    logger.warning("Database driver for %s not available (%s). Falling back to SQLite.", database_url, err)
    database_url = f"sqlite:///{FALLBACK_DB_PATH.as_posix()}"
    engine_kwargs = {"connect_args": {"check_same_thread": False}, "pool_pre_ping": True}
    engine = create_engine(database_url, **engine_kwargs)

# Session factory
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)

# Base class for models
Base = declarative_base()


def get_db() -> Generator[Session, None, None]:
    """
    Dependency for FastAPI routes to get database session

    Usage:
        @app.get("/items")
        def read_items(db: Session = Depends(get_db)):
            items = db.query(Item).all()
            return items
    """
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


@contextmanager
def get_db_context() -> Generator[Session, None, None]:
    """
    Context manager for database sessions outside of FastAPI

    Usage:
        with get_db_context() as db:
            items = db.query(Item).all()
    """
    db = SessionLocal()
    try:
        yield db
        db.commit()
    except Exception as e:
        db.rollback()
        logger.error(f"Database error: {e}")
        raise
    finally:
        db.close()


def init_db():
    """Initialize database (create tables if not exist)"""
    global engine, SessionLocal
    from api.routes import billing as _billing_models  # noqa: F401
    from api.routes import threat_map as _threat_map_models  # noqa: F401
    from services.data_ingestion import storage as _forecast_storage  # noqa: F401
    from services.forecast import models as _forecast_models  # noqa: F401
    from services.loyalty import models as _loyalty_models  # noqa: F401
    logger.info("Initializing database at host: %s", settings.database_host)
    try:
        Base.metadata.create_all(bind=engine)
        logger.info("Database initialized successfully")
    except Exception as e:
        logger.warning("Primary database connection failed (%s). Falling back to SQLite dev.db at %s.", e, FALLBACK_DB_PATH)
        engine = create_engine(f"sqlite:///{FALLBACK_DB_PATH.as_posix()}", connect_args={"check_same_thread": False}, pool_pre_ping=True)
        SessionLocal.configure(bind=engine)
        Base.metadata.create_all(bind=engine)
        logger.info("SQLite fallback database initialized successfully")


def close_db():
    """Close database connection pool"""
    logger.info("Closing database connections...")
    engine.dispose()
    logger.info("Database connections closed")
