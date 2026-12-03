# Mercotrace API

The website and the Android app share the same base URL. The interactive docs, with every request and response schema, are at **`/api/docs`** (Swagger) and **`/api/redoc`**. The machine-readable spec is in `docs/openapi.json`.

## Conventions
- JSON in, JSON out. Times are ISO 8601 UTC. Weights are in kg, money in ₹, percentages run 0–100.
- `Authorization: Bearer <access_token>` on every endpoint except login, refresh, logout, health and meta.
- Optional headers on writes:
  - `X-Client-Id` is a unique id per browser tab or app install. It comes back as `origin` in realtime events.
  - `X-Client-Platform` is `web` or `android`. It is shown in the activity log.
- Errors return `{"detail": "Human readable message"}`. Validation errors (422) also include `errors: [{field, message}]`.

| Status | Meaning |
|---|---|
| 401 | Missing, invalid or expired token. Refresh the token and retry once. |
| 403 | Not allowed (role, mandi access, disabled account) |
| 404 | Not found |
| 409 | Conflict: duplicate name, username, email or prefix, **or a stale `version`** (someone else saved first) |
| 422 | Validation failed |
| 429 | Too many failed logins |

## Auth
| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/api/auth/login` | `{username, password, client: "web"\|"android"}` | Returns `{access_token, expires_in, refresh_token?, user}`. **web** gets the refresh token as an httpOnly cookie; **android** gets it in the body. |
| POST | `/api/auth/refresh` | `{refresh_token}` (android) or the cookie (web) | Rotates the pair. The old refresh token stops working. |
| POST | `/api/auth/logout` | `{refresh_token}` or the cookie | Revokes the refresh token → 204 |
| GET | `/api/auth/me` | – | The signed-in user |
| POST | `/api/auth/change-password` | `{current_password, new_password}` | Requires 8+ characters with letters and digits |

## Profiles (`/api/users`)
| Method | Path | Who | Notes |
|---|---|---|---|
| GET | `/api/users?search=&role=&status=active\|inactive&mandi_id=&sort=name\|recent\|username` | any user | `{items, total}` |
| GET | `/api/users/{id}` | any user | |
| POST | `/api/users` | admin | `{username, password, full_name, email?, phone?, role, is_active, mandi_ids[]}` |
| PUT | `/api/users/{id}` | admin, or self | Same fields plus **`version`** (required) and optional `password` (admin reset). A non-admin may only change their own name, email and phone. |
| DELETE | `/api/users/{id}` | admin | You can't delete yourself or the last active admin |

`role` is `admin` \| `trader` \| `staff`. `phone` is an Indian 10-digit mobile number (a `+91` prefix is accepted).

## Mandis
| GET | `/api/mandis` | The mandis you can access (admins: all) |
|---|---|---|
| POST | `/api/mandis` | Admin only. `{name, location?}` |

## Commodity Settings
| Method | Path | Who |
|---|---|---|
| GET | `/api/commodities?mandi_id=1` → `{items: Commodity[], stats: {commodities, with_hsn, deduction_enabled, hamali_enabled}}` | mandi members |
| GET | `/api/commodities/{id}` | mandi members |
| POST | `/api/commodities` `{mandi_id, name}` | admin, trader |
| PUT | `/api/commodities/{id}` (full settings, see below) | admin, trader |
| DELETE | `/api/commodities/{id}` | admin, trader |
| POST | `/api/commodities/{id}/calculate` `{weight_kg, rate, bags}` | mandi members |

PUT body (send the **whole** object; rules and bands are replaced):
```json
{
  "version": 3, "name": "Dry Chilli",
  "rate_unit_kg": 50, "min_weight_kg": 10, "max_weight_kg": 500,
  "commission_pct": 2, "user_fee_pct": 1,
  "gst_enabled": true, "hsn_code": "0904", "gst_rate_pct": 5,
  "bill_prefix": "DC",
  "deduction_enabled": true, "roundoff_enabled": true,
  "hamali_enabled": true, "hamali_rate_per_bag": 12,
  "deduction_rules": [{"min_kg": 0, "max_kg": 50, "deduct_kg": 1}, {"min_kg": 50.01, "max_kg": 500, "deduct_kg": 2}],
  "roundoff_bands": [{"from_decimal": 0, "to_decimal": 0.5, "target": 0}, {"from_decimal": 0.51, "to_decimal": 1, "target": 1}]
}
```
Validation rules:
- `rate_unit_kg` > 0 (required).
- min weight < max weight.
- Percentages are 0–100.
- When GST is on: HSN must be 4, 6 or 8 digits and the GST rate one of 0/5/12/18/28. Turning GST off clears both.
- Bill prefix: 1–6 letters or digits, uppercased, unique within the mandi.
- Hamali on → rate per bag > 0.
- Deduction on → at least one rule. For each rule: max > min, 0 < deduct < max, and no overlapping ranges.
- Round-off on → bands covering 0–1 in steps of 0.01 with no gaps or overlaps, and targets between 0 and 1.

Calculation (`app/calc.py`, mirrored in the website and the app):
1. Deduction: the matching rule subtracts its kg.
2. Round-off: the decimal part of the weight is replaced by the band's target.
3. Goods value = final weight ÷ rate unit × rate.
4. Commission, user fee and GST are percentages of the goods value. Hamali = bags × rate per bag.
5. A weight outside the min/max range sets `weight_outlier`.

## Dashboard
`GET /api/dashboard?mandi_id=1` returns `{user, mandi, totals{commodities, commodities_configured, profiles, active_profiles, changes_today}, activity_by_day[14], profiles_by_role[], commodity_config[], recent_activity[8]}`.

## Realtime: `GET /ws?token=<access_token>` (WebSocket)
Messages from the server:
- `{"type":"hello"}` when connected
- `{"type":"ping"}` every 25 s
- events:
```json
{"id":"8f2c…","type":"commodity.updated","entity":"commodity","entity_id":12,"mandi_id":3,
 "version":7,"origin":"web-1f3a…","actor_id":1,"ts":"2026-12-03T09:00:00+00:00"}
```
Event types: `commodity.created|updated|deleted`, `user.created|updated|deleted`, `mandi.created`.

Commodity events go only to users with access to that mandi. Send the text `ping` to get `{"type":"pong"}`.

Close codes: `4401` means the token is invalid or expired (refresh, then reconnect). `4403` means the account was disabled or deleted (sign out).

## System
- `GET /api/health` returns `{status, version, realtime_clients}` and checks the database.
- `GET /api/meta` returns `{name, version}`.
