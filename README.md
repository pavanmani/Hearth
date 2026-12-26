# Hearth

Hearth is a phone-first home for running your day. There are two versions, which don't share data:

- **The Android app**, in Kotlin, keeps everything on the phone and works offline. See [android/README.md](android/README.md).
- **The web app**, described below, runs on your own server.

The web app has four parts so far:

- **Meals**: plan the day's lunch. Each day has an egg-day switch (veg-only or veg + egg), suggestions that skip anything planned in the last 10 days, and protein sides to reach your lunch protein goal. Comes with 43 Andhra/Telangana and South Indian starter dishes, all editable.
- **Tracker**: habits you tick off (Gym) or log in minutes (Study, 60 min goal), with streaks and a 7-day view.
- **Money**: accounts, spending, bills, cards, loans and investments, with a nightly reminder. See [docs/MONEY-PLAN.md](docs/MONEY-PLAN.md).
- **Notes**: notes and dated reminders. Reminders show on the Today screen, and **Add to Google Calendar** pre-fills an event so your phone alerts you.

The web app is built with React, TypeScript, Vite and Tailwind, on an ASP.NET Core API with SQLite. It runs in Docker on your own server, reachable only over your Tailscale network, and installs to your phone's home screen as a PWA.

## Renaming the app

The name lives in one place: [frontend/src/config/brand.ts](frontend/src/config/brand.ts). Change `name`, `shortName` and `description` there, then rebuild. The home-screen name and browser tab follow it, and your data is unaffected. On a phone where the app is already installed, the home-screen name updates after the app refreshes (or remove and re-add it).

## Run it locally

You need Node 24 (see [frontend/.nvmrc](frontend/.nvmrc)) and the [.NET 10 SDK](https://dotnet.microsoft.com/download).

```bash
# Terminal 1: the API on http://127.0.0.1:5080 (creates hearth.db in backend/Hearth.Api)
cd backend
dotnet run --project Hearth.Api

# Terminal 2: the app on http://localhost:5173 (calls to /api go to the API)
cd frontend
npm install
npm run dev
```

There's no login: in development the API is open to anything on your machine.

**Demo mode** needs no API. Data stays in that browser only:

```bash
cd frontend
VITE_DEMO=true npm run dev
```

Tests:

```bash
cd frontend && npm test        # suggestion, streak, notes and calendar rules
cd backend && dotnet test      # every API route against a real SQLite database
```

## Put it on your server

Hearth runs on your Ubuntu server as one Docker container: the API also serves the built app. [Tailscale](https://tailscale.com) on the host gives it an HTTPS address that only your own devices can reach.

```
phone / laptop (your tailnet)
   │  https://<server>.<tailnet>.ts.net
   ▼
tailscale serve  (on the host: HTTPS, tells Hearth which Tailscale user is calling)
   │  http://127.0.0.1:5080
   ▼
hearth container ─ /api/*  data
                 ─ /*      the app
                 └ volume "hearth-data" → /data/hearth.db (SQLite)
```

The step-by-step setup over SSH is in [deploy/SERVER-SETUP.md](deploy/SERVER-SETUP.md). In short:

```bash
cp .env.example .env              # set HEARTH_TAILSCALE_LOGIN
deploy/deploy.sh                  # build and start (again after every git pull)
sudo tailscale serve --bg 5080    # once: HTTPS on your tailnet
```

`deploy/deploy.sh rollback` returns to the image that ran before the last deploy.

### Security

- The container's port is published on `127.0.0.1` only, so nothing on your LAN or the internet can reach it. Requests can only arrive through `tailscale serve`. Don't change the `ports:` line in [compose.yaml](compose.yaml) to drop the `127.0.0.1:` part: Docker would then publish it on every interface, bypassing `ufw`.
- The API accepts only requests whose `Tailscale-User-Login` (added by `tailscale serve`) matches `HEARTH_TAILSCALE_LOGIN`. Others get 401. The app's static files load without it, but they hold no data.
- Never run `tailscale funnel` for this port: that would publish it to the internet.
- The app runs as a non-root user inside the container.
- Your phone's lock screen is the remaining guard: anyone holding your unlocked phone is on your tailnet.

### Backups

`docker compose run --rm backup` writes a checked, compressed copy of the database to `./backups` (or `HEARTH_BACKUP_DIR`), keeping the newest 14. The setup guide schedules it nightly with cron. Copy the backups to another machine or disk as well: a backup on the same drive is lost with it.

Restore (replace the file name):

```bash
docker compose stop hearth
gunzip -c backups/hearth-2026-12-20-033000.db.gz > /tmp/hearth.db
docker run --rm -v hearth-data:/data -v /tmp/hearth.db:/restore.db alpine \
  sh -c 'cp /restore.db /data/hearth.db && rm -f /data/hearth.db-wal /data/hearth.db-shm && chown 1654:1654 /data/hearth.db'
docker compose start hearth
```

Logs: `docker compose logs -f hearth`

## Reminders

The web app pushes the nightly money reminder, but not note reminders yet. Two things cover those for now:

- The **Today** screen lists overdue, today's and next-7-day reminders.
- **Add to Google Calendar** on a dated reminder opens a pre-filled event. Save it and Google Calendar notifies you using your default reminder setting (Calendar app → Settings → your calendar → Default notifications).

## Project layout

```
frontend/                  React PWA
  src/features/meals/      lunch week, day editor, recipes, suggest.ts (suggestion rules)
  src/features/tracker/    habits, streaks.ts
  src/features/notes/      notes and reminders, gcal.ts (calendar link)
  src/features/money/      money screens (the rules are in the API)
  src/features/today/      home screen
  src/lib/db.ts            storage: the Hearth API, or the browser in demo mode
  src/data/                starter recipes and habits
backend/
  Hearth.Api/              ASP.NET Core API + EF Core (SQLite); serves the built app in production
  Hearth.Api.Tests/        API integration tests
android/                   the native Android app (Kotlin), with its own README
Dockerfile, compose.yaml   the app image and how it runs
deploy/                    deploy script, backup job, server setup guide
docs/                      plans for upcoming features
```

## Ideas for later

- Instagram recipe import (for now, paste the reel link into a recipe's **Recipe link** field)
- Push notifications for reminders
- Breakfast and dinner slots (the database already supports more slots)
- Sync between the Android app and the server

## Licence

Hearth is open source under the [MIT licence](LICENSE): you can use, change and share it, as long as you keep the copyright notice.

The Android app also includes two fonts, Bricolage Grotesque and Figtree (SIL Open Font License), and Lucide icons (ISC). Their licences are in [android/app/src/main/assets/licenses](android/app/src/main/assets/licenses).
