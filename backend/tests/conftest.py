"""Integration tests run against a real uvicorn server + a real PostgreSQL test database.

    TEST_DATABASE_URL=postgresql://postgres@localhost:5432/mercotrace_test pytest -q
"""
import os
import socket
import subprocess
import sys
import time
from pathlib import Path

import httpx
import pytest

BACKEND = Path(__file__).resolve().parent.parent
DB_URL = os.environ.get("TEST_DATABASE_URL", "postgresql://postgres@localhost:5432/mercotrace_test")
ADMIN_PW = "Admin@12345"


def _free_port() -> int:
    s = socket.socket()
    s.bind(("127.0.0.1", 0))
    port = s.getsockname()[1]
    s.close()
    return port


@pytest.fixture(scope="session")
def server():
    env = {
        **os.environ,
        "DATABASE_URL": DB_URL,
        "ENVIRONMENT": "test",
        "ADMIN_USERNAME": "admin",
        "ADMIN_PASSWORD": ADMIN_PW,
        "JWT_SECRET": "test-secret-test-secret-test-secret-123",
        "ACCESS_TOKEN_MINUTES": "15",
        "STATIC_DIR": "/nonexistent",
        "LOGIN_MAX_ATTEMPTS": "5",
    }
    subprocess.run([sys.executable, "-m", "alembic", "downgrade", "base"], cwd=BACKEND, env=env, check=True,
                   capture_output=True)
    subprocess.run([sys.executable, "-m", "alembic", "upgrade", "head"], cwd=BACKEND, env=env, check=True,
                   capture_output=True)
    port = _free_port()
    proc = subprocess.Popen(
        [sys.executable, "-m", "uvicorn", "app.main:app", "--port", str(port), "--log-level", "warning"],
        cwd=BACKEND, env=env,
    )
    base = f"http://127.0.0.1:{port}"
    for _ in range(100):
        try:
            if httpx.get(f"{base}/api/health").status_code == 200:
                break
        except httpx.HTTPError:
            pass
        time.sleep(0.1)
    else:
        proc.kill()
        raise RuntimeError("server did not start")
    yield base
    proc.terminate()
    proc.wait(5)


class Api:
    def __init__(self, base: str, token: str | None = None, client_id: str = "test", platform: str = "web"):
        self.base = base
        self.headers = {"X-Client-Id": client_id, "X-Client-Platform": platform}
        if token:
            self.headers["Authorization"] = f"Bearer {token}"
        self.http = httpx.Client(base_url=base, headers=self.headers, timeout=10)

    def __getattr__(self, name):
        return getattr(self.http, name)


def login(base: str, username: str, password: str, client: str = "android") -> dict:
    r = httpx.post(f"{base}/api/auth/login", json={"username": username, "password": password, "client": client})
    assert r.status_code == 200, r.text
    return r.json()


@pytest.fixture(scope="session")
def admin_login(server):
    return login(server, "admin", ADMIN_PW)


@pytest.fixture(scope="session")
def admin(server, admin_login):
    return Api(server, admin_login["access_token"], client_id="admin-web")


@pytest.fixture(scope="session")
def mandi_id(admin):
    return admin.get("/api/mandis").json()[0]["id"]


_counter = {"n": 0}


def unique(prefix: str) -> str:
    _counter["n"] += 1
    return f"{prefix}{int(time.time() * 1000) % 100000}{_counter['n']}"


@pytest.fixture
def make_user(admin, server, mandi_id):
    def _make(role="trader", mandis=True, password="Passw0rd!"):
        uname = unique(role)
        r = admin.post("/api/users", json={
            "username": uname, "password": password, "full_name": f"Test {role.title()}",
            "role": role, "mandi_ids": [mandi_id] if mandis else [],
        })
        assert r.status_code == 201, r.text
        tok = login(server, uname, password)
        return r.json(), Api(server, tok["access_token"], client_id=f"{uname}-android", platform="android"), tok
    return _make
