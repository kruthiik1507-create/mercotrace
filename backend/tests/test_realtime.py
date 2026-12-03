"""WebSocket synchronisation: a change made by one client (e.g. the website) reaches every
other connected client (e.g. the Android app) that is allowed to see it."""
import json
import time

import jwt
import pytest
from websockets.exceptions import ConnectionClosed
from websockets.sync.client import connect

from .conftest import unique


def ws_url(base: str, token: str) -> str:
    return base.replace("http://", "ws://") + f"/ws?token={token}"


def recv_event(ws, type_: str, timeout: float = 5.0) -> dict:
    deadline = time.time() + timeout
    while time.time() < deadline:
        msg = json.loads(ws.recv(timeout=max(0.05, deadline - time.time())))
        if msg.get("type") == type_:
            return msg
    raise AssertionError(f"no {type_} event")


def assert_no_event(ws, type_: str, wait: float = 0.8) -> None:
    deadline = time.time() + wait
    while time.time() < deadline:
        try:
            msg = json.loads(ws.recv(timeout=max(0.05, deadline - time.time())))
        except TimeoutError:
            return
        assert msg.get("type") != type_, msg


def test_web_change_reaches_android(server, admin, admin_login, make_user, mandi_id):
    _, android_api, android_tok = make_user("trader")
    with connect(ws_url(server, android_tok["access_token"])) as android_ws, \
         connect(ws_url(server, admin_login["access_token"])) as web_ws:
        assert json.loads(android_ws.recv(timeout=3))["type"] == "hello"
        assert json.loads(web_ws.recv(timeout=3))["type"] == "hello"

        # Website creates and saves a commodity
        c = admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("Sync ")}).json()
        ev = recv_event(android_ws, "commodity.created")
        assert ev["entity_id"] == c["id"] and ev["mandi_id"] == mandi_id and ev["origin"] == "admin-web"

        r = admin.put(f"/api/commodities/{c['id']}", json={
            "version": c["version"], "name": c["name"], "rate_unit_kg": 90, "commission_pct": 1.5})
        assert r.status_code == 200, r.text
        ev = recv_event(android_ws, "commodity.updated")
        assert ev["version"] == 2
        # Android re-fetches and sees the new value
        assert android_api.get(f"/api/commodities/{c['id']}").json()["rate_unit_kg"] == 90

        # Reverse direction: Android creates a profile? (only admins can) → Android edits own profile
        me = android_api.get("/api/auth/me").json()
        body = {"full_name": "Edited On Android", "email": None, "phone": None, "role": me["role"],
                "is_active": True, "mandi_ids": [m["id"] for m in me["mandis"]], "version": me["version"]}
        assert android_api.put(f"/api/users/{me['id']}", json=body).status_code == 200
        ev = recv_event(web_ws, "user.updated")
        assert ev["entity_id"] == me["id"] and ev["origin"].endswith("-android")

        # Android (trader) changes a commodity → website gets it
        r = android_api.put(f"/api/commodities/{c['id']}", json={
            "version": 2, "name": c["name"], "rate_unit_kg": 45})
        assert r.status_code == 200
        ev = recv_event(web_ws, "commodity.updated")
        assert ev["version"] == 3 and ev["actor_id"] == me["id"]

        android_api.delete(f"/api/commodities/{c['id']}")
        assert recv_event(web_ws, "commodity.deleted")["entity_id"] == c["id"]


def test_profile_crud_events(server, admin, admin_login):
    with connect(ws_url(server, admin_login["access_token"])) as ws:
        recv_event(ws, "hello")
        u = admin.post("/api/users", json={"username": unique("ev"), "password": "Secret123", "full_name": "Ev User"}).json()
        assert recv_event(ws, "user.created")["entity_id"] == u["id"]
        admin.delete(f"/api/users/{u['id']}")
        assert recv_event(ws, "user.deleted")["entity_id"] == u["id"]


def test_events_are_scoped_to_mandi_access(server, admin, make_user, mandi_id):
    _, _, outsider_tok = make_user("trader", mandis=False)
    with connect(ws_url(server, outsider_tok["access_token"])) as ws:
        recv_event(ws, "hello")
        admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("Hidden ")})
        assert_no_event(ws, "commodity.created")


def test_each_event_has_unique_id(server, admin, admin_login, mandi_id):
    with connect(ws_url(server, admin_login["access_token"])) as ws:
        recv_event(ws, "hello")
        ids = set()
        for _ in range(3):
            admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("Uniq ")})
            ids.add(recv_event(ws, "commodity.created")["id"])
        assert len(ids) == 3


def test_invalid_or_expired_token_rejected(server):
    with connect(ws_url(server, "garbage")) as ws:
        with pytest.raises(ConnectionClosed) as e:
            ws.recv(timeout=3)
        assert e.value.rcvd.code == 4401
    expired = jwt.encode({"sub": "1", "type": "access", "exp": int(time.time()) - 10},
                         "test-secret-test-secret-test-secret-123", algorithm="HS256")
    with connect(ws_url(server, expired)) as ws:
        with pytest.raises(ConnectionClosed) as e:
            ws.recv(timeout=3)
        assert e.value.rcvd.code == 4401


def test_reconnect_after_disconnect(server, admin, admin_login, mandi_id):
    with connect(ws_url(server, admin_login["access_token"])) as ws:
        recv_event(ws, "hello")
    # change happens while offline; after reconnecting the client re-fetches and sees it
    c = admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("Offline ")}).json()
    with connect(ws_url(server, admin_login["access_token"])) as ws2:
        recv_event(ws2, "hello")
        ws2.send("ping")
        assert recv_event(ws2, "pong")
    names = [x["name"] for x in admin.get("/api/commodities", params={"mandi_id": mandi_id}).json()["items"]]
    assert c["name"] in names


def test_deactivated_user_socket_closed(server, admin, make_user):
    user, _, tok = make_user("staff")
    with connect(ws_url(server, tok["access_token"])) as ws:
        recv_event(ws, "hello")
        admin.put(f"/api/users/{user['id']}", json={
            "full_name": user["full_name"], "email": None, "phone": None, "role": "staff",
            "is_active": False, "mandi_ids": [], "version": user["version"]})
        with pytest.raises(ConnectionClosed) as e:
            while True:
                ws.recv(timeout=3)
        assert e.value.rcvd.code == 4403
