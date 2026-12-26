# Hearth for Android

A native Android app in Kotlin. Everything is stored on the phone, and it works without internet: the app doesn't ask for the internet permission. It is separate from the web app. The two don't share data, and there is no sign-in.

It needs Android 13 or later. It is built for one person's Galaxy S23, but nothing in it is tied to that phone.

## What it does

| Page | What you can do |
| --- | --- |
| **Today** | See what needs you: late and due bills and reminders, today's calendar events, habits, lunch, and what is coming up in the next 7 days |
| **Meals** | Plan lunches with egg days, protein goals and suggestions that don't repeat dishes; 43 starter dishes, all editable |
| **Money** | Overview, Activity, Bills, **Subscriptions** (monthly and yearly cost, next renewals), **Goals** (what to set aside each month, and what is free to use), Accounts, Invest |
| **Tracker** | Habits you tick off or log in minutes, with streaks |
| **Notes** | Notes and dated reminders, which can also be copied to your calendar |
| **Settings** | Defaults, the nightly money reminder, calendar, widget, and backups |

There is also a **home screen widget** with what needs you today and a + for a new spend.

## Build it

You need the Android SDK and Java 17 or later. [Android Studio](https://developer.android.com/studio) brings both: open this `android` folder in it. From a terminal:

```bash
cd android
./gradlew testDebugUnitTest      # the rules, on your computer
./gradlew assembleDebug          # a test build
```

The test build installs as a separate app (`com.pavanmani.hearth.debug`), so trying things out never touches your real data.

The storage tests run on a device and wipe the test build's data. Point them at an emulator:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
```

## Make a version for your phone

**Once:** `./create-signing-key.sh` makes the key that signs the app, in `~/hearth-signing`. Copy that folder somewhere safe that isn't this computer. Android only installs an update signed with the same key, so without it you can't update the app and keep its data. Never commit it.

**For each version:**

1. Raise `versionCode` by one, and change `versionName`, in [app/build.gradle.kts](app/build.gradle.kts).
2. `./gradlew assembleRelease` makes `app/build/outputs/apk/release/app-release.apk`.
3. Install it on an emulator over the previous version. Check that it opens and the data is still there. Do this with the *release* build: R8 removes code it thinks is unused, so a release build can crash where a test build doesn't.
4. Install it on the phone over the old one: `adb install -r app/build/outputs/apk/release/app-release.apk`. Never uninstall first, because that deletes the data.

## Your data

- It is in a database on the phone. Uninstalling the app deletes it.
- **Settings → Export a backup** saves everything in one file, which you can keep in Google Drive or anywhere else. **Restore from a backup** replaces what is in the app. The file isn't encrypted and includes your money data, so keep it private.
- Backups from older versions of the app still restore. Calendar and widget settings aren't in them, because they belong to one phone.

## Permissions

| Permission | Why |
| --- | --- |
| Notifications | Reminders |
| Exact alarms, start after a restart | Reminders come on time, also after the phone restarts |
| Read calendar | Show your events on Today. Hearth never stores them |
| Change calendar | Copy a reminder to your calendar. Hearth only changes events it made |
| Network state, keep awake, foreground service | Added by WorkManager, the library behind the widget. They don't give access to the internet |

Android asks you before the notification and calendar ones work.

## How the code is arranged

The code is in `app/src/main/java/com/pavanmani/hearth`:

```
HearthApp.kt      starts with the app; holds the store, reminders, calendar and widget
MainActivity.kt   the one Android screen; Compose draws every page inside it
Place.kt          the pages a notification or the widget can open
model/            one class per table
data/             Room (the database), saving and deleting, backups, starter data
rules/            the app's rules as plain functions, with no Android in them
today/ meals/ money/ tracker/ notes/ settings/    the pages
ui/               theme, page styles, navigation and shared parts
calendar/         reads and writes the phone's calendar
reminders/        notifications and the alarm behind them
widget/           the home screen widget, written with Glance
```

How a change travels: a page calls the store, the store checks the rules and saves to the database, and every page watching that table redraws by itself.

Good places to start reading: `today/TodayScreen.kt` for a page, `rules/Goals.kt` with its test `GoalsTest.kt` for a rule, and `widget/TodayWidget.kt` for the widget.

## Things to keep in mind when changing it

- **Tables:** when you change a class in `model/`, raise the version in `data/HearthDatabase.kt` and add a migration. Room saves each layout in `app/schemas`; commit those files. The database is at version 3.
- **Backups:** a new table or field needs a default value, or older backup files stop restoring. Raise `BACKUP_VERSION` in `data/Backup.kt`.
- **Money** is counted in paise as whole numbers, never as decimals.
- **Deleting** marks a row with `deletedAt` instead of removing it. With the ids and `updatedAt`, that prepares the data for a later sync.
- **WorkManager** is set to a current version in `gradle/libs.versions.toml`. The older one that Glance asks for crashes the release build.
- Some rules came from the web app and the API. Files that say "Ported from" name the original.

## Later

Sync with the server, and a sign-in, once the app has settled.
