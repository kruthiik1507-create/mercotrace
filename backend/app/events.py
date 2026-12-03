"""Real-time event hub.

Every successful write (after the DB commit) publishes a small event to all connected
WebSocket clients that are allowed to see it. Clients use events as "something changed"
notifications and re-fetch the affected data over REST, so the database stays the single
source of truth.

Event shape (JSON):
    {
      "id": "8f2c…",            # unique event id – clients drop ids they have already seen
      "type": "commodity.updated",
      "entity": "commodity",     # commodity | user | mandi
      "entity_id": 12,
      "mandi_id": 3,             # null for global events (users, mandis)
      "version": 7,              # row version after the write; null for deletes
      "origin": "web-1f3a…",     # X-Client-Id of the client that made the change
      "actor_id": 1,
      "ts": "2026-12-03T09:00:00+00:00"
    }

Note: the hub lives in process memory, so run the API as a single worker process
(the default in this project). See README "Scaling" for the multi-instance option.
"""
from __future__ import annotations

import asyncio
import json
import logging
import uuid
from dataclasses import dataclass, field
from datetime import UTC, datetime

from fastapi import WebSocket

log = logging.getLogger("mercotrace.events")


@dataclass(eq=False)
class Connection:
    ws: WebSocket
    user_id: int
    role: str
    mandi_ids: set[int] = field(default_factory=set)

    def can_see(self, mandi_id: int | None) -> bool:
        return mandi_id is None or self.role == "admin" or mandi_id in self.mandi_ids


class EventHub:
    def __init__(self) -> None:
        self._conns: set[Connection] = set()
        self._lock = asyncio.Lock()

    @property
    def connection_count(self) -> int:
        return len(self._conns)

    async def add(self, conn: Connection) -> None:
        async with self._lock:
            self._conns.add(conn)

    async def remove(self, conn: Connection) -> None:
        async with self._lock:
            self._conns.discard(conn)

    async def update_access(self, user_id: int, role: str, mandi_ids: set[int]) -> None:
        async with self._lock:
            for c in self._conns:
                if c.user_id == user_id:
                    c.role, c.mandi_ids = role, set(mandi_ids)

    async def disconnect_user(self, user_id: int, code: int = 4403, reason: str = "account disabled") -> None:
        async with self._lock:
            targets = [c for c in self._conns if c.user_id == user_id]
        for c in targets:
            try:
                await c.ws.close(code=code, reason=reason)
            except Exception:  # noqa: BLE001 – socket may already be gone
                pass
            await self.remove(c)

    async def publish(
        self,
        type_: str,
        entity: str,
        entity_id: int | None,
        *,
        mandi_id: int | None = None,
        version: int | None = None,
        origin: str | None = None,
        actor_id: int | None = None,
    ) -> dict:
        event = {
            "id": uuid.uuid4().hex,
            "type": type_,
            "entity": entity,
            "entity_id": entity_id,
            "mandi_id": mandi_id,
            "version": version,
            "origin": origin,
            "actor_id": actor_id,
            "ts": datetime.now(UTC).isoformat(),
        }
        payload = json.dumps(event)
        async with self._lock:
            targets = [c for c in self._conns if c.can_see(mandi_id)]
        dead: list[Connection] = []
        for c in targets:
            try:
                await asyncio.wait_for(c.ws.send_text(payload), timeout=5)
            except Exception:  # noqa: BLE001
                dead.append(c)
        for c in dead:
            await self.remove(c)
        log.debug("published %s to %d clients", type_, len(targets) - len(dead))
        return event


hub = EventHub()
