import httpx

from .conftest import login, unique


def test_create_read_update_delete(admin, mandi_id, server):
    uname = unique("ravi")
    r = admin.post("/api/users", json={
        "username": uname, "password": "Secret123", "full_name": "  Ravi   Kumar ",
        "email": f"{uname}@example.com", "phone": "+91 98765-43210", "role": "trader", "mandi_ids": [mandi_id],
    })
    assert r.status_code == 201, r.text
    u = r.json()
    assert u["full_name"] == "Ravi Kumar" and u["phone"] == "9876543210" and u["version"] == 1
    assert [m["id"] for m in u["mandis"]] == [mandi_id]

    # read
    assert admin.get(f"/api/users/{u['id']}").json()["username"] == uname
    lst = admin.get("/api/users", params={"search": uname}).json()
    assert lst["total"] == 1 and lst["items"][0]["id"] == u["id"]
    assert all(x["role"] == "trader" for x in admin.get("/api/users", params={"role": "trader"}).json()["items"])

    # update
    body = {**{k: u[k] for k in ("full_name", "email", "phone", "role", "is_active")},
            "mandi_ids": [mandi_id], "version": u["version"], "full_name": "Ravi K"}
    r = admin.put(f"/api/users/{u['id']}", json=body)
    assert r.status_code == 200 and r.json()["full_name"] == "Ravi K" and r.json()["version"] == 2

    # stale version → conflict
    r = admin.put(f"/api/users/{u['id']}", json={**body, "full_name": "Stale"})
    assert r.status_code == 409

    # delete
    assert admin.delete(f"/api/users/{u['id']}").status_code == 204
    assert admin.get(f"/api/users/{u['id']}").status_code == 404


def test_validation_messages(admin):
    cases = [
        ({"username": "ab", "password": "Secret123", "full_name": "X Y"}, "Username"),
        ({"username": unique("u"), "password": "short", "full_name": "X Y"}, "Password"),
        ({"username": unique("u"), "password": "Secret123", "full_name": "X Y", "phone": "12345"}, "mobile"),
        ({"username": unique("u"), "password": "Secret123", "full_name": "X Y", "email": "nope"}, "email"),
        ({"username": unique("u"), "password": "Secret123", "full_name": "X Y", "role": "boss"}, "Role"),
    ]
    for body, needle in cases:
        r = admin.post("/api/users", json=body)
        assert r.status_code == 422, body
        assert needle.lower() in r.json()["detail"].lower(), r.json()


def test_duplicate_username_and_email(admin):
    uname = unique("dup")
    base = {"password": "Secret123", "full_name": "Dup User", "email": f"{uname}@x.com"}
    assert admin.post("/api/users", json={**base, "username": uname}).status_code == 201
    r = admin.post("/api/users", json={**base, "username": uname.upper(), "email": None})
    assert r.status_code == 409 and "username" in r.json()["detail"]
    r = admin.post("/api/users", json={**base, "username": unique("dup2"), "email": f"{uname.upper()}@X.com"})
    assert r.status_code == 409 and "email" in r.json()["detail"]


def test_unknown_mandi_rejected(admin):
    r = admin.post("/api/users", json={"username": unique("m"), "password": "Secret123", "full_name": "No Mandi",
                                        "mandi_ids": [999999]})
    assert r.status_code == 422


def test_non_admin_permissions(make_user, admin):
    me, api, _ = make_user("trader")
    other, _, _ = make_user("staff")
    assert api.get("/api/users").status_code == 200  # can view directory
    assert api.post("/api/users", json={"username": unique("x"), "password": "Secret123", "full_name": "X Y"}).status_code == 403
    assert api.delete(f"/api/users/{other['id']}").status_code == 403
    # can edit own basic info
    body = {"full_name": "Self Edited", "email": None, "phone": "9123456780", "role": me["role"],
            "is_active": True, "mandi_ids": [m["id"] for m in me["mandis"]], "version": me["version"]}
    r = api.put(f"/api/users/{me['id']}", json=body)
    assert r.status_code == 200 and r.json()["full_name"] == "Self Edited"
    # but not own role
    r = api.put(f"/api/users/{me['id']}", json={**body, "role": "admin", "version": r.json()["version"]})
    assert r.status_code == 403
    # and not someone else
    r = api.put(f"/api/users/{other['id']}", json={**body, "version": other["version"]})
    assert r.status_code == 403


def test_admin_cannot_delete_self_or_last_admin(admin, admin_login):
    me = admin_login["user"]
    assert admin.delete(f"/api/users/{me['id']}").status_code == 409
    body = {"full_name": me["full_name"], "email": me["email"], "phone": me["phone"], "role": "trader",
            "is_active": True, "mandi_ids": [m["id"] for m in me["mandis"]],
            "version": admin.get(f"/api/users/{me['id']}").json()["version"]}
    r = admin.put(f"/api/users/{me['id']}", json=body)
    assert r.status_code == 409 and "administrator" in r.json()["detail"]


def test_deactivated_user_is_locked_out(make_user, admin, server):
    user, api, tok = make_user("staff")
    body = {"full_name": user["full_name"], "email": None, "phone": None, "role": "staff", "is_active": False,
            "mandi_ids": [], "version": user["version"]}
    assert admin.put(f"/api/users/{user['id']}", json=body).status_code == 200
    assert api.get("/api/auth/me").status_code == 401
    assert httpx.post(f"{server}/api/auth/refresh", json={"refresh_token": tok["refresh_token"]}).status_code == 401
    r = httpx.post(f"{server}/api/auth/login", json={"username": user["username"], "password": "Passw0rd!"})
    assert r.status_code == 403


def test_admin_password_reset(make_user, admin, server):
    user, _, _ = make_user("staff")
    body = {"full_name": user["full_name"], "email": None, "phone": None, "role": "staff", "is_active": True,
            "mandi_ids": [m["id"] for m in user["mandis"]], "version": user["version"], "password": "Reset1234"}
    assert admin.put(f"/api/users/{user['id']}", json=body).status_code == 200
    assert login(server, user["username"], "Reset1234")["access_token"]
