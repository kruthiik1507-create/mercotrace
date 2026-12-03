"""Profile Management: traders & staff accounts (CRUD)."""
from datetime import UTC, datetime
from typing import Literal

from fastapi import APIRouter, HTTPException, Query, Response, status
from sqlalchemy import func, or_, select, update
from sqlalchemy.exc import IntegrityError

from ..deps import AdminUser, Client, CurrentUser, SessionDep, log_activity
from ..events import hub
from ..models import Mandi, RefreshToken, User
from ..schemas import UserCreate, UserListOut, UserOut, UserUpdate
from ..security import hash_password

router = APIRouter(prefix="/api/users", tags=["profiles"])


def _integrity_message(e: IntegrityError) -> str:
    msg = str(e.orig)
    if "uq_users_username_lower" in msg:
        return "This username is already taken"
    if "uq_users_email_lower" in msg:
        return "This email is already used by another profile"
    return "This profile conflicts with an existing record"


async def _load_mandis(session, ids: list[int]) -> list[Mandi]:
    if not ids:
        return []
    found = (await session.execute(select(Mandi).where(Mandi.id.in_(ids)))).scalars().all()
    if len(found) != len(ids):
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_ENTITY, "One or more selected mandis do not exist")
    return list(found)


async def _active_admin_count(session, exclude_id: int | None = None) -> int:
    q = select(func.count()).select_from(User).where(User.role == "admin", User.is_active.is_(True))
    if exclude_id is not None:
        q = q.where(User.id != exclude_id)
    return (await session.execute(q)).scalar_one()


@router.get("", response_model=UserListOut, summary="List profiles with search and filters")
async def list_users(
    session: SessionDep,
    _: CurrentUser,
    search: str | None = Query(default=None, max_length=80),
    role: Literal["admin", "trader", "staff"] | None = None,
    status_: Literal["active", "inactive"] | None = Query(default=None, alias="status"),
    mandi_id: int | None = None,
    sort: Literal["name", "recent", "username"] = "name",
):
    q = select(User)
    if search:
        like = f"%{search.strip().lower()}%"
        q = q.where(
            or_(
                func.lower(User.full_name).like(like),
                func.lower(User.username).like(like),
                func.lower(func.coalesce(User.email, "")).like(like),
                func.coalesce(User.phone, "").like(like),
            )
        )
    if role:
        q = q.where(User.role == role)
    if status_:
        q = q.where(User.is_active.is_(status_ == "active"))
    if mandi_id:
        q = q.where(User.mandis.any(Mandi.id == mandi_id))
    q = q.order_by(
        {"name": func.lower(User.full_name), "username": User.username, "recent": User.created_at.desc()}[sort],
        User.id,
    )
    items = (await session.execute(q)).scalars().all()
    return UserListOut(items=[UserOut.model_validate(u) for u in items], total=len(items))


@router.get("/{user_id}", response_model=UserOut, summary="Profile details")
async def get_user(user_id: int, session: SessionDep, _: CurrentUser):
    user = await session.get(User, user_id)
    if not user:
        raise HTTPException(404, "Profile not found")
    return user


@router.post("", response_model=UserOut, status_code=201, summary="Create a profile (admin)")
async def create_user(body: UserCreate, session: SessionDep, admin: AdminUser, client: Client):
    user = User(
        username=body.username,
        full_name=body.full_name,
        email=body.email,
        phone=body.phone,
        role=body.role,
        is_active=body.is_active,
        password_hash=hash_password(body.password),
        version=1,
    )
    user.mandis = await _load_mandis(session, body.mandi_ids)
    session.add(user)
    try:
        await session.flush()
    except IntegrityError as e:
        await session.rollback()
        raise HTTPException(status.HTTP_409_CONFLICT, _integrity_message(e)) from None
    log_activity(session, user=admin, action="user.created", entity_type="user", entity_id=user.id,
                 summary=f"Profile {user.full_name} (@{user.username}) created", client=client)
    await session.commit()
    await session.refresh(user)
    await hub.publish("user.created", "user", user.id, version=user.version, origin=client.id, actor_id=admin.id)
    return user


