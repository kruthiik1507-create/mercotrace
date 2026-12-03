import pytest

from .conftest import unique


def full_body(c: dict, **over) -> dict:
    body = {
        "version": c["version"], "name": c["name"], "rate_unit_kg": 50, "min_weight_kg": 10, "max_weight_kg": 500,
        "commission_pct": 2, "user_fee_pct": 1, "gst_enabled": True, "hsn_code": "0904", "gst_rate_pct": 5,
        "bill_prefix": "dc", "deduction_enabled": True, "roundoff_enabled": True, "hamali_enabled": True,
        "hamali_rate_per_bag": 12,
        "deduction_rules": [{"min_kg": 51, "max_kg": 500, "deduct_kg": 2}, {"min_kg": 0, "max_kg": 50, "deduct_kg": 1}],
        "roundoff_bands": [{"from_decimal": 0.51, "to_decimal": 1, "target": 1}, {"from_decimal": 0, "to_decimal": 0.5, "target": 0}],
    }
    body.update(over)
    return body


@pytest.fixture
def commodity(admin, mandi_id):
    r = admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("Chilli ")})
    assert r.status_code == 201, r.text
    return r.json()


def test_create_defaults(commodity):
    c = commodity
    assert c["rate_unit_kg"] is None and c["bill_prefix"] is None and c["version"] == 1
    assert c["deduction_rules"] == [] and c["roundoff_bands"] == []


def test_duplicate_name_case_insensitive(admin, mandi_id, commodity):
    r = admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": commodity["name"].upper()})
    assert r.status_code == 409


def test_full_save_and_reload(admin, commodity, mandi_id):
    r = admin.put(f"/api/commodities/{commodity['id']}", json=full_body(commodity, bill_prefix=unique("P")[-6:].upper()))
    assert r.status_code == 200, r.text
    c = r.json()
    assert c["version"] == 2 and c["rate_unit_kg"] == 50 and c["gst_rate_pct"] == 5
    # rules sorted by min, bands sorted by from
    assert [x["min_kg"] for x in c["deduction_rules"]] == [0, 51]
    assert [x["from_decimal"] for x in c["roundoff_bands"]] == [0, 0.51]
    again = admin.get(f"/api/commodities/{commodity['id']}").json()
    assert again == c
    lst = admin.get("/api/commodities", params={"mandi_id": mandi_id}).json()
    assert any(x["id"] == c["id"] for x in lst["items"])
    assert lst["stats"]["commodities"] == len(lst["items"])
    assert lst["stats"]["with_hsn"] >= 1 and lst["stats"]["deduction_enabled"] >= 1 and lst["stats"]["hamali_enabled"] >= 1


def test_prefix_uppercased_and_unique(admin, mandi_id):
    p = unique("Q")[-5:].upper()
    a = admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("A ")}).json()
    b = admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("B ")}).json()
    r = admin.put(f"/api/commodities/{a['id']}", json=full_body(a, bill_prefix=p.lower()))
    assert r.status_code == 200 and r.json()["bill_prefix"] == p
    r = admin.put(f"/api/commodities/{b['id']}", json=full_body(b, bill_prefix=p))
    assert r.status_code == 409 and "prefix" in r.json()["detail"]


def test_gst_off_clears_hsn_and_hamali_off_clears_rate(admin, commodity):
    r = admin.put(f"/api/commodities/{commodity['id']}",
                  json=full_body(commodity, gst_enabled=False, hamali_enabled=False, bill_prefix=None))
    c = r.json()
    assert c["hsn_code"] is None and c["gst_rate_pct"] is None and c["hamali_rate_per_bag"] is None


@pytest.mark.parametrize("over,needle", [
    ({"rate_unit_kg": 0}, "rate per unit"),
    ({"rate_unit_kg": None}, "rate per unit"),
    ({"min_weight_kg": 600}, "max weight must be greater"),
    ({"commission_pct": 101}, "commission"),
    ({"user_fee_pct": -1}, "user fee"),
    ({"hsn_code": "12"}, "hsn"),
    ({"gst_rate_pct": 7}, "gst rate"),
    ({"bill_prefix": "TOOLONG"}, "bill prefix"),
    ({"bill_prefix": "A-1"}, "bill prefix"),
    ({"hamali_rate_per_bag": None}, "hamali"),
    ({"deduction_rules": []}, "at least one deduction rule"),
    ({"deduction_rules": [{"min_kg": 0, "max_kg": 50, "deduct_kg": 1}, {"min_kg": 50, "max_kg": 90, "deduct_kg": 1}]}, "overlap"),
    ({"deduction_rules": [{"min_kg": 10, "max_kg": 5, "deduct_kg": 1}]}, "greater than min"),
    ({"deduction_rules": [{"min_kg": 0, "max_kg": 5, "deduct_kg": 6}]}, "less than max"),
    ({"roundoff_bands": []}, "0 to 1"),
    ({"roundoff_bands": [{"from_decimal": 0.1, "to_decimal": 1, "target": 1}]}, "start at 0"),
    ({"roundoff_bands": [{"from_decimal": 0, "to_decimal": 0.9, "target": 1}]}, "end at 1"),
    ({"roundoff_bands": [{"from_decimal": 0, "to_decimal": 0.5, "target": 0}, {"from_decimal": 0.6, "to_decimal": 1, "target": 1}]}, "no gaps"),
    ({"roundoff_bands": [{"from_decimal": 0, "to_decimal": 0.5, "target": 0}, {"from_decimal": 0.5, "to_decimal": 1, "target": 1}]}, "no gaps"),
    ({"roundoff_bands": [{"from_decimal": 0, "to_decimal": 1, "target": 1.5}]}, "round-off band #1"),
])
def test_validation(admin, commodity, over, needle):
    r = admin.put(f"/api/commodities/{commodity['id']}", json=full_body(commodity, **{"bill_prefix": None, **over}))
    assert r.status_code == 422, r.text
    assert needle in r.json()["detail"].lower(), r.json()


