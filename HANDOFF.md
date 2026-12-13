# Hearth: handoff

Notes for picking up the work in a new session (next one is on Linux). Last updated 13 December 2026.

## What Hearth is

A personal, phone-first planner (PWA) for one user. The long-term idea is one place to run the day: meals, habits, reminders, later **payments** and a **connected calendar**. v1 has three sections plus a home screen:

| Screen | What it does |
| --- | --- |
| **Today** (`/`) | Today's lunch with its egg-day switch, today's habits to tick off, and overdue/today/next-7-day reminders. This is how in-app reminders reach the user. |
| **Meals** (`/meals`, `/meals/day/:date`, `/recipes`) | Weekly lunch plan, one main dish plus optional sides. Includes the suggestion engine and a recipe library with 43 starter dishes. |
| **Tracker** (`/tracker`) | Habits, either tick-off (Gym, Mon–Sat) or timed (Study, 60 min/day), with streaks and a 7-day grid. You can log past days. |
| **Notes** (`/notes`) | Quick notes and dated reminders (optional time), pinning, done state, and an **Add to Google Calendar** link. |
| **Settings** (`/settings`) | Lunch protein goal (25 g), no-repeat window (10 days), default egg weekdays, sign out. |

## Decisions the user made (keep these)

- **Diet:** vegetarian plus eggs. An **egg day** allows veg and egg dishes; a **veg day** (the default) allows only vegetarian dishes. Each date can be switched individually, and Settings has default egg weekdays.
- **Meals:** lunch only for now, because the user cooks it themselves. One main dish plus optional sides (omelette, boiled eggs, curd…) to reach protein goals. **Suggestions must not repeat dishes.**
- **Food taste:** likes almost everything **except bitter gourd (kakarakaya/karela). Never suggest or seed it.** Starter recipes lean Andhra/Telangana and South Indian.
- **Tracker:** each habit is either a checkbox or a timed activity, the user's choice per habit.
- **Reminders:** shown in the app (Today screen) plus a manual "Add to Google Calendar" link. The user doesn't check Google Calendar much, so its notifications do the alerting.
- **Storage:** cloud sync via Supabase (email + password sign-in). Without keys the app runs in on-device **demo mode**.
- **Platform:** web app first, installed to the phone home screen as a PWA. A native wrapper (Capacitor) maybe later.
- **Name:** **Hearth**. The user may rename it, so the name lives only in `src/config/brand.ts`. Never hard-code the app name anywhere else.

## Stack

React 19, TypeScript 7, Vite 8, Tailwind CSS 4 (`@tailwindcss/vite`), React Router 8 (`createBrowserRouter`), TanStack Query 5, date-fns 4, Supabase JS 2, `vite-plugin-pwa` 2 (icons generated from `public/favicon.svg`), Vitest 5, lucide-react icons. Fonts are bundled through Fontsource: Instrument Sans (UI) and Young Serif (dish names, headings). Built and tested with Node 24.

## Code map

```
src/
  config/brand.ts        app name/description (the only place the name lives)
  lib/
    types.ts             row types for every table; CATEGORY_LABELS
    db.ts                Table<T> interface: Supabase implementation + localStorage (demo) implementation
    queries.ts           useRows / useWrite (optimistic writes), useProfile, useBootstrap (first-run seeding)
    supabase.ts          client, or null when no env keys (isDemo)
    dates.ts             local 'yyyy-MM-dd' date helpers
    errors.ts            reportError -> red banner in AppShell
  data/                  starterRecipes.ts (43 dishes), starterActivities.ts (Gym, Study)
  components/            AppShell (auth gate, bottom nav), ui.tsx (Button, Panel, Segmented…), EggDayToggle
  features/
    meals/               suggest.ts (pure suggestion rules), useMeals.ts, MealsPage, DayPage, RecipesPage, RecipeForm, ProteinMeter
    tracker/             streaks.ts (pure), useTracker.ts, ActivityRow (+ week grid), TrackerPage, ActivityForm
    notes/               group.ts (pure grouping), gcal.ts (calendar link), NoteRow, NotesPage, NoteForm
    today/TodayPage.tsx
    settings/SettingsPage.tsx
    auth/                session.ts, LoginPage.tsx
supabase/migrations/0001_init.sql   tables + Row Level Security
vercel.json                         SPA rewrite for deep links
```

