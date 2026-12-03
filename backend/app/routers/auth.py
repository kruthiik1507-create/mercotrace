import time
from collections import defaultdict, deque
from datetime import UTC, datetime, timedelta

from fastapi import APIRouter, Cookie, HTTPException, Request, Response, status
from sqlalchemy import func, select, update

from ..config import get_settings
from ..deps import Client, CurrentUser, SessionDep, log_activity, unauthorized
from ..models import RefreshToken, User
from ..schemas import ChangePasswordIn, LoginIn, RefreshIn, TokenOut, UserOut
from ..security import (
    create_access_token,
    hash_password,
    hash_refresh_token,
    needs_rehash,
    new_refresh_token,
    verify_password,
)

router = APIRouter(prefix="/api/auth", tags=["auth"])
COOKIE = "mt_refresh"
REUSE_GRACE = timedelta(seconds=30)

_failed: dict[str, deque[float]] = defaultdict(deque)


def _throttle_key(request: Request, username: str) -> str:
    ip = request.client.host if request.client else "?"
    return f"{ip}|{username.lower()}"


def _check_throttle(key: str) -> None:
    s = get_settings()
    q = _failed[key]
    now = time.monotonic()
    while q and now - q[0] > s.login_window_seconds:
        q.popleft()
    if len(q) >= s.login_max_attempts:
        retry = int(s.login_window_seconds - (now - q[0])) + 1
        raise HTTPException(
            status.HTTP_429_TOO_MANY_REQUESTS,
            f"Too many failed attempts. Try again in {max(1, retry // 60)} minute(s).",
            headers={"Retry-After": str(retry)},
        )


def _set_cookie(response: Response, raw: str) -> None:
    s = get_settings()
    response.set_cookie(
        COOKIE,
        raw,
        max_age=s.refresh_token_days * 86400,
        httponly=True,
        secure=s.is_production,
        samesite="lax" if not s.cors_origin_list else "none",
        path="/api/auth",
    )


async def _issue(session, user: User, client: str, response: Response) -> TokenOut:
    raw, digest, expires = new_refresh_token()
    session.add(RefreshToken(user_id=user.id, token_hash=digest, expires_at=expires, client=client))
    access, expires_in = create_access_token(user.id, user.role)
    await session.commit()
    await session.refresh(user)
    out = TokenOut(access_token=access, expires_in=expires_in, user=UserOut.model_validate(user))
    if client == "android":
        out.refresh_token = raw
    else:
        _set_cookie(response, raw)
    return out


@router.post("/login", response_model=TokenOut, summary="Log in with username and password")
async def login(body: LoginIn, request: Request, response: Response, session: SessionDep, client: Client):
    key = _throttle_key(request, body.username)
    _check_throttle(key)
    user = (
        await session.execute(select(User).where(func.lower(User.username) == body.username.strip().lower()))
    ).scalar_one_or_none()
    if not verify_password(body.password, user.password_hash if user else None):
        _failed[key].append(time.monotonic())
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid username or password")
    if not user.is_active:
        raise HTTPException(status.HTTP_403_FORBIDDEN, "This account has been disabled. Contact your administrator.")
    _failed.pop(key, None)
    if needs_rehash(user.password_hash):
        user.password_hash = hash_password(body.password)
    user.last_login_at = datetime.now(UTC)
    client.platform = body.client
    log_activity(session, user=user, action="auth.login", entity_type="user", entity_id=user.id,
                 summary=f"{user.full_name} signed in", client=client)
    return await _issue(session, user, body.client, response)


@router.post("/refresh", response_model=TokenOut, summary="Exchange a refresh token for a new access token")
async def refresh(
    response: Response,
    session: SessionDep,
    body: RefreshIn | None = None,
    mt_refresh: str | None = Cookie(default=None),
):
    raw = (body.refresh_token if body else None) or mt_refresh
    if not raw:
        raise unauthorized("No refresh token")
    is_android = bool(body and body.refresh_token)
    tok = (
        await session.execute(
            select(RefreshToken).where(RefreshToken.token_hash == hash_refresh_token(raw)).with_for_update()
        )
    ).scalar_one_or_none()
    now = datetime.now(UTC)
    if tok is None:
        raise unauthorized("Invalid refresh token")
    if tok.revoked_at is not None:
        if now - tok.revoked_at > REUSE_GRACE:
            # A rotated token was replayed long after use: treat as theft, end every session of this user.
            await session.execute(
                update(RefreshToken)
                .where(RefreshToken.user_id == tok.user_id, RefreshToken.revoked_at.is_(None))
                .values(revoked_at=now)
            )
            await session.commit()
        raise unauthorized("Refresh token already used")
    if tok.expires_at <= now:
        raise unauthorized("Session expired, please log in again")
    user = await session.get(User, tok.user_id)
    if user is None or not user.is_active:
        raise unauthorized("Account is disabled")
    tok.revoked_at = now
    return await _issue(session, user, "android" if is_android else (tok.client or "web"), response)


@router.post("/logout", status_code=204, summary="Revoke the current refresh token")
async def logout(
    response: Response,
    session: SessionDep,
    body: RefreshIn | None = None,
    mt_refresh: str | None = Cookie(default=None),
):
    raw = (body.refresh_token if body else None) or mt_refresh
    if raw:
        await session.execute(
            update(RefreshToken)
            .where(RefreshToken.token_hash == hash_refresh_token(raw), RefreshToken.revoked_at.is_(None))
            .values(revoked_at=datetime.now(UTC))
        )
        await session.commit()
    response.delete_cookie(COOKIE, path="/api/auth")
    response.status_code = 204
    return response


@router.get("/me", response_model=UserOut, summary="The signed-in user")
async def me(user: CurrentUser):
    return user


@router.post("/change-password", status_code=204, summary="Change your own password")
async def change_password(body: ChangePasswordIn, user: CurrentUser, session: SessionDep, client: Client):
    if not verify_password(body.current_password, user.password_hash):
        raise HTTPException(status.HTTP_400_BAD_REQUEST, "Current password is incorrect")
    from ..schemas import _check_password_strength

    try:
        _check_password_strength(body.new_password)
    except ValueError as e:
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_ENTITY, str(e)) from None
    user.password_hash = hash_password(body.new_password)
    log_activity(session, user=user, action="user.password", entity_type="user", entity_id=user.id,
                 summary=f"{user.full_name} changed their password", client=client)
    await session.commit()
    return Response(status_code=204)
