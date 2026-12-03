"""Pydantic request/response schemas, including all business validation rules."""
from __future__ import annotations

import re
from datetime import datetime
from decimal import ROUND_HALF_UP, Decimal
from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, EmailStr, Field, field_validator, model_validator

Role = Literal["admin", "trader", "staff"]
GST_RATES = (0, 5, 12, 18, 28)
MAX_RULES = 20

USERNAME_RE = re.compile(r"^[a-zA-Z0-9._-]{3,40}$")
PHONE_RE = re.compile(r"^[6-9]\d{9}$")  # Indian 10-digit mobile number
HSN_RE = re.compile(r"^(\d{4}|\d{6}|\d{8})$")
PREFIX_RE = re.compile(r"^[A-Z0-9]{1,6}$")


def _q(v: float | Decimal | None, places: str) -> Decimal | None:
    if v is None:
        return None
    return Decimal(str(v)).quantize(Decimal(places), rounding=ROUND_HALF_UP)


def _f(v: Decimal | None) -> float | None:
    return None if v is None else float(v)


class ORM(BaseModel):
    model_config = ConfigDict(from_attributes=True)


# ───────────────────────────── Auth ─────────────────────────────
class LoginIn(BaseModel):
    username: str = Field(min_length=1, max_length=40)
    password: str = Field(min_length=1, max_length=128)
    client: Literal["web", "android"] = "web"


class RefreshIn(BaseModel):
    refresh_token: str | None = None  # Android sends it in the body; web uses the httpOnly cookie


class MandiOut(ORM):
    id: int
    name: str
    location: str | None


class UserOut(ORM):
    id: int
    username: str
    full_name: str
    email: str | None
    phone: str | None
    role: Role
    is_active: bool
    last_login_at: datetime | None
    created_at: datetime
    updated_at: datetime
    version: int
    mandis: list[MandiOut]


class TokenOut(BaseModel):
    access_token: str
    token_type: str = "bearer"
    expires_in: int
    refresh_token: str | None = None  # only returned to Android clients
    user: UserOut


class ChangePasswordIn(BaseModel):
    current_password: str = Field(min_length=1, max_length=128)
    new_password: str = Field(min_length=8, max_length=128)


# ───────────────────────────── Users / Profiles ─────────────────────────────
def _check_password_strength(p: str) -> str:
    if len(p) < 8 or not re.search(r"[A-Za-z]", p) or not re.search(r"\d", p):
        raise ValueError("Password must be at least 8 characters and contain letters and numbers")
    return p


class _UserFields(BaseModel):
    full_name: str = Field(min_length=2, max_length=120)
    email: EmailStr | None = None
    phone: str | None = None
    role: Role = "staff"
    is_active: bool = True
    mandi_ids: list[int] = Field(default_factory=list)

    @field_validator("full_name")
    @classmethod
    def _name(cls, v: str) -> str:
        v = " ".join(v.split())
        if len(v) < 2:
            raise ValueError("Full name must be at least 2 characters")
        return v

    @field_validator("email", mode="before")
    @classmethod
    def _email_blank(cls, v):
        return None if isinstance(v, str) and not v.strip() else v

    @field_validator("phone", mode="before")
    @classmethod
    def _phone(cls, v):
        if v is None or (isinstance(v, str) and not v.strip()):
            return None
        v = re.sub(r"[\s-]", "", str(v))
        if v.startswith("+91"):
            v = v[3:]
        if not PHONE_RE.match(v):
            raise ValueError("Enter a valid 10-digit mobile number")
        return v

    @field_validator("mandi_ids")
    @classmethod
    def _mandis(cls, v: list[int]) -> list[int]:
        return sorted(set(v))


class UserCreate(_UserFields):
    username: str
    password: str

    @field_validator("username")
    @classmethod
    def _username(cls, v: str) -> str:
        v = v.strip()
        if not USERNAME_RE.match(v):
            raise ValueError("Username must be 3–40 characters: letters, numbers, dot, dash or underscore")
        return v.lower()

    @field_validator("password")
    @classmethod
    def _pw(cls, v: str) -> str:
        return _check_password_strength(v)


class UserUpdate(_UserFields):
    version: int
    password: str | None = None  # admin password reset (optional)

    @field_validator("password", mode="before")
    @classmethod
    def _pw(cls, v):
        if v is None or v == "":
            return None
        return _check_password_strength(v)


class UserListOut(BaseModel):
    items: list[UserOut]
    total: int


# ───────────────────────────── Mandis ─────────────────────────────
class MandiIn(BaseModel):
    name: str = Field(min_length=2, max_length=80)
    location: str | None = Field(default=None, max_length=120)

    @field_validator("name")
    @classmethod
    def _n(cls, v: str) -> str:
        return " ".join(v.split())


# ───────────────────────────── Commodities ─────────────────────────────
Kg = Annotated[float, Field(ge=0, le=1_000_000)]


