# Hearth: handoff

Notes for picking up the work in a new session. Last updated 20 December 2026.

## What Hearth is

A personal, phone-first planner (PWA) for one user. The long-term idea is one place to run the day: meals, habits, reminders, later **payments** and a **connected calendar**. v1 has three sections plus a home screen:

| Screen | What it does |
| --- | --- |
| **Today** (`/`) | Today's lunch with its egg-day switch, today's habits to tick off, and overdue/today/next-7-day reminders. This is how in-app reminders reach the user. |
| **Meals** (`/meals`, `/meals/day/:date`, `/recipes`) | Weekly lunch plan, one main dish plus optional sides. Includes the suggestion engine and a recipe library with 43 starter dishes. |
| **Tracker** (`/tracker`) | Habits, either tick-off (Gym, Mon–Sat) or timed (Study, 60 min/day), with streaks and a 7-day grid. You can log past days. |
| **Notes** (`/notes`) | Quick notes and dated reminders (optional time), pinning, done state, and an **Add to Google Calendar** link. |
| **Settings** (`/settings`) | Lunch protein goal (25 g), no-repeat window (10 days), default egg weekdays. |

## Decisions the user made (keep these)

- **Diet:** vegetarian plus eggs. An **egg day** allows veg and egg dishes; a **veg day** (the default) allows only vegetarian dishes. Each date can be switched individually, and Settings has default egg weekdays.
- **Meals:** lunch only for now, because the user cooks it themselves. One main dish plus optional sides (omelette, boiled eggs, curd…) to reach protein goals. **Suggestions must not repeat dishes.**
- **Food taste:** likes almost everything **except bitter gourd (kakarakaya/karela). Never suggest or seed it.** Starter recipes lean Andhra/Telangana and South Indian.
- **Tracker:** each habit is either a checkbox or a timed activity, the user's choice per habit.
- **Reminders:** shown in the app (Today screen) plus a manual "Add to Google Calendar" link. The user doesn't check Google Calendar much, so its notifications do the alerting.
- **Hosting and storage (changed 20 Dec 2026):** self-hosted on the user's own Ubuntu server, reachable **only over Tailscale**. An ASP.NET Core API (.NET 10) with **EF Core and SQLite** stores the data and also serves the built app. It runs in **Docker** (one container, Compose; the user already had Docker on the server), with `tailscale serve` on the host. EF was chosen so a later move to PostgreSQL (or another SQL server) is a provider swap, not a rewrite. Supabase and Vercel were dropped before they were ever used.
- **No login screen:** single user, and Tailscale is the access layer. The API checks the `Tailscale-User-Login` header that `tailscale serve` adds against `Auth:AllowedLogins`. If the app is ever shared or exposed beyond the tailnet, add ASP.NET cookie auth or Identity instead.
- **Demo mode stays:** `VITE_DEMO=true` keeps data in the browser with no API, handy for UI work.
- **Repo layout:** `frontend/` (React) and `backend/` (.NET), plus `deploy/`.
- **Platform:** web app first, installed to the phone home screen as a PWA. A native wrapper (Capacitor) maybe later.
- **Name:** **Hearth**. The user may rename it, so the name lives only in `src/config/brand.ts`. Never hard-code the app name anywhere else.

## Stack

**Frontend (`frontend/`):** React 19, TypeScript 7, Vite 8, Tailwind CSS 4 (`@tailwindcss/vite`), React Router 8 (`createBrowserRouter`), TanStack Query 5, date-fns 4, `vite-plugin-pwa` 2 (icons generated from `public/favicon.svg`), Vitest 5, lucide-react icons. Fonts are bundled through Fontsource: Instrument Sans (UI) and Young Serif (dish names, headings). Built and tested with Node 24.

**Backend (`backend/`):** .NET 10, ASP.NET Core minimal API, EF Core 10 with the SQLite provider, xUnit with `WebApplicationFactory`. The `dotnet-ef` tool is pinned in `backend/dotnet-tools.json` (`dotnet tool restore`).

## Code map

