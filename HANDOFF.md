# Hearth: handoff

Notes for picking up the work in a new session. Last updated 26 December 2026.

**There are now two apps.** The native Android app in `android/` is the one being worked on. Read [android/README.md](android/README.md) for what it does, how to build and release it, and how its code is arranged. The rest of this file is about the web app and its API, last changed on 20 December 2026.

## The Android app: decisions the user made (keep these)

- Kotlin, a real native app, with all data on the phone and no internet permission. Sync with the server and a sign-in come later: the tables are prepared for it, but don't build it yet.
- It started with fresh data. Work on it must not change the web app, the backend or the server.
- The user is learning mobile development, so keep the code simple and explain it.
- Its rules live in Kotlin on the phone. This is a deliberate exception to the server-first rule under Conventions.
- **Look:** green main colour and the existing logo; each page has its own colour from one family (Money is soft purple; no pink for Notes, no purple for Tracker); a white floating menu with icons only and Money in the middle; Bricolage Grotesque for titles and Figtree for text. Today leads with bills and reminders.
- **Goals:** Hearth suggests the monthly amount and the user confirms it. It never sets money aside by itself.
- **Widget:** amounts are hidden unless turned on in Settings.
- **Calendar:** it uses the calendar already on the phone, not a Google sign-in. Only reminders are copied to it, not bills.
- **Status:** version 0.4.0 is on the user's Galaxy S23 (26 December 2026).

## What Hearth is

A personal, phone-first planner (PWA) for one user. The long-term idea is one place to run the day: meals, habits, reminders, **money** (spending, bills, accounts, cards, loans, investments) and later a **connected calendar**. It has four sections plus a home screen:

