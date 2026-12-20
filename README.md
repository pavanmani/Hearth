# Hearth

Hearth is a phone-first home for running your day. It has three parts so far:

- **Meals**: plan the day's lunch. Each day has an egg-day switch (veg-only or veg + egg), suggestions that skip anything planned in the last 10 days, and protein sides to reach your lunch protein goal. Comes with 43 Andhra/Telangana and South Indian starter dishes, all editable.
- **Tracker**: habits you tick off (Gym) or log in minutes (Study, 60 min goal), with streaks and a 7-day view.
- **Notes**: notes and dated reminders. Reminders show on the Today screen, and **Add to Google Calendar** pre-fills an event so your phone alerts you.

Built with React, TypeScript, Vite and Tailwind, on an ASP.NET Core API with SQLite. It runs on your own server, reachable only over your Tailscale network, and installs to your phone's home screen as a PWA.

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

Hearth runs on an Ubuntu machine as one process: the API also serves the built app. [Tailscale](https://tailscale.com) gives it an HTTPS address that only your own devices can reach.

```
phone / laptop (your tailnet)
   │  https://<server>.<tailnet>.ts.net
   ▼
tailscale serve   (HTTPS; tells Hearth which Tailscale user is calling)
   │  http://127.0.0.1:5080
   ▼
Hearth.Api  ─ /api/*  data
            ─ /*      the app
            └ SQLite  /var/lib/hearth/hearth.db
```

**Once, on the server:**

1. Install [Tailscale](https://tailscale.com/download/linux) and log in. In the Tailscale admin console, turn on **DNS → MagicDNS** and **HTTPS Certificates**.
2. Install Node 24 and the .NET 10 SDK, then clone this repository.
3. Find your Tailscale login with `tailscale whois $(tailscale ip -4)` (it looks like `you@github` or `you@gmail.com`), then run:

   ```bash
   sudo deploy/setup-server.sh you@github
   ```

   This creates a `hearth` system user, the data and backup folders, the systemd service, a nightly backup timer and the `tailscale serve` HTTPS proxy. Only the login you give can use the API.

**Every time you want to ship a change:**

```bash
git pull
deploy/deploy.sh
```

It builds the app and API, installs them to `/opt/hearth`, restarts the service and prints the address.

**On your phone** (with the Tailscale app connected), open that `https://….ts.net` address:

- **Android (Chrome):** menu ⋮ → **Add to Home screen** / **Install app**.
- **iPhone (Safari):** Share → **Add to Home Screen**.

### Security

- Kestrel listens on `127.0.0.1` only, so nothing on your LAN or the internet can reach it. Requests can only arrive through `tailscale serve`.
- The API accepts only requests whose `Tailscale-User-Login` (added by `tailscale serve`) is in `Auth:AllowedLogins`. Others get 401. The app's static files load without it, but they hold no data.
- Never run `tailscale funnel` for this port: that would publish it to the internet.
- Your phone's lock screen is the remaining guard: anyone holding your unlocked phone is on your tailnet.

### Backups

Every night at 03:30, `hearth-backup.timer` writes a checked, compressed copy to `/var/backups/hearth`, keeping the newest 14. Copy that folder to another machine or disk as well: a backup on the same drive is lost with it.

- Back up now: `sudo systemctl start hearth-backup`
- Restore: `sudo systemctl stop hearth`, then `gunzip -c /var/backups/hearth/hearth-….db.gz | sudo -u hearth tee /var/lib/hearth/hearth.db >/dev/null`, delete any `hearth.db-wal` and `hearth.db-shm` next to it, and `sudo systemctl start hearth`.
- Logs: `journalctl -u hearth -f`

## Reminders

The app doesn't send push notifications yet. Two things cover it for now:

- The **Today** screen lists overdue, today's and next-7-day reminders.
- **Add to Google Calendar** on a dated reminder opens a pre-filled event. Save it and Google Calendar notifies you using your default reminder setting (Calendar app → Settings → your calendar → Default notifications).

## Project layout

```
frontend/                  React PWA
  src/features/meals/      lunch week, day editor, recipes, suggest.ts (suggestion rules)
  src/features/tracker/    habits, streaks.ts
  src/features/notes/      notes and reminders, gcal.ts (calendar link)
  src/features/today/      home screen
  src/lib/db.ts            storage: the Hearth API, or the browser in demo mode
  src/data/                starter recipes and habits
backend/
  Hearth.Api/              ASP.NET Core API + EF Core (SQLite); serves the built app in production
  Hearth.Api.Tests/        API integration tests
deploy/                    systemd units, setup, deploy and backup scripts
```

## Ideas for later

- Instagram recipe import (for now, paste the reel link into a recipe's **Recipe link** field)
- Push notifications for reminders
- Breakfast and dinner slots (the database already supports more slots)
- A native app wrapper (Capacitor) if the PWA isn't enough