@router.put("/{user_id}", response_model=UserOut, summary="Update a profile (admin, or yourself for basic details)")
async def update_user(user_id: int, body: UserUpdate, session: SessionDep, actor: CurrentUser, client: Client):
    user = (await session.execute(select(User).where(User.id == user_id).with_for_update())).scalar_one_or_none()
    if not user:
        raise HTTPException(404, "Profile not found")
    is_admin = actor.role == "admin"
    if not is_admin and actor.id != user.id:
        raise HTTPException(status.HTTP_403_FORBIDDEN, "You can only edit your own profile")
    if body.version != user.version:
        raise HTTPException(
            status.HTTP_409_CONFLICT,
            "This profile was changed by someone else. Your screen has been refreshed — please review and save again.",
        )

    new_mandi_ids = sorted(m.id for m in user.mandis)
    if is_admin:
        if user.role == "admin" and user.is_active and (body.role != "admin" or not body.is_active):
            if await _active_admin_count(session, exclude_id=user.id) == 0:
                raise HTTPException(status.HTTP_409_CONFLICT, "At least one active administrator is required")
        if actor.id == user.id and not body.is_active:
            raise HTTPException(status.HTTP_409_CONFLICT, "You cannot deactivate your own account")
        user.role = body.role
        user.is_active = body.is_active
        user.mandis = await _load_mandis(session, body.mandi_ids)
        new_mandi_ids = body.mandi_ids
        if body.password:
            user.password_hash = hash_password(body.password)
    else:
        # Non-admins may only change their own name, email and phone.
        if (
            body.role != user.role
            or body.is_active != user.is_active
            or body.mandi_ids != sorted(m.id for m in user.mandis)
            or body.password
        ):
            raise HTTPException(status.HTTP_403_FORBIDDEN, "Only administrators can change role, status, mandis or reset passwords")

    user.full_name = body.full_name
    user.email = body.email
    user.phone = body.phone
    user.version += 1
    deactivated = not user.is_active
    if deactivated or body.password:
        await session.execute(
            update(RefreshToken)
            .where(RefreshToken.user_id == user.id, RefreshToken.revoked_at.is_(None))
            .values(revoked_at=datetime.now(UTC))
        )
    try:
        await session.flush()
    except IntegrityError as e:
        await session.rollback()
        raise HTTPException(status.HTTP_409_CONFLICT, _integrity_message(e)) from None
    log_activity(session, user=actor, action="user.updated", entity_type="user", entity_id=user.id,
                 summary=f"Profile {user.full_name} updated", client=client)
    await session.commit()
    await session.refresh(user)
    await hub.update_access(user.id, user.role, set(new_mandi_ids))
    await hub.publish("user.updated", "user", user.id, version=user.version, origin=client.id, actor_id=actor.id)
    if deactivated:
        await hub.disconnect_user(user.id)
    return user


@router.delete("/{user_id}", status_code=204, summary="Delete a profile (admin)")
async def delete_user(user_id: int, session: SessionDep, admin: AdminUser, client: Client):
    user = await session.get(User, user_id)
    if not user:
        raise HTTPException(404, "Profile not found")
    if user.id == admin.id:
        raise HTTPException(status.HTTP_409_CONFLICT, "You cannot delete your own account")
    if user.role == "admin" and user.is_active and await _active_admin_count(session, exclude_id=user.id) == 0:
        raise HTTPException(status.HTTP_409_CONFLICT, "At least one active administrator is required")
    name = user.full_name
    await session.delete(user)
    log_activity(session, user=admin, action="user.deleted", entity_type="user", entity_id=user_id,
                 summary=f"Profile {name} deleted", client=client)
    await session.commit()
    await hub.publish("user.deleted", "user", user_id, origin=client.id, actor_id=admin.id)
    await hub.disconnect_user(user_id, reason="account deleted")
    return Response(status_code=204)
