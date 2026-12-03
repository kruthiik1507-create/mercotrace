"""First-run bootstrap and optional demo data.

On startup: if the users table is empty and ADMIN_PASSWORD is set, an admin account and a
default mandi are created. Nothing happens on later starts.

Demo data (optional):  python -m app.seed --demo
"""
import asyncio
import logging
import sys

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from .config import get_settings
from .models import Commodity, DeductionRule, Mandi, RoundoffBand, User
from .security import hash_password

log = logging.getLogger("mercotrace.seed")


async def bootstrap(session: AsyncSession) -> None:
    s = get_settings()
    count = (await session.execute(select(func.count()).select_from(User))).scalar_one()
    if count:
        return
    if not s.admin_password:
        log.warning("No users exist and ADMIN_PASSWORD is not set – set it to create the first admin account.")
        return
    mandi = (await session.execute(select(Mandi).limit(1))).scalar_one_or_none()
    if mandi is None:
        mandi = Mandi(name=s.default_mandi_name)
        session.add(mandi)
    admin = User(
        username=s.admin_username.lower(),
        full_name=s.admin_full_name,
        role="admin",
        is_active=True,
        password_hash=hash_password(s.admin_password),
        version=1,
    )
    admin.mandis = [mandi]
    session.add(admin)
    await session.commit()
    log.info("Created first admin account '%s' and mandi '%s'", admin.username, mandi.name)


async def demo() -> None:
    from .db import SessionLocal

    async with SessionLocal() as session:
        mandi = (await session.execute(select(Mandi).order_by(Mandi.id).limit(1))).scalar_one_or_none()
        if mandi is None:
            return
        existing = {
            n.lower()
            for n in (await session.execute(select(Commodity.name).where(Commodity.mandi_id == mandi.id))).scalars()
        }
        samples = [
            Commodity(name="Chilli", commission_pct=0, user_fee_pct=0),
            Commodity(name="Potato", commission_pct=0, user_fee_pct=0),
            Commodity(
                name="Dry Chilli", rate_unit_kg=50, min_weight_kg=10, max_weight_kg=500,
                commission_pct=2, user_fee_pct=1, gst_enabled=True, hsn_code="0904", gst_rate_pct=5,
                bill_prefix="DC", deduction_enabled=True, roundoff_enabled=True,
                hamali_enabled=True, hamali_rate_per_bag=12,
            ),
        ]
        for c in samples:
            if c.name.lower() in existing:
                continue
            c.mandi_id = mandi.id
            c.version = 1
            c.deduction_rules = (
                [DeductionRule(position=0, min_kg=0, max_kg=50, deduct_kg=1),
                 DeductionRule(position=1, min_kg=50.01, max_kg=500, deduct_kg=2)]
                if c.deduction_enabled else []
            )
            c.roundoff_bands = (
                [RoundoffBand(position=0, from_decimal=0, to_decimal=0.5, target=0),
                 RoundoffBand(position=1, from_decimal=0.51, to_decimal=1, target=1)]
                if c.roundoff_enabled else []
            )
            session.add(c)
        trader = (await session.execute(select(User).where(User.username == "trader1"))).scalar_one_or_none()
        if trader is None:
            t = User(username="trader1", full_name="Ravi Kumar", phone="9876543210", role="trader",
                     password_hash=hash_password("Trader@123"), version=1)
            t.mandis = [mandi]
            session.add(t)
        await session.commit()
        print(f"Demo data added to mandi '{mandi.name}'. Demo trader login: trader1 / Trader@123")


if __name__ == "__main__":
    if "--demo" in sys.argv:
        asyncio.run(demo())
    else:
        print(__doc__)
