"""Application settings, loaded from environment variables (or a .env file)."""
from functools import lru_cache

from pydantic import field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    app_name: str = "Mercotrace"
    app_version: str = "1.0.0"
    environment: str = "development"  # development | production | test
    timezone: str = "Asia/Kolkata"  # used for "today" and daily chart buckets

    # postgresql+asyncpg://user:pass@host:5432/db  (plain postgres:// URLs are normalised below)
    database_url: str = "postgresql+asyncpg://postgres:postgres@localhost:5432/mercotrace"

    jwt_secret: str = "CHANGE-ME-dev-only-secret-at-least-32-characters"
    jwt_algorithm: str = "HS256"
    access_token_minutes: int = 15
    refresh_token_days: int = 14

    # Comma-separated list of allowed browser origins (only needed if the website is hosted
    # on a different domain than the API). Same-origin deployments need nothing here.
    cors_origins: str = ""

    # First-run bootstrap admin (created only when the users table is empty)
    admin_username: str = "admin"
    admin_password: str = ""
    admin_full_name: str = "Administrator"
    default_mandi_name: str = "Main Mandi"
    # Add sample commodities + a demo trader (trader1 / Trader@123) on startup if they are missing
    seed_demo: bool = False

    # Login throttling
    login_max_attempts: int = 5
    login_window_seconds: int = 900

    # Path to the built website (web/dist). When present it is served at "/".
    static_dir: str = "../web/dist"

    @field_validator("database_url")
    @classmethod
    def _normalise_db_url(cls, v: str) -> str:
        # Render / Heroku / Railway give postgres:// or postgresql:// URLs.
        if v.startswith("postgres://"):
            v = "postgresql://" + v[len("postgres://"):]
        if v.startswith("postgresql://"):
            v = "postgresql+asyncpg://" + v[len("postgresql://"):]
        return v

    @property
    def is_production(self) -> bool:
        return self.environment == "production"

    @property
    def cors_origin_list(self) -> list[str]:
        return [o.strip() for o in self.cors_origins.split(",") if o.strip()]


@lru_cache
def get_settings() -> Settings:
    s = Settings()
    if s.is_production and (s.jwt_secret.startswith("CHANGE-ME") or len(s.jwt_secret) < 32):
        raise RuntimeError("JWT_SECRET must be set to a random value of at least 32 characters in production")
    return s