```
frontend/src/
  config/brand.ts        app name/description (the only place the name lives)
  lib/
    types.ts             row types for every table; CATEGORY_LABELS
    db.ts                Table<T> interface: API implementation + localStorage (demo) implementation; isDemo
    queries.ts           useRows / useWrite (optimistic writes), useProfile, useBootstrap (first-run seeding)
    dates.ts             local 'yyyy-MM-dd' date helpers
    errors.ts            reportError -> red banner in AppShell
  data/                  starterRecipes.ts (43 dishes), starterActivities.ts (Gym, Study)
  components/            AppShell (bootstrap, bottom nav), ui.tsx (Button, Panel, Segmented…), EggDayToggle
  features/
    meals/               suggest.ts (pure suggestion rules), useMeals.ts, MealsPage, DayPage, RecipesPage, RecipeForm, ProteinMeter
    tracker/             streaks.ts (pure), useTracker.ts, ActivityRow (+ week grid), TrackerPage, ActivityForm
    notes/               group.ts (pure grouping), gcal.ts (calendar link), NoteRow, NotesPage, NoteForm
    today/TodayPage.tsx
    settings/SettingsPage.tsx
backend/
  Hearth.Api/
    Program.cs           DB provider, JSON, auth mode, migrations at startup, static files + SPA fallback
    Data/Entities.cs     one class per table, defaults matching what the app expects
    Data/HearthDb.cs     DbContext: unique keys, foreign keys, CHECK constraints, snake_case columns
    Data/Migrations/Sqlite/   EF migrations for SQLite
    Api/TableEndpoints.cs     the generic REST routes and the per-table specs (range, upsert key, delete clean-up)
    Api/RowPatcher.cs    applies only the JSON fields sent (PATCH and upsert)
    Api/Json.cs          snake_case wire format, "HH:mm" times
    Auth/TailscaleAuth.cs     Tailscale-User-Login header check
  Hearth.Api.Tests/      integration tests (each class gets its own SQLite file)
Dockerfile               multi-stage: Node builds the app, .NET SDK publishes the API, aspnet runtime runs both as non-root
compose.yaml             hearth service (port on 127.0.0.1 only, volume hearth-data) + backup job (profile "backup")
.env.example             HEARTH_TAILSCALE_LOGIN and optional port/backup settings; copy to .env (gitignored)
deploy/                  deploy.sh (build, start, health check, rollback), backup.Dockerfile + backup.sh, SERVER-SETUP.md
```

### How the main pieces work

- **API:** one generic set of routes per table, matching `Table<T>` in `db.ts`: `GET /api/{table}?from=&to=` (date range, dated tables only), `POST` an array to insert (server sets `id` as a UUIDv7 and `created_at`), `PATCH /api/{table}/{id}` with only the changed fields, `DELETE /api/{table}/{id}` (idempotent), `PUT /api/{table}` to upsert on the table's unique key. JSON is snake_case so the frontend types match the wire. Bad input and constraint violations come back as 400 problem details, which `db.ts` turns into the red error banner.
- **Database rules live in EF**, not in the frontend: unique keys, `activity_logs` cascade-deleted with their activity, `meal_plans.main_recipe_id` set to null when the recipe goes, and `side_recipe_ids` (a JSON list with no foreign key) cleaned up by the recipe delete route. Arrays are EF primitive collections: JSON text on SQLite, native arrays on PostgreSQL.
- **Data access:** the client fetches whole tables; the dated tables (`meal_plans`, `day_settings`, `activity_logs`) load a window from −180 to +120 days. `useWrite` updates the TanStack cache first, then writes, then refetches. Upserts use natural keys: `day_settings(date)`, `meal_plans(date, slot)`, `activity_logs(activity_id, date)`.
- **First run:** `useBootstrap` creates the `profiles` row and inserts starter recipes and habits only when those tables are empty.
- **Suggestions** (`suggest.ts`):
  - honours the day's diet filter
  - excludes mains planned within ±`no_repeat_days`, falling back to the least recently used dish
  - weights by status (favourite 3, regular 2, want to try 1.2)
  - multiplies by 0.15 when the dish's category matches the day before or after
  - adds at most two protein sides until the lunch reaches the protein goal; sides used within ±2 days are weighted ×0.25
  - `planDays` fills open days one after another, so picks within the same week don't repeat each other
- **Streaks** (`streaks.ts`): rest days are skipped, an unfinished today doesn't break the streak, a timed habit counts as complete when minutes ≥ target, and days before the habit's `created_at` show as rest.
- **Demo mode** keeps data in localStorage under the `planner:<table>` keys. The prefix is deliberately not the brand name, so a rename keeps the data.

## Status

**Done and verified (20 Dec 2026)**
- `frontend: npm test`: 19 Vitest tests pass. `npm run build` passes, including the type check and PWA generation.
- `backend: dotnet test`: 19 integration tests pass. They cover every route, partial PATCH, rejected input (unknown/read-only fields, nulls, wrong types, CHECK constraints), upsert keys, date ranges, both delete behaviours, `HH:mm` times and the Tailscale auth check.
- End to end with the built app served by the API in a browser: starter data seeded once, egg-day switch, suggest a dish, +15 study minutes twice (one row at 30), a timed reminder (`18:30` round-trips), a settings PATCH. No console errors.
- A self-contained `dotnet publish` run in Production mode: health OK, 401 without or with a wrong Tailscale login, 200 for the allowed one, and the app shell is served.
- Earlier (v1): every screen clicked through at 375×812 in demo mode.
- Code is on GitHub at `pavanmani/Hearth`, branch `master` (remote `origin`).

