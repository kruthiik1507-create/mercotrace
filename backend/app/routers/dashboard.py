from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

from fastapi import APIRouter
from sqlalchemy import and_, func, or_, select

from ..config import get_settings
from ..deps import CurrentUser, SessionDep, ensure_mandi_access
from ..models import ActivityLog, Commodity, Mandi, User
from ..schemas import ActivityOut, DashboardOut, MandiOut, UserOut

router = APIRouter(prefix="/api/dashboard", tags=["dashboard"])
DAYS = 14


@router.get("", response_model=DashboardOut, summary="Dashboard summary for the selected mandi")
async def dashboard(session: SessionDep, user: CurrentUser, mandi_id: int | None = None):
    tz = ZoneInfo(get_settings().timezone)
    mandi = None
    if mandi_id is not None:
        ensure_mandi_access(user, mandi_id)
        mandi = await session.get(Mandi, mandi_id)

    # Activity visible here: events of this mandi + global events (profiles etc.)
    visible = ActivityLog.mandi_id.is_(None)
    if mandi_id is not None:
        visible = or_(visible, ActivityLog.mandi_id == mandi_id)

    commodities = []
    if mandi_id is not None:
        commodities = (await session.execute(select(Commodity).where(Commodity.mandi_id == mandi_id))).scalars().all()

    role_rows = (
        await session.execute(select(User.role, func.count()).group_by(User.role))
    ).all()
    roles = {r: n for r, n in role_rows}
    active_profiles = (
        await session.execute(select(func.count()).select_from(User).where(User.is_active.is_(True)))
    ).scalar_one()

    now_local = datetime.now(tz)
    start_local = (now_local - timedelta(days=DAYS - 1)).replace(hour=0, minute=0, second=0, microsecond=0)
    day_col = func.date(func.timezone(get_settings().timezone, ActivityLog.created_at))
    day_rows = (
        await session.execute(
            select(day_col, func.count())
            .where(and_(visible, ActivityLog.created_at >= start_local), ActivityLog.action != "auth.login")
            .group_by(day_col)
        )
    ).all()
    by_day = {d: n for d, n in day_rows}
    activity_by_day = []
    for i in range(DAYS):
        d = (start_local + timedelta(days=i)).date()
        activity_by_day.append({"date": d.isoformat(), "label": d.strftime("%d %b"), "count": by_day.get(d, 0)})

    today_start = now_local.replace(hour=0, minute=0, second=0, microsecond=0)
    changes_today = (
        await session.execute(
            select(func.count())
            .select_from(ActivityLog)
            .where(visible, ActivityLog.created_at >= today_start, ActivityLog.action != "auth.login")
        )
    ).scalar_one()

    recent = (
        await session.execute(select(ActivityLog).where(visible).order_by(ActivityLog.created_at.desc()).limit(8))
    ).scalars().all()

    return DashboardOut(
        user=UserOut.model_validate(user),
        mandi=MandiOut.model_validate(mandi) if mandi else None,
        totals={
            "commodities": len(commodities),
            "commodities_configured": sum(1 for c in commodities if c.rate_unit_kg is not None),
            "profiles": sum(roles.values()),
            "active_profiles": active_profiles,
            "changes_today": changes_today,
        },
        activity_by_day=activity_by_day,
        profiles_by_role=[{"role": r, "count": roles.get(r, 0)} for r in ("admin", "trader", "staff")],
        commodity_config=[
            {"key": "rate", "label": "Rate set", "count": sum(1 for c in commodities if c.rate_unit_kg is not None)},
            {"key": "gst", "label": "GST", "count": sum(1 for c in commodities if c.gst_enabled)},
            {"key": "deduction", "label": "Deduction", "count": sum(1 for c in commodities if c.deduction_enabled)},
            {"key": "roundoff", "label": "Round-off", "count": sum(1 for c in commodities if c.roundoff_enabled)},
            {"key": "hamali", "label": "Hamali", "count": sum(1 for c in commodities if c.hamali_enabled)},
        ],
        recent_activity=[
            ActivityOut(
                id=a.id,
                action=a.action,
                entity_type=a.entity_type,
                entity_id=a.entity_id,
                summary=a.summary,
                client=a.client,
                user_name=a.user.full_name if a.user else None,
                created_at=a.created_at,
            )
            for a in recent
        ],
    )
