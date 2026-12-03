from collections.abc import AsyncIterator

from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine
from sqlalchemy.orm import DeclarativeBase

from .config import get_settings


class Base(DeclarativeBase):
    pass


def _connect_args(url: str) -> dict:
    # Managed Postgres (Render, Neon, Supabase…) need SSL; asyncpg takes it via connect_args.
    if "sslmode=require" in url or "ssl=require" in url:
        return {"ssl": "require"}
    return {}


def _clean_url(url: str) -> str:
    # asyncpg does not understand ?sslmode=… query params; strip them (handled via connect_args)
    for p in ("?sslmode=require", "&sslmode=require", "?ssl=require", "&ssl=require"):
        url = url.replace(p, "")
    return url


_settings = get_settings()
engine = create_async_engine(
    _clean_url(_settings.database_url),
    pool_pre_ping=True,
    pool_size=5,
    max_overflow=10,
    connect_args=_connect_args(_settings.database_url),
)
SessionLocal = async_sessionmaker(engine, expire_on_commit=False, class_=AsyncSession)


async def get_session() -> AsyncIterator[AsyncSession]:
    async with SessionLocal() as session:
        yield session