**Not done or not verified**
- Docker images built and tested on the dev machine with plain `docker run` using the same settings as `compose.yaml`: port published on 127.0.0.1 only (unreachable via the LAN IP), runs as uid 1654, 401/200 auth, data survives a restart, the backup job writes a checked `.db.gz` owned by the host user and leaves the database files owned by the app, and the README restore steps bring back the backed-up data.
- **Not yet installed on the server.** `compose.yaml` itself and `deploy/deploy.sh` haven't run anywhere: the dev machine has no Compose plugin. The first real run is the server setup.
- **To confirm on the server:** that `tailscale serve` replaces a `Tailscale-User-Login` header sent by the client. Test from another tailnet device: `curl -H 'Tailscale-User-Login: someone@else' https://<server>.ts.net/api/recipes` must still answer as the device's real user (or 401 for a non-allowed one).
- Not installed on a phone yet. No push notifications.
- The user mentioned an earlier chat about their meal preferences, but it wasn't in any Claude Code transcript (probably a claude.ai chat). If they paste it, update `frontend/src/data/starterRecipes.ts`.

## Next steps (in order)

1. **Install on the Ubuntu server:** follow [deploy/SERVER-SETUP.md](deploy/SERVER-SETUP.md) step by step (it includes the header check above, phone install, and the nightly backup cron). Set up an off-machine copy of `~/hearth/backups`.
2. **Features the user has asked about, roughly in priority order:**
   - **Payments tracker:** bills and payments due, paid/unpaid, recurring. A new entity + `TableSpec` + migration in the backend, a type in `lib/types.ts`, a `features/payments/` folder, a bottom-nav tab and a "due soon" block on Today.
   - **Calendar connection:** two-way Google Calendar sync. The .NET backend can do the Google OAuth flow and hold the tokens server-side.
   - Instagram recipe import (for now the reel link can be pasted into the recipe's link field).
   - Push notifications, breakfast/dinner slots (the `slot` column exists; widen its CHECK constraint), a native wrapper.
3. **If moving to PostgreSQL:** add `Npgsql.EntityFrameworkCore.PostgreSQL`, a `"Postgres"` case in `Program.cs`, and a separate migrations set (EF migrations are provider-specific); copy the data over once.

## Working on Linux

```bash
git clone https://github.com/pavanmani/Hearth.git hearth && cd hearth

# API (needs the .NET 10 SDK)
cd backend && dotnet tool restore && dotnet test
dotnet run --project Hearth.Api          # http://127.0.0.1:5080, hearth.db in Hearth.Api/

# App (needs Node 24, from frontend/.nvmrc)
cd ../frontend && nvm install && nvm use && npm ci
npm run dev                              # http://localhost:5173, proxies /api to :5080
npm test && npm run build
```

- Schema change: edit the entity/`HearthDb`, then from `backend/`: `dotnet ef migrations add <Name> --project Hearth.Api --output-dir Data/Migrations/Sqlite`. Migrations apply on startup.
- On this dev machine the SDK was installed with `dotnet-install.sh` into `~/.dotnet` (not on PATH by default: `export PATH=$HOME/.dotnet:$PATH`).
- `.gitattributes` forces LF line endings, so files look the same on Windows and Linux.
- `.claude/launch.json` defines `hearth-web` (Vite on 5173) and `hearth-api` (the API on 5080) for Claude's browser preview.

## Conventions

- Mobile first: build at 375 px wide and keep tap targets at least 44 px.
- Visual style: banana-leaf green `leaf #1f4d3a`, turmeric `#e8a317`, yolk tint `#fbefc9` for egg days, chili red `#b23f28` for overdue/errors, background `paper #f2f4ef`. Tokens are in `src/index.css` (`@theme`). Dish names and page titles use Young Serif. Lists use grouped white panels (`Panel`) with hairline rows. The egg-day switch is the one bold element.
- UI copy: plain, sentence case, buttons that say exactly what they do.
- Keep rule logic in pure, tested modules (`suggest.ts`, `streaks.ts`, `group.ts`, `gcal.ts`) and add tests there.
- New tables: an entity in `Data/Entities.cs`, a `DbSet` and its keys/constraints in `HearthDb`, a `TableSpec` in `TableEndpoints.MapTables`, an EF migration and API tests; then a type in `lib/types.ts` and an entry in `Tables` and `db`.
- Keep the EF model provider-neutral: no raw SQL beyond portable CHECK constraints, app-generated ids, no SQLite-only functions.
