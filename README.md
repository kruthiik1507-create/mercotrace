# Mercotrace – Smart Mandi Platform (website)

This is a working web app with four modules: **Login, Dashboard, Commodity Settings and Profiles**. It works on laptops and phones.

- **Website:** React + TypeScript + Tailwind (`web/`)
- **Server:** Python FastAPI + PostgreSQL (`backend/`)

The server also serves the website, so the finished project runs at **one URL**.

---

# Part A – Run it on your laptop with VS Code

## Step 1. Install the tools (one time)
| Tool | Download | Check it works (in a terminal) |
|---|---|---|
| VS Code | https://code.visualstudio.com | – |
| Python 3.11 or newer | https://www.python.org/downloads (Windows: tick **"Add python.exe to PATH"**) | `python --version` |
| Node.js 20 LTS or newer | https://nodejs.org | `node --version` |
| PostgreSQL 16 | https://www.postgresql.org/download (remember the password you set for user **postgres**) | `psql --version` |
| Git | https://git-scm.com | `git --version` |

## Step 2. Open the project
1. Unzip `mercotrace-website.zip`, for example to `Documents\mercotrace-website`.
2. In VS Code, choose **File → Open Folder…** and pick that folder.
3. Install the suggested extensions when VS Code asks (Python, Tailwind CSS).
4. Open a terminal with **Terminal → New Terminal**.

## Step 3. Create the database
In the VS Code terminal:
```bash
psql -U postgres -c "CREATE DATABASE mercotrace;"
```
(It asks for the postgres password from Step 1. You can also use **pgAdmin**: right-click Databases → Create → Database → `mercotrace`.)

## Step 4. Start the server (Terminal 1)
```bash
cd backend
python -m venv .venv
```
Turn on the virtual environment:
- **Windows (PowerShell):** `.venv\Scripts\Activate.ps1`
  (if you see a "running scripts is disabled" error, first run `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`)
- **Mac / Linux:** `source .venv/bin/activate`

Then:
```bash
pip install -r requirements-dev.txt
copy .env.example .env          # Mac/Linux: cp .env.example .env
```
Open `backend/.env` in VS Code and set:
```
DATABASE_URL=postgresql://postgres:YOUR_POSTGRES_PASSWORD@localhost:5432/mercotrace
ADMIN_PASSWORD=Admin@12345
SEED_DEMO=true
```
Create the tables and start the server:
```bash
alembic upgrade head
uvicorn app.main:app --reload --port 8000
```
Leave this terminal running. You should see `Uvicorn running on http://127.0.0.1:8000`.

## Step 5. Start the website (Terminal 2)
Click **+** in the terminal panel to open a second terminal, then run:
```bash
cd web
npm install
npm run dev
```
Open **http://localhost:5173** and sign in with:
- **admin / Admin@12345** (administrator, can do everything)
- **trader1 / Trader@123** (demo trader, created because `SEED_DEMO=true`)

## Step 6. Try it on your phone (same Wi-Fi)
`npm run dev` prints a **Network** address such as `http://192.168.1.5:5173`. Open that address on your phone.
(If it doesn't load, allow Node.js through the Windows firewall when asked.)

## Step 7. See live sync
Open the site in two browser windows, or on laptop and phone. Change a commodity in one window, and the other updates within a second without a refresh.

## Run the tests (optional)
```bash
psql -U postgres -c "CREATE DATABASE mercotrace_test;"
cd backend
# Windows PowerShell:
$env:TEST_DATABASE_URL="postgresql://postgres:YOUR_PASSWORD@localhost:5432/mercotrace_test"
# Mac/Linux:
export TEST_DATABASE_URL=postgresql://postgres:YOUR_PASSWORD@localhost:5432/mercotrace_test
pytest
```
You should see 59 tests pass.

---

# Part B – Put it online and get a URL to share (free, about 15 minutes)

## Step 1. Put the code on GitHub
1. Create a free account at https://github.com, then click **New repository**. Name it `mercotrace` and choose **Private** or Public.
2. In a VS Code terminal opened at the project folder (not `backend` or `web`), run:
```bash
git init
git add .
git commit -m "Mercotrace website"
git branch -M main
git remote add origin https://github.com/YOUR-USERNAME/mercotrace.git
git push -u origin main
```
(The `.gitignore` already keeps your `.env` password file and `node_modules` out of GitHub.)

## Step 2. Deploy on Render
1. Sign up at https://render.com, using **Sign in with GitHub**.
2. Click **New → Blueprint** and select your `mercotrace` repository.
3. Render reads `render.yaml` and shows two items: the database **mercotrace-db** and the website **mercotrace**.
4. It asks for **ADMIN_PASSWORD**. Type a strong password; this is your admin login on the live site.
5. Click **Apply**. The first build takes about 5–10 minutes.
6. Open the **mercotrace** service. At the top you'll see your URL, for example **https://mercotrace-ab12.onrender.com**. Share this URL.

Sign in on the live site with **admin** and the password from step 4. Because `SEED_DEMO` is `true`, the demo trader **trader1 / Trader@123** is also there. To turn the demo data off: in Render, open **mercotrace → Environment**, set `SEED_DEMO` to `false`, then delete the trader1 profile in the app.

**Every time you push new code to GitHub, Render redeploys automatically.**

### Good to know about the free plan
- The site **sleeps after 15 minutes** without visitors. The next visit takes about a minute to wake it up. Open it yourself a minute before you demo it.
- The **free database expires after 30 days**. Render's cheapest paid database plan keeps it permanently. Alternatively, you can create a free database at https://neon.tech and paste its connection string into Render as `DATABASE_URL`.

---

# What's inside
```
backend/     FastAPI server: app/routers (auth, users, mandis, commodities, dashboard, ws), alembic migrations, tests
web/         React website: src/pages (Login, Dashboard, commodities/, profiles/), src/lib (api, realtime, calc)
docs/        API.md (all endpoints), openapi.json, schema.sql (database)
Dockerfile   builds website + server into one container (used by Render)
render.yaml  one-click Render setup (database + web service)
```
Full interactive API docs are available at `/api/docs` on any running copy.

### Accounts and permissions
- **Administrator:** manages profiles and mandis, and edits commodity settings.
- **Trader:** edits commodity settings of their own mandis.
- **Trader Staff:** views commodity settings (read-only).
- Everyone can edit their own name, email and phone, and change their password.