class DeductionRuleIO(BaseModel):
    min_kg: Kg
    max_kg: Kg
    deduct_kg: Annotated[float, Field(gt=0, le=10_000)]

    @model_validator(mode="after")
    def _check(self):
        if self.max_kg <= self.min_kg:
            raise ValueError("Max kg must be greater than Min kg")
        if self.deduct_kg >= self.max_kg:
            raise ValueError("Deduct kg must be less than Max kg")
        return self


class RoundoffBandIO(BaseModel):
    from_decimal: Annotated[float, Field(ge=0, le=1)]
    to_decimal: Annotated[float, Field(ge=0, le=1)]
    target: Annotated[float, Field(ge=0, le=1)]


class CommodityCreate(BaseModel):
    mandi_id: int
    name: str = Field(min_length=1, max_length=60)

    @field_validator("name")
    @classmethod
    def _n(cls, v: str) -> str:
        v = " ".join(v.split())
        if not v:
            raise ValueError("Commodity name is required")
        return v


def _hundredths(x: float) -> int:
    return int((Decimal(str(x)) * 100).to_integral_value(rounding=ROUND_HALF_UP))


class CommodityUpdate(BaseModel):
    """Full replacement of a commodity's settings (what the Save button sends)."""

    version: int
    name: str = Field(min_length=1, max_length=60)
    rate_unit_kg: Annotated[float, Field(gt=0, le=10_000)]
    min_weight_kg: Kg | None = None
    max_weight_kg: Kg | None = None
    commission_pct: Annotated[float, Field(ge=0, le=100)] = 0
    user_fee_pct: Annotated[float, Field(ge=0, le=100)] = 0
    gst_enabled: bool = False
    hsn_code: str | None = None
    gst_rate_pct: float | None = None
    bill_prefix: str | None = None
    deduction_enabled: bool = False
    roundoff_enabled: bool = False
    hamali_enabled: bool = False
    hamali_rate_per_bag: Annotated[float, Field(gt=0, le=100_000)] | None = None
    deduction_rules: list[DeductionRuleIO] = Field(default_factory=list, max_length=MAX_RULES)
    roundoff_bands: list[RoundoffBandIO] = Field(default_factory=list, max_length=MAX_RULES)

    @field_validator("name")
    @classmethod
    def _n(cls, v: str) -> str:
        v = " ".join(v.split())
        if not v:
            raise ValueError("Commodity name is required")
        return v

    @field_validator("bill_prefix", "hsn_code", mode="before")
    @classmethod
    def _blank(cls, v):
        if v is None:
            return None
        v = str(v).strip()
        return v or None

    @field_validator("bill_prefix")
    @classmethod
    def _prefix(cls, v):
        if v is None:
            return None
        v = v.upper()
        if not PREFIX_RE.match(v):
            raise ValueError("Bill prefix must be 1–6 letters or digits (e.g. DC, PK)")
        return v

    @model_validator(mode="after")
    def _rules(self):
        if (
            self.min_weight_kg is not None
            and self.max_weight_kg is not None
            and self.min_weight_kg >= self.max_weight_kg
        ):
            raise ValueError("Max weight must be greater than min weight")

        if self.gst_enabled:
            if not self.hsn_code or not HSN_RE.match(self.hsn_code):
                raise ValueError("HSN code must be 4, 6 or 8 digits when GST is applicable")
            if self.gst_rate_pct is None or float(self.gst_rate_pct) not in GST_RATES:
                raise ValueError("Select a GST rate (0, 5, 12, 18 or 28%)")
        else:
            self.hsn_code = None
            self.gst_rate_pct = None

        if self.hamali_enabled:
            if self.hamali_rate_per_bag is None:
                raise ValueError("Hamali rate per bag is required when Hamali is enabled")
        else:
            self.hamali_rate_per_bag = None

        if self.deduction_enabled and not self.deduction_rules:
            raise ValueError("Add at least one deduction rule, or turn Deduction off")
        rules = sorted(self.deduction_rules, key=lambda r: r.min_kg)
        for a, b in zip(rules, rules[1:]):
            if b.min_kg <= a.max_kg:
                raise ValueError(
                    f"Deduction ranges overlap: {a.min_kg:g}–{a.max_kg:g} kg and {b.min_kg:g}–{b.max_kg:g} kg"
                )
        self.deduction_rules = rules

        if self.roundoff_enabled and not self.roundoff_bands:
            raise ValueError("Add round-off bands covering 0 to 1, or turn Round-off off")
        if self.roundoff_bands:
            bands = sorted(self.roundoff_bands, key=lambda b: b.from_decimal)
            for b in bands:
                for x in (b.from_decimal, b.to_decimal, b.target):
                    if abs(x * 100 - round(x * 100)) > 1e-9:
                        raise ValueError("Round-off values use steps of 0.01")
                if b.from_decimal > b.to_decimal:
                    raise ValueError(f"Band {b.from_decimal:g}–{b.to_decimal:g}: 'from' must not exceed 'to'")
            if _hundredths(bands[0].from_decimal) != 0:
                raise ValueError("Round-off bands must start at 0")
            if _hundredths(bands[-1].to_decimal) != 100:
                raise ValueError("Round-off bands must end at 1")
            for a, b in zip(bands, bands[1:]):
                if _hundredths(b.from_decimal) != _hundredths(a.to_decimal) + 1:
                    raise ValueError(
                        f"Round-off bands must have no gaps or overlaps: after {a.to_decimal:g} the next band "
                        f"must start at {(_hundredths(a.to_decimal) + 1) / 100:g}"
                    )
            self.roundoff_bands = bands
        return self

    # Helpers to convert to DB decimals
    def decimals(self) -> dict:
        return {
            "name": self.name,
            "rate_unit_kg": _q(self.rate_unit_kg, "0.001"),
            "min_weight_kg": _q(self.min_weight_kg, "0.001"),
            "max_weight_kg": _q(self.max_weight_kg, "0.001"),
            "commission_pct": _q(self.commission_pct, "0.01"),
            "user_fee_pct": _q(self.user_fee_pct, "0.01"),
            "gst_enabled": self.gst_enabled,
            "hsn_code": self.hsn_code,
            "gst_rate_pct": _q(self.gst_rate_pct, "0.01"),
            "bill_prefix": self.bill_prefix,
            "deduction_enabled": self.deduction_enabled,
            "roundoff_enabled": self.roundoff_enabled,
            "hamali_enabled": self.hamali_enabled,
            "hamali_rate_per_bag": _q(self.hamali_rate_per_bag, "0.01"),
        }


