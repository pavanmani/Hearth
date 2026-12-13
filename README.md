# Hearth

Hearth is a phone-first home for running your day. It has three parts so far:

- **Meals**: plan the day's lunch. Each day has an egg-day switch (veg-only or veg + egg), suggestions that skip anything planned in the last 10 days, and protein sides to reach your lunch protein goal. Comes with 43 Andhra/Telangana and South Indian starter dishes, all editable.
- **Tracker**: habits you tick off (Gym) or log in minutes (Study, 60 min goal), with streaks and a 7-day view.
- **Notes**: notes and dated reminders. Reminders show on the Today screen, and **Add to Google Calendar** pre-fills an event so your phone alerts you.

Built with React, TypeScript, Vite, Tailwind and Supabase. It installs to your home screen as a PWA.

## Renaming the app

The name lives in one place: [src/config/brand.ts](src/config/brand.ts). Change `name`, `shortName` and `description` there, then rebuild. The home-screen name, browser tab and sign-in screen all follow it, and your data is unaffected. On a phone where the app is already installed, the home-screen name updates after the app refreshes (or remove and re-add it).

## Run it locally

```powershell
npm install
npm run dev
```

Open http://localhost:5173. Without Supabase keys the app runs in **demo mode**: no login, and data stays in that browser only.

```powershell
npm test
```

## 1. Connect Supabase (free) so your data syncs

1. Create a project at https://supabase.com/dashboard (any name and region; save the database password somewhere safe).
2. In the project, open **SQL Editor → New query**, paste all of [supabase/migrations/0001_init.sql](supabase/migrations/0001_init.sql) and click **Run**. This creates the tables and the rules that keep every row private to your account.
3. **Authentication → Sign In / Providers → Email**: turn off **Confirm email** if you'd rather skip the confirmation link (it's only you using it). Leaving it on also works; you'll just confirm once.
4. **Project Settings → API**: copy the **Project URL** and the **anon public** key.
5. Copy `.env.example` to `.env.local` and paste them in:

   ```
   VITE_SUPABASE_URL=https://xxxx.supabase.co
   VITE_SUPABASE_ANON_KEY=eyJ...
   ```

6. Restart `npm run dev`. You'll see a sign-in screen. Choose **Create account**, and the starter recipes and habits load on first sign-in.

The anon key is designed to be public; Row Level Security is what protects your data. Never put the `service_role` key in this app.

## 2. Put it on your phone (Vercel, free)

1. Push this folder to a GitHub repository.
2. At https://vercel.com/new, import the repository. The framework is detected as Vite.
3. Under **Environment Variables**, add `VITE_SUPABASE_URL` and `VITE_SUPABASE_ANON_KEY` with the same values, then **Deploy**.
4. On your phone, open the Vercel URL and sign in:
   - **Android (Chrome):** menu ⋮ → **Add to Home screen** / **Install app**.
   - **iPhone (Safari):** Share → **Add to Home Screen**.

## Reminders

The app doesn't send push notifications yet. Two things cover it for now:

- The **Today** screen lists overdue, today's and next-7-day reminders.
- **Add to Google Calendar** on a dated reminder opens a pre-filled event. Save it and Google Calendar notifies you using your default reminder setting (Calendar app → Settings → your calendar → Default notifications).

## Project layout

```
src/
  features/meals/     lunch week, day editor, recipes, suggest.ts (suggestion rules)
  features/tracker/   habits, streaks.ts
  features/notes/     notes and reminders, gcal.ts (calendar link)
  features/today/     home screen
  lib/db.ts           storage: Supabase, or the browser in demo mode
  data/               starter recipes and habits
supabase/migrations/  database schema
```

## Ideas for later

- Instagram recipe import (for now, paste the reel link into a recipe's **Recipe link** field)
- Push notifications for reminders
- Breakfast and dinner slots (the database already supports more slots)
- A native app wrapper (Capacitor) if the PWA isn't enough