### How the main pieces work

- **Data access:** every table has `id`, `user_id` (defaults to `auth.uid()`) and an RLS policy limiting rows to their owner. The client fetches whole tables; the dated tables (`meal_plans`, `day_settings`, `activity_logs`) load a window from −180 to +120 days. `useWrite` updates the TanStack cache first, then writes, then refetches. Upserts use natural keys: `day_settings(date)`, `meal_plans(date, slot)`, `activity_logs(activity_id, date)`.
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

**Done and verified**
- `npm test`: 19 Vitest tests pass (suggestions, streaks, note grouping, calendar URL).
- `npm run build`: passes, including the type check, and generates the PWA manifest, icons and service worker.
- Clicked through every screen at a 375×812 phone size in demo mode: suggest a dish, egg toggle filtering (plus the warning when an egg dish sits on a veg day), "Suggest dishes for N open days" with no repeats, tick-off and timed habits with streaks, adding a reminder that then shows on Today, the Google Calendar link (timed, with a `ctz` time-zone parameter), and adding a recipe. No console errors.
- Code is on GitHub at `pavanmani/Hearth`, branch `master` (the local remote is named `pavanmani`).

**Not done or not verified**
- **Supabase mode has never run against a real project.** That covers sign-in/sign-up, upserts with `onConflict` and the RLS isolation check (a second account must see none of the first account's rows). The user still has to create the project.
- Not deployed to Vercel and not installed on a phone yet.
- No push notifications.
- The user mentioned an earlier chat about their meal preferences, but it wasn't in any Claude Code transcript (probably a claude.ai chat). If they paste it, update `src/data/starterRecipes.ts`.

## Next steps (in order)

1. **Connect Supabase:** the user creates a project and runs `supabase/migrations/0001_init.sql` in the SQL Editor. Put the URL and anon key in `.env.local` (copy from `.env.example`; it's gitignored). Optionally turn off "Confirm email". Then test sign-up, the starter data loading, every write path, and RLS with a second account.
2. **Deploy:** import the repo into Vercel with the env vars `VITE_SUPABASE_URL` and `VITE_SUPABASE_ANON_KEY`, then install on the phone (Android: Chrome menu → Install app; iPhone: Share → Add to Home Screen).
3. **Features the user has asked about, roughly in priority order:**
   - **Payments tracker:** bills and payments due, paid/unpaid, recurring. Probably a new `features/payments/` with its own table, migration `0002_…`, a bottom-nav tab and a "due soon" block on Today.
   - **Calendar connection:** two-way Google Calendar sync to manage everything centrally. Needs Google OAuth (Supabase can be the Google provider) and probably a server-side function.
   - Instagram recipe import (for now the reel link can be pasted into the recipe's link field).
   - Push notifications, breakfast/dinner slots (the `slot` column already exists), a native wrapper.

## Working on Linux

```bash
git clone https://github.com/pavanmani/Hearth.git hearth && cd hearth
nvm install && nvm use        # Node 24, from .nvmrc
npm ci
cp .env.example .env.local    # fill in later, or leave empty for demo mode
npm run dev                   # http://localhost:5173
npm test
npm run build
```

- `.gitattributes` forces LF line endings, so files look the same on Windows and Linux.
- The Windows checkout lived at `C:\Workspace\planner`. Nothing in the code depends on the folder name.
- `.claude/launch.json` defines the dev server (`npm run dev -- --port 5173 --strictPort`) for Claude's browser preview.

## Conventions

- Mobile first: build at 375 px wide and keep tap targets at least 44 px.
- Visual style: banana-leaf green `leaf #1f4d3a`, turmeric `#e8a317`, yolk tint `#fbefc9` for egg days, chili red `#b23f28` for overdue/errors, background `paper #f2f4ef`. Tokens are in `src/index.css` (`@theme`). Dish names and page titles use Young Serif. Lists use grouped white panels (`Panel`) with hairline rows. The egg-day switch is the one bold element.
- UI copy: plain, sentence case, buttons that say exactly what they do.
- Keep rule logic in pure, tested modules (`suggest.ts`, `streaks.ts`, `group.ts`, `gcal.ts`) and add tests there.
- New tables: add a migration, a type in `lib/types.ts`, an entry in `Tables` and `db`, and an RLS policy using the same `own rows` pattern.