| Screen | What it does |
| --- | --- |
| **Today** (`/`) | Today's lunch with its egg-day switch, today's habits to tick off, and overdue/today/next-7-day reminders. This is how in-app reminders reach the user. |
| **Meals** (`/meals`, `/meals/day/:date`, `/recipes`) | Weekly lunch plan, one main dish plus optional sides. Includes the suggestion engine and a recipe library with 43 starter dishes. |
| **Tracker** (`/tracker`) | Habits, either tick-off (Gym, Mon–Sat) or timed (Study, 60 min/day), with streaks and a 7-day grid. You can log past days. |
| **Money** (`/money/*`) | Overview (net worth, accounts, cards, attention list, month spend by category or tag, 6-month trend), Activity (entries with filters), Bills (recurring bills, income, SIPs, EMIs; pay, skip, confirm, undo), Accounts (bank, cash, wallet, card, loan; reconcile; card statement), Invest (holdings with hand-updated values), Categories. A floating + adds an entry. Needs the API: demo mode shows a notice. |
| **Notes** (`/notes`) | Quick notes and dated reminders (optional time), pinning, done state, and an **Add to Google Calendar** link. |
| **Settings** (`/settings`) | Lunch protein goal (25 g), no-repeat window (10 days), default egg weekdays, and the nightly money reminder (on/off, time, enable on this phone, test). |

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
- **Platform:** web app first, installed to the phone home screen as a PWA. The native Android app followed on 26 Dec 2026, as its own app and not a wrapper.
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
    push.ts              Web Push subscribe/unsubscribe on this device, push status, test
  data/                  starterRecipes.ts (43 dishes), starterActivities.ts (Gym, Study)
  components/            AppShell (bootstrap, bottom nav), Toast.tsx (toast with Undo), ui.tsx (Button, Panel, Segmented…), EggDayToggle
  features/
    meals/               suggest.ts (pure suggestion rules), useMeals.ts, MealsPage, DayPage, RecipesPage, RecipeForm, ProteinMeter
    tracker/             streaks.ts (pure), useTracker.ts, ActivityRow (+ week grid), TrackerPage, ActivityForm
    notes/               group.ts (pure grouping), gcal.ts (calendar link), NoteRow, NotesPage, NoteForm
    money/               thin client for /api/money: api.ts (fetchers + useMoneyQuery/useMoneyWrite), types.ts,
                         format.ts (rupee display/parse only), parts.tsx (MoneyNav, Sheet, inputs), one file per screen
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
    Money/               the money rules as pure static classes (Schedule, Ledger, Reports, Autopost, Validation,
                         Rupees/CalendarLink), MoneyClock (IST "today"), MoneyService (loads rows, applies the rules,
                         returns views), Contracts.cs (request/response records), MoneySeeder (starter categories)
    Api/MoneyEndpoints.cs     /api/money/* domain routes
    (OpenAPI)            spec at /api/openapi/v1.json, browsable reference (Scalar) at /api/docs/, both behind the login check
    Push/                WebPush.cs (RFC 8291 encryption + VAPID, no library), PushSender.cs, PushEndpoints.cs,
                         NightlyReminderService.cs (minute timer, sends once a night at the profile's time)
  Hearth.Api.Tests/      integration tests (each class gets its own SQLite file); Money/ has unit tests for the
                         pure rules plus API, push and RFC 8291 test-vector tests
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
- **Money is server-first** (see [docs/MONEY-PLAN.md](docs/MONEY-PLAN.md)): the money tables are not in the generic table routes. `/api/money/*` returns computed views (balances, statements, bill groups, reports), and the client only formats them. Amounts are integer paise. Card and loan balances are negative; forms and inputs use a positive "amount owed". Before every read, autopay items due today or earlier are posted as unconfirmed entries (idempotent on `recurring_id, due_date`). The nightly reminder runs the same autopost, then pushes the day's summary.
- **Push:** `public/push-sw.js` is pulled into the generated service worker with `workbox.importScripts`. It shows the notification and opens `/money` on tap. VAPID keys come from `.env` (`HEARTH_VAPID_*`); without them the Settings section says push isn't set up.
- **Demo mode** keeps data in localStorage under the `planner:<table>` keys. The prefix is deliberately not the brand name, so a rename keeps the data.

## Status

**Done and verified (20 Dec 2026)**
- `frontend: npm test`: 19 Vitest tests pass. `npm run build` passes, including the type check and PWA generation.
- `backend: dotnet test`: 19 integration tests pass. They cover every route, partial PATCH, rejected input (unknown/read-only fields, nulls, wrong types, CHECK constraints), upsert keys, date ranges, both delete behaviours, `HH:mm` times and the Tailscale auth check.
- End to end with the built app served by the API in a browser: starter data seeded once, egg-day switch, suggest a dish, +15 study minutes twice (one row at 30), a timed reminder (`18:30` round-trips), a settings PATCH. No console errors.
- A self-contained `dotnet publish` run in Production mode: health OK, 401 without or with a wrong Tailscale login, 200 for the allowed one, and the app shell is served.
- Earlier (v1): every screen clicked through at 375×812 in demo mode.
- Docker images tested on the dev machine with the same settings as `compose.yaml`: port on 127.0.0.1 only (unreachable via the LAN IP), runs as uid 1654, 401/200 auth, data survives a restart, the backup job and the README restore steps work.
- **Running in production (20 Dec 2026):** the user set it up on their Ubuntu server with Docker following `deploy/SERVER-SETUP.md`, and reports it working.
- Code is on GitHub at `pavanmani/Hearth`, branch `master` (remote `origin`). The branch has rules (pull requests, locked) that the user's account bypasses on push; ask before pushing straight to `master`.

**Money module (built 20 Dec 2026, on `master`; ask the user whether it is deployed)**
- `backend: dotnet test`: 70 tests pass (the 19 earlier ones, plus unit tests for schedule, ledger, reports, autopost and validation, Money API tests, push tests, and the RFC 8291 test vector).
- `frontend: npm test`: 24 pass. `npm run build` passes, and `dist/sw.js` imports `push-sw.js`.
- Manual pass at 375×812 against a local API: accounts with opening balances, a card spend, the card bill paid at its statement amount, salary autopost then confirm, pay then undo, a varying bill, loan and bank reconcile (loan interest goes to Fees › Loan interest), category drill-down and tags, the holding page, Today's Money block, Settings. No console errors.
- **Still to do:** generate the VAPID keys on the server (`deploy/SERVER-SETUP.md` step 12), deploy, then on the Android phone: install, enable, send a test, set the time a few minutes ahead and check it arrives once and opens Money, restart the container and check it doesn't send again.

**Not done or not verified**
- **Ask the user whether these setup checks were done** (steps 9 and 11 of `deploy/SERVER-SETUP.md`): the LAN-IP request failing, the fake `Tailscale-User-Login` header not getting through `tailscale serve`, the nightly backup cron, and an off-server copy of `~/hearth/backups`.
- The user mentioned an earlier chat about their meal preferences, but it wasn't in any Claude Code transcript (probably a claude.ai chat). If they paste it, update `frontend/src/data/starterRecipes.ts`.

## Next steps (in order)

These are for the web app. For the Android app, wait for the user's feedback on 0.4.0.

1. **Ship the Money module:** deploy with VAPID keys, and do the phone check above. The plan and the ways the build differs from it are in [docs/MONEY-PLAN.md](docs/MONEY-PLAN.md). **Wishlist and savings goals** are Phase 2 (sketched at the end of that plan), after Money ships.
2. **Other features the user has asked about, roughly in priority order:**
   - **Calendar connection:** two-way Google Calendar sync. The .NET backend can do the Google OAuth flow and hold the tokens server-side.
   - Instagram recipe import (for now the reel link can be pasted into the recipe's link field).
   - Push for note reminders (the push plumbing exists now), breakfast/dinner slots (the `slot` column exists; widen its CHECK constraint).
3. **Move Meals, Tracker and Notes logic to the API** (`suggest.ts`, `streaks.ts`, `group.ts` → C# with domain endpoints), following the Money module's server-first pattern, before the Android app syncs with the server.
4. **If moving to PostgreSQL:** add `Npgsql.EntityFrameworkCore.PostgreSQL`, a `"Postgres"` case in `Program.cs`, and a separate migrations set (EF migrations are provider-specific); copy the data over once.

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

## Shipping a change to the server

1. Commit and push (ask the user first).
2. The user runs on the server: `cd ~/hearth && docker compose run --rm backup && git pull && deploy/deploy.sh`. EF migrations apply when the container starts.
3. If it misbehaves: `deploy/deploy.sh rollback` (the image only; a migration that already ran stays, so restore the backup too if the schema changed: README → Backups).

## Conventions

- Mobile first: build at 375 px wide and keep tap targets at least 44 px.
- Visual style: banana-leaf green `leaf #1f4d3a`, turmeric `#e8a317`, yolk tint `#fbefc9` for egg days, chili red `#b23f28` for overdue/errors, background `paper #f2f4ef`. Tokens are in `src/index.css` (`@theme`). Dish names and page titles use Young Serif. Lists use grouped white panels (`Panel`) with hairline rows. The egg-day switch is the one bold element.
- UI copy: plain, sentence case, buttons that say exactly what they do.
- **Server-first (user's rule since 20 Dec 2026):** new features keep their logic in the .NET API as pure, unit-tested C# classes behind domain endpoints, because Hearth may become a native Android/iOS app. The web app displays and collects data; only display helpers (formatting, input parsing) live in TypeScript. Older modules still keep rules in pure, tested TS modules (`suggest.ts`, `streaks.ts`, `group.ts`, `gcal.ts`) until they move.
- New tables: an entity in `Data/Entities.cs`, a `DbSet` and its keys/constraints in `HearthDb`, a `TableSpec` in `TableEndpoints.MapTables`, an EF migration and API tests; then a type in `lib/types.ts` and an entry in `Tables` and `db`.
- Keep the EF model provider-neutral: no raw SQL beyond portable CHECK constraints, app-generated ids, no SQLite-only functions.
