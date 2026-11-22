# Todo Widget for Android

A home-screen todo widget for Android 8.0 and newer, built with Jetpack Glance. It's tuned for
the OnePlus Nord CE 3 Lite (OxygenOS 13/14) and works on any Android phone.

See **[docs/APPROACH.md](docs/APPROACH.md)** for the feature research, behaviour spec, architecture and roadmap.

## Features

**Widget** (resize it: 4×1 "Next up", 2×2 compact, 4×3+ full)
- **Tap the ring** to complete a task. The ring's colour and thickness show priority (red = high, amber = medium, blue = low).
  Finished tasks fold into **Completed · n**; tap that to expand, and tap a ticked ring to undo.
- **Tabs**: Today / Upcoming (grouped by day) / Someday. Each widget remembers its own tab.
- Header: big date, weekday, **progress ring** and "3 of 7 done".
- **Due soon** (amber) and **Overdue** (red) chips on timed tasks. "Carried over 2 days" and "Deferred 3×" show what keeps slipping.
- **»** moves a task to tomorrow in one tap. **+** opens quick add.
- Unfinished tasks **roll over** to the next day automatically.

**Quick add**: type naturally, for example `Pay bill tomorrow 6pm !high`, and an "Understood:" row shows what was picked up.
Supported words: `today`, `tonight`, `tomorrow`/`tmrw`, weekday names, `next week`, `someday`, times like `6pm`, `18:30` or `at 9`,
priority `!high` `!med` `!low` (or `!!!` `!!` `!`), repeats `daily`, `weekdays`, `weekly`, `monthly`, `every week`.

**Task sheet**: tap a task for big Done / Tomorrow / Pick date / Someday buttons, plus due time, reminder, priority, repeat and notes.

**Notifications**
| When | What | Buttons |
|---|---|---|
| *N* min before the due time (default 30, per task) | "Due soon · Due at 6:00 PM · in 30 min" | Mark done · Snooze 15 min · Tomorrow |
| At the due time, if still open | "Still not done · Was due at 6:00 PM" | Mark done · Snooze 1 h · Tomorrow |
| Morning plan (8:00, adjustable) | "7 tasks today · 2 carried over" + the first timed task | Plan my day |
| Evening check-in (20:00, adjustable) | "3 tasks still open" | Review · Move all to tomorrow |

Change these in the app with ⚙ → Notifications.

**App**: the same look as the widget, with tabs for Today / Upcoming / Someday / Done, a 🏠 button to pin the widget, and ⚙ for notification settings.

## Build & install

### Option A: Android Studio (easiest)
1. Install [Android Studio](https://developer.android.com/studio) and open this folder.
2. On the phone: **Settings → About device → Version → tap "Build number" 7×** to enable Developer options.
   Then go to **Settings → System → Developer options → USB debugging: on**.
3. Plug in the phone, accept the prompt, select it in Android Studio and press **Run ▶**.

### Option B: Command line
```bash
./gradlew assembleDebug                       # needs JDK 17+ and the Android SDK (sdk.dir in local.properties)
adb install app/build/outputs/apk/debug/app-debug.apk
```
`./gradlew assembleRelease` builds a smaller, minified APK. It is signed with the debug key so you
can sideload it. Use your own key before sharing it.

### Add the widget
Long-press the home screen → **Widgets** → **Todo** → drag **Todo – Today** onto the screen. Or
open the app and tap 🏠.

## OnePlus / OxygenOS tip (recommended)
OxygenOS is aggressive about background apps. The widget is built to stay correct anyway: it
rolls tasks over every time it draws. For reminders and the midnight refresh to arrive on time:

1. Allow notifications when the app asks (Android 13+).
2. **Settings → Apps → Todo → Battery → Allow background activity: on** (on some versions:
   *Battery usage → Unrestricted*). There's a shortcut to this in ⚙ in the app.

Reminders that were missed while the phone was off are delivered after it starts up, as long as
they're less than 6 hours old.

## Project layout
```
app/src/main/java/com/todowidget/
├── data/        Task entity, Room DAO/DB (+ migration), TaskLists, QuickParse, TaskRepository (rules)
├── widget/      TodoWidget (Glance UI: full / compact / next-up), WidgetActions, receiver
├── notify/      ReminderPlanner (pure), ReminderScheduler (one "next alarm"), Notifier + actions, settings
├── scheduling/  Midnight alarm + boot/time-change receiver
└── ui/          TaskEditorActivity (quick add + task sheet), MainActivity (+ settings), theme
```

Run the unit tests with `./gradlew testDebugUnitTest`.
