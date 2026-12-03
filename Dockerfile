# One container serves the API, the WebSocket and the website on the same URL.
# ── 1. build the website ──
FROM node:22-alpine AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

# ── 2. API + built website ──
FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
WORKDIR /app/backend
COPY backend/requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY backend/ ./
COPY --from=web /web/dist /app/web/dist
RUN useradd -m appuser && chown -R appuser /app
USER appuser
ENV PORT=8000 STATIC_DIR=../web/dist
EXPOSE 8000
# Apply migrations, then start a single worker (realtime hub is in-process)
CMD ["sh", "-c", "alembic upgrade head && uvicorn app.main:app --host 0.0.0.0 --port ${PORT} --proxy-headers --forwarded-allow-ips='*'"]
