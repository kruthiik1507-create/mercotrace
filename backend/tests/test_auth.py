import httpx

from .conftest import ADMIN_PW, login


def test_health(server):
    r = httpx.get(f"{server}/api/health")
    assert r.json()["status"] == "ok"


def test_login_success_returns_tokens_and_user(server):
    data = login(server, "admin", ADMIN_PW, client="android")
    assert data["access_token"] and data["refresh_token"]
    assert data["user"]["username"] == "admin" and data["user"]["role"] == "admin"
    assert "password_hash" not in data["user"]


def test_login_is_case_insensitive_for_username(server):
    assert login(server, "ADMIN", ADMIN_PW)["user"]["username"] == "admin"


def test_web_login_uses_httponly_cookie_not_body(server):
    r = httpx.post(f"{server}/api/auth/login", json={"username": "admin", "password": ADMIN_PW, "client": "web"})
    assert r.status_code == 200
    assert r.json()["refresh_token"] is None
    cookie = r.headers["set-cookie"]
    assert "mt_refresh=" in cookie and "HttpOnly" in cookie and "Path=/api/auth" in cookie
    # cookie-based refresh
    with httpx.Client(base_url=server) as c:
        c.cookies.set("mt_refresh", r.cookies["mt_refresh"], path="/api/auth")
        r2 = c.post("/api/auth/refresh")
        assert r2.status_code == 200, r2.text
        assert r2.json()["access_token"]


def test_invalid_credentials(server):
    for u, p in (("admin", "wrong-password"), ("no-such-user", "whatever1")):
        r = httpx.post(f"{server}/api/auth/login", json={"username": u, "password": p})
        assert r.status_code == 401
        assert r.json()["detail"] == "Invalid username or password"


def test_empty_fields_rejected(server):
    r = httpx.post(f"{server}/api/auth/login", json={"username": "", "password": ""})
    assert r.status_code == 422


def test_login_throttling(server):
    for _ in range(5):
        assert httpx.post(f"{server}/api/auth/login", json={"username": "throttle-me", "password": "x"}).status_code == 401
    r = httpx.post(f"{server}/api/auth/login", json={"username": "throttle-me", "password": "x"})
    assert r.status_code == 429


def test_protected_endpoints_need_token(server):
    for path in ("/api/auth/me", "/api/users", "/api/dashboard", "/api/mandis"):
        assert httpx.get(f"{server}{path}").status_code == 401
    r = httpx.get(f"{server}/api/auth/me", headers={"Authorization": "Bearer not-a-token"})
    assert r.status_code == 401


def test_refresh_rotation_and_reuse(server):
    data = login(server, "admin", ADMIN_PW)
    rt = data["refresh_token"]
    r1 = httpx.post(f"{server}/api/auth/refresh", json={"refresh_token": rt})
    assert r1.status_code == 200
    new_rt = r1.json()["refresh_token"]
    assert new_rt and new_rt != rt
    # old token cannot be used again
    assert httpx.post(f"{server}/api/auth/refresh", json={"refresh_token": rt}).status_code == 401
    # new one works
    assert httpx.post(f"{server}/api/auth/refresh", json={"refresh_token": new_rt}).status_code == 200


def test_logout_revokes_refresh_token(server):
    data = login(server, "admin", ADMIN_PW)
    rt = data["refresh_token"]
    assert httpx.post(f"{server}/api/auth/logout", json={"refresh_token": rt}).status_code == 204
    assert httpx.post(f"{server}/api/auth/refresh", json={"refresh_token": rt}).status_code == 401


def test_change_password(server, make_user):
    user, api, _ = make_user("staff")
    r = api.post("/api/auth/change-password", json={"current_password": "bad", "new_password": "NewPass123"})
    assert r.status_code == 400
    r = api.post("/api/auth/change-password", json={"current_password": "Passw0rd!", "new_password": "short"})
    assert r.status_code == 422
    r = api.post("/api/auth/change-password", json={"current_password": "Passw0rd!", "new_password": "NewPass123"})
    assert r.status_code == 204
    assert login(server, user["username"], "NewPass123")["access_token"]
