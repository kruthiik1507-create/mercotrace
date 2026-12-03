"""SQLAlchemy ORM models. The Alembic migration in alembic/versions mirrors these exactly."""
from datetime import datetime
from decimal import Decimal

from sqlalchemy import (
    Boolean,
    CheckConstraint,
    Column,
    DateTime,
    ForeignKey,
    Index,
    Integer,
    Numeric,
    String,
    Table,
    func,
    text,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship

from .db import Base

ROLES = ("admin", "trader", "staff")

user_mandis = Table(
    "user_mandis",
    Base.metadata,
    Column("user_id", ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
    Column("mandi_id", ForeignKey("mandis.id", ondelete="CASCADE"), primary_key=True),
)


class TimestampMixin:
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), server_default=func.now(), nullable=False)
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), server_default=func.now(), onupdate=func.now(), nullable=False
    )


class User(TimestampMixin, Base):
    __tablename__ = "users"
    __table_args__ = (
        CheckConstraint("role in ('admin','trader','staff')", name="ck_users_role"),
        Index("uq_users_username_lower", func.lower(text("username")), unique=True),
        Index("uq_users_email_lower", func.lower(text("email")), unique=True, postgresql_where=text("email IS NOT NULL")),
    )

    id: Mapped[int] = mapped_column(primary_key=True)
    username: Mapped[str] = mapped_column(String(40), nullable=False)
    full_name: Mapped[str] = mapped_column(String(120), nullable=False)
    email: Mapped[str | None] = mapped_column(String(254))
    phone: Mapped[str | None] = mapped_column(String(15))
    role: Mapped[str] = mapped_column(String(10), nullable=False, default="staff")
    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)
    password_hash: Mapped[str] = mapped_column(String(255), nullable=False)
    last_login_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    version: Mapped[int] = mapped_column(Integer, nullable=False, default=1)

    mandis: Mapped[list["Mandi"]] = relationship(secondary=user_mandis, lazy="selectin", order_by="Mandi.name")


class RefreshToken(Base):
    __tablename__ = "refresh_tokens"

    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    token_hash: Mapped[str] = mapped_column(String(64), nullable=False, unique=True)
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    revoked_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), server_default=func.now(), nullable=False)
    client: Mapped[str | None] = mapped_column(String(20))  # "web" | "android"


class Mandi(TimestampMixin, Base):
    __tablename__ = "mandis"
    __table_args__ = (Index("uq_mandis_name_lower", func.lower(text("name")), unique=True),)

    id: Mapped[int] = mapped_column(primary_key=True)
    name: Mapped[str] = mapped_column(String(80), nullable=False)
    location: Mapped[str | None] = mapped_column(String(120))


class Commodity(TimestampMixin, Base):
    __tablename__ = "commodities"
    __table_args__ = (
        Index("uq_commodity_mandi_name", "mandi_id", func.lower(text("name")), unique=True),
        Index(
            "uq_commodity_mandi_prefix",
            "mandi_id",
            "bill_prefix",
            unique=True,
            postgresql_where=text("bill_prefix IS NOT NULL"),
        ),
        CheckConstraint("rate_unit_kg IS NULL OR rate_unit_kg > 0", name="ck_commodity_rate_unit"),
        CheckConstraint("commission_pct >= 0 AND commission_pct <= 100", name="ck_commodity_commission"),
        CheckConstraint("user_fee_pct >= 0 AND user_fee_pct <= 100", name="ck_commodity_user_fee"),
    )

    id: Mapped[int] = mapped_column(primary_key=True)
    mandi_id: Mapped[int] = mapped_column(ForeignKey("mandis.id", ondelete="CASCADE"), nullable=False, index=True)
    name: Mapped[str] = mapped_column(String(60), nullable=False)

    rate_unit_kg: Mapped[Decimal | None] = mapped_column(Numeric(10, 3))
    min_weight_kg: Mapped[Decimal | None] = mapped_column(Numeric(12, 3))
    max_weight_kg: Mapped[Decimal | None] = mapped_column(Numeric(12, 3))
    commission_pct: Mapped[Decimal] = mapped_column(Numeric(5, 2), nullable=False, default=0)
    user_fee_pct: Mapped[Decimal] = mapped_column(Numeric(5, 2), nullable=False, default=0)

    gst_enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    hsn_code: Mapped[str | None] = mapped_column(String(8))
    gst_rate_pct: Mapped[Decimal | None] = mapped_column(Numeric(5, 2))

    bill_prefix: Mapped[str | None] = mapped_column(String(6))

    deduction_enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    roundoff_enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)

    hamali_enabled: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    hamali_rate_per_bag: Mapped[Decimal | None] = mapped_column(Numeric(10, 2))

    version: Mapped[int] = mapped_column(Integer, nullable=False, default=1)
    updated_by_id: Mapped[int | None] = mapped_column(ForeignKey("users.id", ondelete="SET NULL"))

    deduction_rules: Mapped[list["DeductionRule"]] = relationship(
        cascade="all, delete-orphan", lazy="selectin", order_by="DeductionRule.position"
    )
    roundoff_bands: Mapped[list["RoundoffBand"]] = relationship(
        cascade="all, delete-orphan", lazy="selectin", order_by="RoundoffBand.position"
    )


class DeductionRule(Base):
    __tablename__ = "commodity_deduction_rules"

    id: Mapped[int] = mapped_column(primary_key=True)
    commodity_id: Mapped[int] = mapped_column(ForeignKey("commodities.id", ondelete="CASCADE"), nullable=False, index=True)
    position: Mapped[int] = mapped_column(Integer, nullable=False)
    min_kg: Mapped[Decimal] = mapped_column(Numeric(12, 3), nullable=False)
    max_kg: Mapped[Decimal] = mapped_column(Numeric(12, 3), nullable=False)
    deduct_kg: Mapped[Decimal] = mapped_column(Numeric(10, 3), nullable=False)


class RoundoffBand(Base):
    __tablename__ = "commodity_roundoff_bands"

    id: Mapped[int] = mapped_column(primary_key=True)
    commodity_id: Mapped[int] = mapped_column(ForeignKey("commodities.id", ondelete="CASCADE"), nullable=False, index=True)
    position: Mapped[int] = mapped_column(Integer, nullable=False)
    from_decimal: Mapped[Decimal] = mapped_column(Numeric(4, 2), nullable=False)
    to_decimal: Mapped[Decimal] = mapped_column(Numeric(4, 2), nullable=False)
    target: Mapped[Decimal] = mapped_column(Numeric(4, 2), nullable=False)


class ActivityLog(Base):
    __tablename__ = "activity_log"

    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int | None] = mapped_column(ForeignKey("users.id", ondelete="SET NULL"), index=True)
    mandi_id: Mapped[int | None] = mapped_column(ForeignKey("mandis.id", ondelete="CASCADE"), index=True)
    action: Mapped[str] = mapped_column(String(40), nullable=False)  # e.g. commodity.updated
    entity_type: Mapped[str] = mapped_column(String(20), nullable=False)
    entity_id: Mapped[int | None] = mapped_column(Integer)
    summary: Mapped[str] = mapped_column(String(255), nullable=False)
    client: Mapped[str | None] = mapped_column(String(20))
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), server_default=func.now(), nullable=False, index=True
    )

    user: Mapped[User | None] = relationship(lazy="selectin")
