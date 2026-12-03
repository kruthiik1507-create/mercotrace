"""Commodity Settings: per-mandi commodity configuration."""
from fastapi import APIRouter, HTTPException, Response, status
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError

from ..calc import calculate
from ..deps import Client, CurrentUser, SessionDep, ensure_can_edit_commodities, ensure_mandi_access, log_activity
from ..events import hub
from ..models import Commodity, DeductionRule, Mandi, RoundoffBand
from ..schemas import (
    CalculateIn,
    CommodityCreate,
    CommodityListOut,
    CommodityOut,
    CommodityStats,
    CommodityUpdate,
)

router = APIRouter(prefix="/api/commodities", tags=["commodity settings"])


def _integrity_message(e: IntegrityError) -> str:
    msg = str(e.orig)
    if "uq_commodity_mandi_name" in msg:
        return "A commodity with this name already exists in this mandi"
    if "uq_commodity_mandi_prefix" in msg:
        return "This bill prefix is already used by another commodity in this mandi"
    return "This commodity conflicts with an existing record"


async def _get(session, commodity_id: int, user, lock: bool = False) -> Commodity:
    q = select(Commodity).where(Commodity.id == commodity_id)
    if lock:
        q = q.with_for_update()
    c = (await session.execute(q)).scalar_one_or_none()
    if not c:
        raise HTTPException(404, "Commodity not found")
    ensure_mandi_access(user, c.mandi_id)
    return c


def stats_of(items: list[Commodity]) -> CommodityStats:
    return CommodityStats(
        commodities=len(items),
        with_hsn=sum(1 for c in items if c.hsn_code),
        deduction_enabled=sum(1 for c in items if c.deduction_enabled),
        hamali_enabled=sum(1 for c in items if c.hamali_enabled),
    )


@router.get("", response_model=CommodityListOut, summary="Commodities of a mandi, with summary counts")
async def list_commodities(mandi_id: int, session: SessionDep, user: CurrentUser):
    ensure_mandi_access(user, mandi_id)
    items = (
        await session.execute(select(Commodity).where(Commodity.mandi_id == mandi_id).order_by(Commodity.created_at, Commodity.id))
    ).scalars().all()
    return CommodityListOut(items=[CommodityOut.of(c) for c in items], stats=stats_of(list(items)))


@router.get("/{commodity_id}", response_model=CommodityOut, summary="One commodity's settings")
async def get_commodity(commodity_id: int, session: SessionDep, user: CurrentUser):
    return CommodityOut.of(await _get(session, commodity_id, user))


@router.post("", response_model=CommodityOut, status_code=201, summary="Add a commodity to a mandi")
async def create_commodity(body: CommodityCreate, session: SessionDep, user: CurrentUser, client: Client):
    ensure_mandi_access(user, body.mandi_id)
    ensure_can_edit_commodities(user)
    if not await session.get(Mandi, body.mandi_id):
        raise HTTPException(404, "Mandi not found")
    c = Commodity(mandi_id=body.mandi_id, name=body.name, commission_pct=0, user_fee_pct=0, version=1, updated_by_id=user.id)
    c.deduction_rules = []
    c.roundoff_bands = []
    session.add(c)
    try:
        await session.flush()
    except IntegrityError as e:
        await session.rollback()
        raise HTTPException(status.HTTP_409_CONFLICT, _integrity_message(e)) from None
    log_activity(session, user=user, action="commodity.created", entity_type="commodity", entity_id=c.id,
                 summary=f"Commodity {c.name} added", mandi_id=c.mandi_id, client=client)
    await session.commit()
    await session.refresh(c)
    await hub.publish("commodity.created", "commodity", c.id, mandi_id=c.mandi_id, version=c.version,
                      origin=client.id, actor_id=user.id)
    return CommodityOut.of(c)


@router.put("/{commodity_id}", response_model=CommodityOut, summary="Save all settings of a commodity")
async def update_commodity(commodity_id: int, body: CommodityUpdate, session: SessionDep, user: CurrentUser, client: Client):
    ensure_can_edit_commodities(user)
    c = await _get(session, commodity_id, user, lock=True)
    if body.version != c.version:
        raise HTTPException(
            status.HTTP_409_CONFLICT,
            "These settings were changed on another device. The latest values have been loaded — please review and save again.",
        )
    for k, v in body.decimals().items():
        setattr(c, k, v)
    c.deduction_rules = [
        DeductionRule(position=i, min_kg=r.min_kg, max_kg=r.max_kg, deduct_kg=r.deduct_kg)
        for i, r in enumerate(body.deduction_rules)
    ]
    c.roundoff_bands = [
        RoundoffBand(position=i, from_decimal=b.from_decimal, to_decimal=b.to_decimal, target=b.target)
        for i, b in enumerate(body.roundoff_bands)
    ]
    c.version += 1
    c.updated_by_id = user.id
    try:
        await session.flush()
    except IntegrityError as e:
        await session.rollback()
        raise HTTPException(status.HTTP_409_CONFLICT, _integrity_message(e)) from None
    log_activity(session, user=user, action="commodity.updated", entity_type="commodity", entity_id=c.id,
                 summary=f"Commodity {c.name} settings saved", mandi_id=c.mandi_id, client=client)
    await session.commit()
    session.expire(c)
    c = await _get(session, commodity_id, user)
    await hub.publish("commodity.updated", "commodity", c.id, mandi_id=c.mandi_id, version=c.version,
                      origin=client.id, actor_id=user.id)
    return CommodityOut.of(c)


@router.delete("/{commodity_id}", status_code=204, summary="Delete a commodity")
async def delete_commodity(commodity_id: int, session: SessionDep, user: CurrentUser, client: Client):
    ensure_can_edit_commodities(user)
    c = await _get(session, commodity_id, user)
    mandi_id, name = c.mandi_id, c.name
    await session.delete(c)
    log_activity(session, user=user, action="commodity.deleted", entity_type="commodity", entity_id=commodity_id,
                 summary=f"Commodity {name} deleted", mandi_id=mandi_id, client=client)
    await session.commit()
    await hub.publish("commodity.deleted", "commodity", commodity_id, mandi_id=mandi_id, origin=client.id, actor_id=user.id)
    return Response(status_code=204)


@router.post("/{commodity_id}/calculate", summary="Run the saved settings on a sample weight")
async def calculate_commodity(commodity_id: int, body: CalculateIn, session: SessionDep, user: CurrentUser):
    c = await _get(session, commodity_id, user)
    if c.rate_unit_kg is None:
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_ENTITY, "Set the rate per unit first")
    return calculate(c, body.weight_kg, body.rate, body.bags)

