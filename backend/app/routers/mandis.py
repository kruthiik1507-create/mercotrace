from fastapi import APIRouter, HTTPException, status
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError

from ..deps import AdminUser, Client, CurrentUser, SessionDep, log_activity
from ..events import hub
from ..models import Mandi
from ..schemas import MandiIn, MandiOut

router = APIRouter(prefix="/api/mandis", tags=["mandis"])


@router.get("", response_model=list[MandiOut], summary="Mandis the signed-in user can access")
async def list_mandis(session: SessionDep, user: CurrentUser):
    if user.role == "admin":
        return (await session.execute(select(Mandi).order_by(func.lower(Mandi.name)))).scalars().all()
    return user.mandis


@router.post("", response_model=MandiOut, status_code=201, summary="Create a mandi (admin)")
async def create_mandi(body: MandiIn, session: SessionDep, admin: AdminUser, client: Client):
    m = Mandi(name=body.name, location=body.location)
    session.add(m)
    try:
        await session.flush()
    except IntegrityError:
        await session.rollback()
        raise HTTPException(status.HTTP_409_CONFLICT, "A mandi with this name already exists") from None
    log_activity(session, user=admin, action="mandi.created", entity_type="mandi", entity_id=m.id,
                 summary=f"Mandi {m.name} created", mandi_id=m.id, client=client)
    await session.commit()
    await hub.publish("mandi.created", "mandi", m.id, origin=client.id, actor_id=admin.id)
    return m
