"""WebSocket endpoint: /ws?token=<access token>

Close codes
  4401  token missing/invalid/expired → client refreshes its token and reconnects
  4403  account disabled or deleted   → client logs out
Messages from server: {"type":"hello"}, {"type":"ping"}, or an event (see events.py)
Messages from client: "ping" → server answers {"type":"pong"}
"""
import asyncio
import json
import time

import jwt
from fastapi import APIRouter, WebSocket, WebSocketDisconnect

from ..db import SessionLocal
from ..events import Connection, hub
from ..models import User
from ..security import decode_access_token

router = APIRouter()
PING_EVERY = 25


@router.websocket("/ws")
async def websocket_endpoint(ws: WebSocket, token: str | None = None):
    await ws.accept()
    try:
        payload = decode_access_token(token or "")
    except jwt.PyJWTError:
        await ws.close(code=4401, reason="invalid or expired token")
        return
    async with SessionLocal() as session:
        user = await session.get(User, int(payload["sub"]))
        if user is None or not user.is_active:
            await ws.close(code=4403, reason="account disabled")
            return
        conn = Connection(ws=ws, user_id=user.id, role=user.role, mandi_ids={m.id for m in user.mandis})
    exp = float(payload["exp"])
    await hub.add(conn)

    async def heartbeat():
        while True:
            await asyncio.sleep(PING_EVERY)
            if time.time() >= exp:
                await ws.close(code=4401, reason="token expired")
                return
            await ws.send_text('{"type":"ping"}')

    hb = asyncio.create_task(heartbeat())
    try:
        await ws.send_text(json.dumps({"type": "hello", "user_id": conn.user_id}))
        while True:
            msg = await ws.receive_text()
            if msg == "ping" or msg == '{"type":"ping"}':
                await ws.send_text('{"type":"pong"}')
    except (WebSocketDisconnect, RuntimeError):
        pass
    finally:
        hb.cancel()
        await hub.remove(conn)
