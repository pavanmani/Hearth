# Money module: implementation plan (server-first)

Status: **built and tested locally** (20 December 2026); not yet deployed. See "As built" below for where the code differs from this plan. Read [HANDOFF.md](../HANDOFF.md) first for how Hearth is built. This replaces the earlier bills-only payments plan.

## Context

An earlier draft (docs/PAYMENTS-PLAN.md, now removed) planned a bills-only tracker. The user now wants a wider personal-finance module with one overview:

- daily spending with a category, a subcategory and tags,
- recurring money: bills, salary, SIPs, and subscriptions charged to a card,
- balances for any number of accounts,
- credit cards, loans and investments,
- a nightly push reminder to settle the day,
- simple charts, with a full analytics module later.

**Architecture change (the user's direction):** keep as much logic as possible on the **backend**. Hearth may become a native Android or iOS app, so the web app should only display and collect data.

- Money gets **domain endpoints** with server-side rules, validation and computed views.
- The money tables are **not** exposed through the generic `TableSpec` CRUD.
- Meals, Tracker and Notes keep their browser-side logic for now. Moving them is a separate later plan (recorded in HANDOFF).

**Decisions confirmed with the user (20 Dec 2026):**

| Topic | Decision |
| --- | --- |
| Where logic lives | All money rules, schedules, balances, reports and autopost run **in the .NET API**. The client formats and shows the results. |
| Balances | **Ledger plus reconcile:** an opening balance and date, every entry moves money, and "Reconcile" posts an adjustment for the difference. |
| Classification | **Category › subcategory, plus free tags.** The user can add, rename and archive categories and subcategories. |
| Credit cards | **Account** kind `card`, with a limit, statement day and due day. Paying the card bill is a transfer from a bank account. |
| Loans | **Account** kind `loan`, holding the amount outstanding. EMIs are recurring transfers into the loan. Both count against net worth. |
| Investments | **Holdings whose value you update by hand.** The amount invested is computed from entries. No live prices. |
| Recurring | Bills, income, SIPs and card subscriptions. One-off, or every 1, 2, 3, 6 or 12 months, with the day clamped to the month's length. Occurrences before `created_at` are ignored. |
| Autopay | **Auto-posted by the server as unconfirmed** on the due date. One tap confirms. Anything unconfirmed for more than 3 days goes on Today. |
| Navigation | One **Money** bottom tab (Today, Meals, Tracker, Money, Notes) with Overview · Activity · Bills · Accounts · Invest, and a floating **+** for quick add. |
| Charts now | This month by category, drilling into subcategories, with a toggle to tags; a 6-month trend. CSS or SVG, no chart library. |
| Start | A fresh start with opening balances. No CSV import. |
| Currency | INR only, stored as **integer paise** (`long`). The Indian starter categories are seeded by the server. |
| Nightly reminder | **Web Push** to the user's **Android** phone, **every night at 21:30 IST**. The time and an on/off switch are in Settings. |
| Demo mode | Money **needs the API**. In demo mode the tab shows "Money needs the Hearth server". For UI work, run the API locally. |
| Wishlist and goals | **Phase 2, after Money ships** (sketched at the end). Nothing in Phase 1 blocks it. |

## Server structure (`backend/Hearth.Api/`)

```
Data/Entities.cs, HearthDb.cs        + Account, Category, Holding, HoldingValue, Recurring, Transaction, PushSubscription
Money/                               the domain rules: pure static classes, no EF, unit-tested
  Schedule.cs     DueDates(item, from, to), Occurrences(items, txns, today), GroupForBills, MonthTotals
  Ledger.cs       Balances, CardStatement, HoldingSummary, NetWorth, ReconcileAdjustment
  Reports.cs      SpendByCategory (roll-up + drill), SpendByTag, Trend(months), IncomeVsSpend
  Autopost.cs     DueForAutopost(items, txns, today)
  Validation.cs   entry rules (see below) -> BadRowException
  MoneyClock.cs   "today" in Asia/Kolkata via injected TimeProvider (config Reminders:TimeZone)
Money/MoneyService.cs                loads rows through HearthDb, calls the pure rules, returns DTOs
Money/MoneySeeder.cs                 inserts starter categories at startup when categories is empty
Money/AutopostService.cs             BackgroundService: catch-up at startup, then hourly; idempotent upsert
Push/                                PushSender, NightlyReminderService, push routes
Api/MoneyEndpoints.cs                /api/money/* routes (typed request/response records, snake_case JSON)
```

- The pure classes take plain row lists and `today`, and return records. They're tested in `Hearth.Api.Tests/Money/*Tests.cs` with no database.
- Endpoints reuse the existing `MapErrors` filter (`BadRowException` or a `DbUpdateException` becomes a 400 problem) and the Tailscale auth group.
- **OpenAPI:** turn on .NET 10's built-in OpenAPI document (`AddOpenApi`/`MapOpenApi`, behind auth), so a later native app can generate a typed client. Check the exact API with Context7 when implementing.

## Data model (unchanged in shape from the previous draft)

Signed balances: bank, cash and wallet balances are positive; **cards and loans are negative** (what you owe). Forms ask for "amount owed" and the server negates it.

- **`accounts`**
  - `name`, `kind` (`bank`, `cash`, `wallet`, `card`, `loan`), `institution?`, `last4?`
  - `opening_balance_paise`, `opening_date`
  - `credit_limit_paise?`, `statement_day?`, `due_day?` (1–31)
  - `archived`, `sort_order`, `notes?`
- **`categories`**: `name`, `kind` (`expense`, `income`), `parent_id?` (FK Restrict; the server allows one level only), `archived`, `sort_order`.
- **`holdings`**: `name`, `kind` (`mutual_fund`, `stock`, `fd`, `rd`, `ppf`, `epf`, `nps`, `gold`, `bond`, `other`), `institution?`, `opening_invested_paise`, `maturity_date?`, `archived`, `notes?`.
- **`holding_values`**: `holding_id` (FK Cascade), `date`, `value_paise` ≥ 0. Unique on (`holding_id`, `date`).
- **`recurring`**
  - `name`, `type` (`expense`, `income`, `transfer`, `invest`), `amount_paise?` (null means varies)
  - `account_id`, `to_account_id?`, `holding_id?`, `category_id?`, `tags[]`
  - `first_due`, `every_months?` (1, 2, 3, 6, 12), `ends_on?`
  - `remind_days` (0–30, default 3), `autopay`, `active`, `link?`, `notes?`
- **`transactions`**
  - `date`, `type` (`expense`, `income`, `transfer`, `invest`, `redeem`, `adjustment`), `amount_paise` (≥ 0 except for adjustments)
  - `account_id`, `to_account_id?`, `holding_id?`, `category_id?` (all FK Restrict)
  - `tags[]`, `payee?`, `note?`
  - `recurring_id?` (FK **SetNull**), `due_date?`
  - `status` (`confirmed`, `unconfirmed`, `skipped`). Unique on (`recurring_id`, `due_date`).
  - Portable CHECKs: a transfer needs a different `to_account_id`; invest and redeem need `holding_id`.
- **`push_subscriptions`**: `endpoint` (unique), `p256dh`, `auth`, `created_at`, `last_ok_at?`.
- **`profiles`**: add `money_reminder_enabled` (default true), `money_reminder_time` (`TimeOnly`, `21:30`) and `money_reminder_sent_on?`.

CHECKs stay in `HearthDb` as the last line of defence. **`Validation.cs` enforces the rules a CHECK can't express:**
- the category kind matches the entry type, and transfers and investments carry no category,
- a category is a sub of a parent of the same kind,
- a recurring card bill points at a `card` account,
- no new entries on archived accounts,
- tags are trimmed, lower-cased and de-duplicated.

## API (`/api/money`, JSON snake_case, amounts in paise)

| Route | Purpose |
| --- | --- |
| `GET /overview?month=` | Net worth split (bank & cash, investments, cards, loans), accounts with balances, cards with statement due and utilisation, items needing attention, month spend and income, category breakdown, 6-month trend. |
| `GET /attention` | The Today block: overdue, due within `remind_days`, and unconfirmed for more than 3 days. |
| `GET/POST /accounts`, `GET/PATCH/DELETE /accounts/{id}` | Lists include computed balances. Detail adds the card statement. DELETE archives the account if it's in use. |
| `POST /accounts/{id}/reconcile` `{actual_paise, date}` | Posts the adjustment. On a loan it defaults to Fees › Loan interest, which counts as spending. |
| `GET /transactions?month=&account_id=&category_id=&tag=&type=&q=&cursor=` | Activity, filtered and paged on the server, grouped by day. |
| `POST /transactions`, `PATCH/DELETE /transactions/{id}` | Quick add, edit and delete, all validated. |
| `GET /tags` | Tag suggestions with counts. |
| `GET/POST /categories`, `PATCH/DELETE /categories/{id}` | The category tree. DELETE gives 400 "in use: archive it" when entries use it. |
| `GET/POST /recurring`, `GET/PATCH/DELETE /recurring/{id}` | Detail includes history. DELETE keeps past entries. |
| `GET /bills?month=` | Grouped occurrences (overdue, unconfirmed, this week, later this month, next month, paid recently) and month totals ("₹X + 2 varying"). |
| `POST /bills/{recurring_id}/{due_date}/pay` `{amount_paise?, date?, account_id?}` | Upserts a confirmed entry. A card bill's amount defaults to the statement amount due. |
| `POST .../skip`, `POST .../confirm`, `DELETE .../{due_date}` (undo) | Occurrence actions. |
| `GET/POST /holdings`, `GET/PATCH/DELETE /holdings/{id}` | Includes invested, value (estimated when there are invests after the last value), gain and value history. |
| `PUT /holdings/{id}/value` `{date, value_paise}` | Upserts a value snapshot. |
| `GET /reports/spend?month=&by=category\|tag&parent_id=` and `GET /reports/trend?months=6` | For the charts, and later the analytics module. |
| `GET /calendar-link/{recurring_id}` | A Google Calendar URL with an RRULE, built on the server. |
| `GET /push/key`, `POST/DELETE /push/subscribe`, `POST /push/test` | Push. |

## Server jobs

- **`AutopostService`** catches up at startup, then runs hourly: `Autopost.DueForAutopost` → upsert unconfirmed rows on (`recurring_id`, `due_date`). The unique key keeps it idempotent.
- **`NightlyReminderService`** ticks every minute in IST. At `money_reminder_time`, if it hasn't sent today, it sends once to every subscription and deletes any that answer 404 or 410.
  - Example message: "Today: ₹1,240 in 4 entries · 2 to confirm · Rent due tomorrow", or "Nothing logged today. Anything to add?"
  - Because `Schedule.cs` is on the server, the message can now include bills due tomorrow.
  - Payload: `{title, body, url: '/money'}`.
- **Web Push:** use a maintained .NET library (`Lib.Net.Http.WebPush` or `WebPush`; check with Context7).
  - VAPID keys go in `.env` (`HEARTH_VAPID_PUBLIC`, `HEARTH_VAPID_PRIVATE`, `HEARTH_VAPID_SUBJECT`, a `mailto:` the user chooses), and also in `compose.yaml` and `.env.example`, with a key-generation step in `deploy/SERVER-SETUP.md`.
  - Make sure the `aspnet:10.0` image has zone data for `Asia/Kolkata`; if it doesn't, add `tzdata`.

## Frontend: a thin client (`frontend/src/features/money/`)

- **`api.ts`**: typed fetch functions per route, with response types in `types.ts`. **`queries.ts`**: TanStack hooks under the `['money', …]` keys. Every mutation invalidates `['money']`. Simple toggles (confirm, pay) update optimistically, with an undo toast.
- **`format.ts`** (display only, tested): `formatRupees(paise)` with `en-IN` and no decimals when whole, and `parseRupees(input)` for the amount field. The server validates again.
- No schedule, balance or report logic in TypeScript.
- **Screens** (375 px, 44 px targets, existing `Panel`, `Segmented` and `Button`):
  - **Overview** (`/money`): net worth split, accounts strip, cards with utilisation and amount due, attention list, month spend against income, category bars (tap to drill, toggle to tags), 6-month trend SVG.
  - **Quick add** (floating + sheet):
    - an amount field (`inputmode="decimal"`), Expense / Income / Transfer,
    - category (recent first, then parent › sub), account (last used, kept in `localStorage`),
    - date, tag chips from `GET /tags`, payee and note,
    - "Save" and "Save and add another".
  - **Activity** (`/money/activity`, with `/money/tx/:id` to edit): server filters, month navigation, search, infinite scroll by cursor.
  - **Bills** (`/money/bills`, with `/money/recurring/:id` as the form): the groups and totals from `/bills`. A known amount is paid in one tap; a varying amount opens a sheet whose amount defaults to the server's suggestion. The form shows the history, Pause, Delete and the calendar link.
  - **Accounts** (`/money/accounts`, `/money/accounts/:id`): balance, Reconcile, entries, and for a card the Pay bill action. Saving a new card offers to create its monthly bill.
  - **Invest** (`/money/invest`, `/money/invest/:id`): Update value, value history, invest and redeem, and the SIP.
  - **Categories** (`/money/categories`): add, rename, reorder and archive.
  - **Today**: a Money block from `GET /attention`, hidden when it's empty.
  - **Settings › Money reminder**: an on/off switch (permission, then `pushManager.subscribe`, then POST), the time, Send a test, and the permission state. Hidden in demo mode.
- **Service worker:** `public/push-sw.js` (`push` shows the notification with tag `money-nightly`; `notificationclick` opens `/money`), loaded through `VitePWA({ workbox: { importScripts: ['push-sw.js'] } })`.
- **Navigation:** `/money/*` routes go in `router.tsx`. `AppShell` `TABS` gets `{ to: '/money', label: 'Money', icon: Wallet }` between Tracker and Notes. A `MoneyNav` pill row sits at the top of each Money page. If `isDemo`, the Money pages render a "needs the Hearth server" notice.

## Tests

- **Unit (pure C#):**
  - `Schedule`: February and leap years, intervals of 2, 3, 6 and 12 months crossing a year end, `ends_on`, one-off, inactive, the `created_at` cut-off, a record left on an old date after the due day changes.
  - `Ledger`: rows before `opening_date` ignored, skipped rows left out, a card statement across a cycle, a payment after the statement, a transfer that lowers a loan, a SIP raising invested, an estimated value, net worth.
  - `Reports`: roll-up and drill-down, multi-tag counting, transfers and investments never counted as spend, categorised adjustments counted.
  - `Autopost`, and `Validation` (each rule).
  - The reminder message builder and its time zone and `sent_on` guard, with a fake `TimeProvider`.
- **Integration (`WebApplicationFactory`):**
  - every route's happy path,
  - a 400 for each rule,
  - deleting something in use archives it or returns 400,
  - pay, then undo, then pay again,
  - autopost twice giving one row,
  - the seeder running once,
  - push subscribe and unsubscribe, and a 410 removing a subscription (fake sender),
  - auth still required.
- **Frontend:** `format.ts` tests, then `npm run build`.

## Build order (each step ends green: `dotnet test`; `npm test && npm run build`)

0. Replace `docs/PAYMENTS-PLAN.md` with `docs/MONEY-PLAN.md`, containing this plan. HANDOFF: point "Next steps" at it, record the server-first rule as a convention, and add "move Meals, Tracker and Notes logic to the API" as a later step.
1. Entities, `HearthDb`, the `AddMoney` migration (check that it only adds tables and profile columns), the seeder.
2. The pure `Money/*` rules and their unit tests.
3. `MoneyService`, `MoneyEndpoints`, OpenAPI, integration tests, `AutopostService`.
4. **Usable ledger in the app (can ship alone):** `api.ts` and the hooks, quick add, Activity, Accounts with reconcile, Categories, the Money tab.
5. Bills, recurring forms, the Today block.
6. Card Pay bill, loans, Invest.
7. Overview charts, the calendar link.
8. Push: server, then the service worker, then Settings, then VAPID in `.env` and `SERVER-SETUP.md`.
9. **Manual pass** at 375×812 against a local API:
   - opening balances,
   - a card spend, then paying the card from the bank,
   - salary autopost, then confirming it,
   - a SIP,
   - an EMI against a loan,
   - reconcile a bank account and a loan,
   - a bill on the 31st in February,
   - skip and undo,
   - change a due day and check the history stays,
   - try to delete something in use,
   - category drill-down and tags,
   - a clean console.

   Then on **the user's Android phone**: install from the `ts.net` HTTPS URL, send a test push, set the time a few minutes ahead, confirm it arrives once and opens Money, then restart the container and confirm it doesn't send again.
10. Update HANDOFF (code map, status, test counts). Ask before committing or pushing. Ship with backup → pull → `deploy/deploy.sh`.

## Notes and risks

- The database and its backups now hold financial data. The HANDOFF items on the off-server backup and the LAN/header checks are still unconfirmed: raise them.
- Push goes through Google's push service. The payload is encrypted end to end, and only the server's outbound request leaves the tailnet. The notification text (the day's total) shows on the lock screen unless Android hides notification content.
- A native app later can reuse these endpoints through the OpenAPI document. On a phone running Tailscale, `tailscale serve` still adds the login header, so no auth change is needed then.

## Phase 2 (not now): wishlist and savings goals

**Built in the Android app only** (version 0.4.0, 26 December 2026), not in the web app or the API. There, setting money aside is a suggestion the user confirms, not a recurring item. Goals have no priority or "dropped" status, allocations have no account, and the goal points to its spend (`entryId`) instead of the other way round. See `rules/Goals.kt` in [android/](../android/README.md).

A **goal** is something you want, for example "Pixel 10 Pro: ₹1,10,000 by June 2027".

- **Table `goals`:** `name`, `target_paise`, `target_date?`, `link?`, `priority`, `status` (`saving`, `bought`, `dropped`), `notes?`.
- **Table `goal_allocations`:** `goal_id`, `date`, `amount_paise` (can be negative to release money), `account_id?`.
  - Allocating **earmarks** money and doesn't move it. Overview shows account money as "allocated to goals" and "free".
- **Server views:** how much is saved, the percentage, and the **₹ per month needed** to reach the target date. Ordering is by priority.
- **Recurring:** a monthly allocation becomes a new recurring `type = 'goal'` (widen the CHECK), which feeds the same Bills flow and autopost.
- **Buying:** marking a goal bought creates an expense entry, with an optional `transactions.goal_id`, and releases its allocations.

All of these are additive migrations, so nothing in Phase 1 needs to change for it. Recommendation: build it right after Money ships, as its own short plan.

## As built: where the code differs from the plan

- **Autopost runs lazily**, not in an hourly `BackgroundService`: `MoneyService.AutopostAsync` runs before every money read and before the nightly reminder, under a lock. It's idempotent on (`recurring_id`, `due_date`). It never posts to archived accounts or before an account's opening date. A card bill with no fixed amount posts the statement amount.
- **Updates use `PUT` with the whole object**, not `PATCH`.
- **Deleting a category or holding that's in use archives it** (the response says so) rather than returning 400, the same as accounts.
- **Push routes:** `GET /api/push/key` (status), `POST /api/push/subscribe`, `POST /api/push/unsubscribe` (instead of `DELETE`), `POST /api/push/test`.
- **The calendar link** is part of the recurring detail (`GET /recurring/{id}`), not its own route.
- **Web Push is written by hand** (`Push/WebPush.cs`, RFC 8291 aes128gcm + RFC 8292 VAPID with .NET crypto) because no maintained .NET library was found. It's checked against the RFC 8291 Appendix A test vector. `dotnet Hearth.Api.dll generate-vapid-keys` prints a key pair.
- **Creating a card** can also create its monthly bill (`create_bill_from_account_id`), due on the card's due day.
- **Account inputs** take `opening_amount_paise` as a positive "amount owed" for cards and loans; reconcile's `actual_paise` works the same way. A negative amount owed on a loan is rejected; a card may be in credit.
- **Occurrence actions** are `POST /bills/{recurring_id}/{due}/pay|confirm|skip` and `DELETE /bills/{recurring_id}/{due}` to undo. Pay and confirm take an optional body.
- **OpenAPI** is at `/api/openapi/v1.json`, with a browsable reference (Scalar, files served locally, developer tools and AI features off) at `/api/docs/`. Both are behind the same login check.

