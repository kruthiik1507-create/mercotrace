import logging
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
from sqlalchemy import text

from .config import get_settings
from .db import SessionLocal, engine
from .events import hub
from .routers import auth, commodities, dashboard, mandis, users, ws
from .seed import bootstrap

settings = get_settings()
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("mercotrace")


@asynccontextmanager
async def lifespan(_: FastAPI):
    async with SessionLocal() as session:
        await bootstrap(session)
    if settings.seed_demo:
        from .seed import demo

        try:
            await demo()
        except Exception:  # noqa: BLE001 – never block startup on demo data
            log.exception("Demo data could not be added")
    yield
    await engine.dispose()


app = FastAPI(
    title=f"{settings.app_name} API",
    version=settings.app_version,
    description="REST + WebSocket API shared by the Mercotrace website and Android app.",
    lifespan=lifespan,
    docs_url="/api/docs",
    redoc_url="/api/redoc",
    openapi_url="/api/openapi.json",
)

if settings.cors_origin_list:
    app.add_middleware(
        CORSMiddleware,
        allow_origins=settings.cors_origin_list,
        allow_credentials=True,
        allow_methods=["GET", "POST", "PUT", "DELETE", "OPTIONS"],
        allow_headers=["Authorization", "Content-Type", "X-Client-Id", "X-Client-Platform"],
    )


@app.middleware("http")
async def security_headers(request: Request, call_next):
    response = await call_next(request)
    response.headers.setdefault("X-Content-Type-Options", "nosniff")
    response.headers.setdefault("X-Frame-Options", "DENY")
    response.headers.setdefault("Referrer-Policy", "same-origin")
    if request.url.path.startswith("/api/"):
        response.headers.setdefault("Cache-Control", "no-store")
    return response


FIELD_LABELS = {
    "rate_unit_kg": "Rate per unit (kg)",
    "min_weight_kg": "Min weight",
    "max_weight_kg": "Max weight",
    "commission_pct": "Commission %",
    "user_fee_pct": "User fee %",
    "hamali_rate_per_bag": "Hamali rate per bag",
    "bill_prefix": "Bill prefix",
    "hsn_code": "HSN code",
    "full_name": "Full name",
    "mandi_ids": "Mandis",
}


def _label(field: str) -> str:
    parts = field.split(".")
    if parts[0] in ("deduction_rules", "roundoff_bands") and len(parts) >= 2 and parts[1].isdigit():
        kind = "Deduction rule" if parts[0] == "deduction_rules" else "Round-off band"
        return f"{kind} #{int(parts[1]) + 1}"
    return FIELD_LABELS.get(parts[0], parts[0].replace("_", " ").capitalize())


def _clean(msg: str) -> str:
    return msg.removeprefix("Value error, ").removeprefix("Assertion failed, ")


@app.exception_handler(RequestValidationError)
async def validation_handler(_: Request, exc: RequestValidationError):
    errors = []
    for e in exc.errors():
        loc = [str(p) for p in e.get("loc", []) if p not in ("body", "query", "path")]
        errors.append({"field": ".".join(loc) or None, "message": _clean(e.get("msg", "Invalid value"))})
    first = errors[0] if errors else {"field": None, "message": "Invalid request"}
    detail = first["message"]
    if first["field"]:
        detail = f"{_label(first['field'])}: {detail}"
    return JSONResponse(status_code=422, content={"detail": detail, "errors": errors})


@app.get("/api/health", tags=["system"], summary="Liveness and database check")
async def health():
    async with engine.connect() as conn:
        await conn.execute(text("select 1"))
    return {"status": "ok", "version": settings.app_version, "realtime_clients": hub.connection_count}


@app.get("/api/meta", tags=["system"], summary="Public app info")
async def meta():
    return {"name": settings.app_name, "version": settings.app_version}


for r in (auth.router, users.router, mandis.router, commodities.router, dashboard.router, ws.router):
    app.include_router(r)


# ── Serve the built website (single-origin deployment) ──
_static = (Path(__file__).resolve().parent.parent / settings.static_dir).resolve()
if (_static / "index.html").exists():
    app.mount("/assets", StaticFiles(directory=_static / "assets"), name="assets")

    @app.get("/{full_path:path}", include_in_schema=False)
    async def spa(full_path: str):
        if full_path.startswith(("api/", "ws")):
            return JSONResponse({"detail": "Not found"}, status_code=404)
        candidate = (_static / full_path).resolve()
        if full_path and candidate.is_file() and _static in candidate.parents:
            return FileResponse(candidate)
        return FileResponse(_static / "index.html", headers={"Cache-Control": "no-cache"})

    log.info("Serving website from %s", _static)