class CommodityOut(BaseModel):
    id: int
    mandi_id: int
    name: str
    rate_unit_kg: float | None
    min_weight_kg: float | None
    max_weight_kg: float | None
    commission_pct: float
    user_fee_pct: float
    gst_enabled: bool
    hsn_code: str | None
    gst_rate_pct: float | None
    bill_prefix: str | None
    deduction_enabled: bool
    roundoff_enabled: bool
    hamali_enabled: bool
    hamali_rate_per_bag: float | None
    deduction_rules: list[DeductionRuleIO]
    roundoff_bands: list[RoundoffBandIO]
    version: int
    created_at: datetime
    updated_at: datetime

    @classmethod
    def of(cls, c) -> "CommodityOut":
        return cls(
            id=c.id,
            mandi_id=c.mandi_id,
            name=c.name,
            rate_unit_kg=_f(c.rate_unit_kg),
            min_weight_kg=_f(c.min_weight_kg),
            max_weight_kg=_f(c.max_weight_kg),
            commission_pct=float(c.commission_pct),
            user_fee_pct=float(c.user_fee_pct),
            gst_enabled=c.gst_enabled,
            hsn_code=c.hsn_code,
            gst_rate_pct=_f(c.gst_rate_pct),
            bill_prefix=c.bill_prefix,
            deduction_enabled=c.deduction_enabled,
            roundoff_enabled=c.roundoff_enabled,
            hamali_enabled=c.hamali_enabled,
            hamali_rate_per_bag=_f(c.hamali_rate_per_bag),
            deduction_rules=[
                DeductionRuleIO.model_construct(min_kg=float(r.min_kg), max_kg=float(r.max_kg), deduct_kg=float(r.deduct_kg))
                for r in c.deduction_rules
            ],
            roundoff_bands=[
                RoundoffBandIO.model_construct(
                    from_decimal=float(b.from_decimal), to_decimal=float(b.to_decimal), target=float(b.target)
                )
                for b in c.roundoff_bands
            ],
            version=c.version,
            created_at=c.created_at,
            updated_at=c.updated_at,
        )


class CommodityStats(BaseModel):
    commodities: int
    with_hsn: int
    deduction_enabled: int
    hamali_enabled: int


class CommodityListOut(BaseModel):
    items: list[CommodityOut]
    stats: CommodityStats


class CalculateIn(BaseModel):
    weight_kg: Annotated[float, Field(gt=0, le=1_000_000)]
    rate: Annotated[float, Field(ge=0, le=10_000_000)]
    bags: Annotated[int, Field(ge=0, le=100_000)] = 0


# ───────────────────────────── Dashboard ─────────────────────────────
class ActivityOut(BaseModel):
    id: int
    action: str
    entity_type: str
    entity_id: int | None
    summary: str
    client: str | None
    user_name: str | None
    created_at: datetime


class DashboardOut(BaseModel):
    user: UserOut
    mandi: MandiOut | None
    totals: dict[str, int]
    activity_by_day: list[dict]
    profiles_by_role: list[dict]
    commodity_config: list[dict]
    recent_activity: list[ActivityOut]