def test_disabled_sections_dont_require_rules(admin, commodity):
    r = admin.put(f"/api/commodities/{commodity['id']}", json=full_body(
        commodity, bill_prefix=None, deduction_enabled=False, roundoff_enabled=False, deduction_rules=[], roundoff_bands=[]))
    assert r.status_code == 200, r.text


def test_simultaneous_edit_conflict(admin, commodity):
    body = full_body(commodity, bill_prefix=None)
    assert admin.put(f"/api/commodities/{commodity['id']}", json=body).status_code == 200
    r = admin.put(f"/api/commodities/{commodity['id']}", json={**body, "commission_pct": 3})
    assert r.status_code == 409
    assert admin.get(f"/api/commodities/{commodity['id']}").json()["commission_pct"] == 2


def test_staff_read_only_and_mandi_isolation(make_user, admin, mandi_id, commodity):
    _, staff, _ = make_user("staff")
    assert staff.get("/api/commodities", params={"mandi_id": mandi_id}).status_code == 200
    assert staff.post("/api/commodities", json={"mandi_id": mandi_id, "name": unique("S ")}).status_code == 403
    assert staff.put(f"/api/commodities/{commodity['id']}", json=full_body(commodity)).status_code == 403
    assert staff.delete(f"/api/commodities/{commodity['id']}").status_code == 403

    _, outsider, _ = make_user("trader", mandis=False)
    assert outsider.get("/api/commodities", params={"mandi_id": mandi_id}).status_code == 403
    assert outsider.get(f"/api/commodities/{commodity['id']}").status_code == 403

    _, trader, _ = make_user("trader")
    assert trader.put(f"/api/commodities/{commodity['id']}", json=full_body(commodity, bill_prefix=None)).status_code == 200


def test_per_mandi_lists(admin, mandi_id):
    m2 = admin.post("/api/mandis", json={"name": unique("Second Mandi ")}).json()
    name = unique("Onion ")
    assert admin.post("/api/commodities", json={"mandi_id": m2["id"], "name": name}).status_code == 201
    # the same name is allowed in another mandi
    assert admin.post("/api/commodities", json={"mandi_id": mandi_id, "name": name}).status_code == 201
    names2 = [c["name"] for c in admin.get("/api/commodities", params={"mandi_id": m2["id"]}).json()["items"]]
    assert names2 == [name]


def test_delete(admin, commodity):
    assert admin.delete(f"/api/commodities/{commodity['id']}").status_code == 204
    assert admin.get(f"/api/commodities/{commodity['id']}").status_code == 404


def test_calculate_endpoint(admin, commodity):
    admin.put(f"/api/commodities/{commodity['id']}", json=full_body(commodity, bill_prefix=None))
    r = admin.post(f"/api/commodities/{commodity['id']}/calculate", json={"weight_kg": 36.38, "rate": 1000, "bags": 2})
    d = r.json()
    # 36.38 − 1 (rule 0–50) = 35.38 → decimal .38 → band 0–0.5 → target 0 → 35 kg
    assert d["net_weight_kg"] == 35.38 and d["final_weight_kg"] == 35.0
    assert d["goods_value"] == 700.0      # 35 / 50 × 1000
    assert d["commission"] == 14.0 and d["user_fee"] == 7.0 and d["gst"] == 35.0 and d["hamali"] == 24.0
    assert d["weight_outlier"] is False
    d2 = admin.post(f"/api/commodities/{commodity['id']}/calculate", json={"weight_kg": 5, "rate": 100}).json()
    assert d2["weight_outlier"] is True


def test_dashboard(admin, mandi_id):
    d = admin.get("/api/dashboard", params={"mandi_id": mandi_id}).json()
    assert d["user"]["username"] == "admin"
    assert d["totals"]["commodities"] >= 1 and d["totals"]["profiles"] >= 1
    assert len(d["activity_by_day"]) == 14 and sum(x["count"] for x in d["activity_by_day"]) >= 1
    assert d["recent_activity"] and d["recent_activity"][0]["summary"]
