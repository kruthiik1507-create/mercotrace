from dataclasses import dataclass
from typing import Annotated

import jwt
from fastapi import Depends, Header, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.ext.asyncio import AsyncSession

from .db import get_session
from .models import ActivityLog, User
from .security import decode_access_token

bearer = HTTPBearer(auto_error=False)
SessionDep = Annotated[AsyncSession, Depends(get_session)]


def unauthorized(detail: str = "Not authenticated") -> HTTPException:
    return HTTPException(status.HTTP_401_UNAUTHORIZED, detail, headers={"WWW-Authenticate": "Bearer"})


async def get_current_user(
    session: SessionDep,
    creds: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)],
) -> User:
    if creds is None:
        raise unauthorized()
    try:
        payload = decode_access_token(creds.credentials)
    except jwt.ExpiredSignatureError:
        raise unauthorized("Session expired") from None
    except jwt.PyJWTError:
        raise unauthorized("Invalid token") from None
    user = await session.get(User, int(payload["sub"]))
    if user is None or not user.is_active:
        raise unauthorized("Account is disabled or no longer exists")
    return user


CurrentUser = Annotated[User, Depends(get_current_user)]


async def require_admin(user: CurrentUser) -> User:
    if user.role != "admin":
        raise HTTPException(status.HTTP_403_FORBIDDEN, "Only administrators can do this")
    return user


AdminUser = Annotated[User, Depends(require_admin)]


@dataclass
class ClientInfo:
    id: str | None
    platform: str | None


def client_info(
    x_client_id: Annotated[str | None, Header(max_length=64)] = None,
    x_client_platform: Annotated[str | None, Header(max_length=20)] = None,
) -> ClientInfo:
    plat = x_client_platform if x_client_platform in ("web", "android") else None
    return ClientInfo(id=x_client_id, platform=plat)


Client = Annotated[ClientInfo, Depends(client_info)]


def can_access_mandi(user: User, mandi_id: int) -> bool:
    return user.role == "admin" or any(m.id == mandi_id for m in user.mandis)


def ensure_mandi_access(user: User, mandi_id: int) -> None:
    if not can_access_mandi(user, mandi_id):
        raise HTTPException(status.HTTP_403_FORBIDDEN, "You do not have access to this mandi")


def ensure_can_edit_commodities(user: User) -> None:
    if user.role == "staff":
        raise HTTPException(status.HTTP_403_FORBIDDEN, "Staff accounts can view commodity settings but not change them")


def log_activity(
    session: AsyncSession,
    *,
    user: User | None,
    action: str,
    entity_type: str,
    entity_id: int | None,
    summary: str,
    mandi_id: int | None = None,
    client: ClientInfo | None = None,
) -> None:
    session.add(
        ActivityLog(
            user_id=user.id if user else None,
            mandi_id=mandi_id,
            action=action,
            entity_type=entity_type,
            entity_id=entity_id,
            summary=summary[:255],
            client=client.platform if client else None,
        )
    )
