# Todo Widget for Android

A home-screen todo widget for Android 8.0 and newer, built with Jetpack Glance. It's tuned for
the OnePlus Nord CE 3 Lite (OxygenOS 13/14) and works on any Android phone.

See **[docs/APPROACH.md](docs/APPROACH.md)** for the feature research, behaviour spec and architecture.

## Features

**Widget**
- ☐ **Tap the checkbox** to complete a task. Completed tasks stay visible (struck through) until midnight; tap again to undo.
- **+** opens a quick-add sheet with When (Today / Tomorrow / pick date / Someday), Priority, Repeat and **Add another**.
- **⏭** defers a task to tomorrow in one tap (on widgets about 3 cells wide or more).
- **Tap a task** to edit it, complete it, defer it (Tomorrow / +1 week / pick a date), move it to **Someday** (inactive), or delete it.
- **Tap the title** to switch lists: **Today → Upcoming → Someday**. Each widget remembers its own list, so you can place two widgets showing different lists.
- Header shows the date and progress, e.g. `Sun, 22 Nov · 3/7 done`.
- Priority colour bar (red/orange/blue). Sorted by priority, then most overdue.
- **Automatic rollover**: unfinished tasks move to the next day and show `↻ 3d late`. Deferred tasks show `deferred 2×`.
- Recurring tasks: daily, weekdays, weekly, monthly. Completing one creates the next occurrence.
- Resizable from 2×2 (compact) to full screen (detailed). Material You colours, dark mode, preview in the widget picker.

**App** (open from the launcher or the ↗ icon on the widget)
- Tabs: Today / Upcoming / Someday / Done, plus "Clear completed"
- 🏠 button pins the widget to your home screen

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
rolls tasks over every time it draws. For the midnight refresh to happen exactly on time:

**Settings → Apps → Todo → Battery → Allow background activity: on** (on some versions: *Battery usage → Unrestricted*).

## Project layout
```
app/src/main/java/com/todowidget/
├── data/        Task entity, Room DAO/DB, TaskLists (sorting/labels), TaskRepository (rules)
├── widget/      TodoWidget (Glance UI), WidgetActions (toggle/defer/switch list), receiver
├── scheduling/  Midnight alarm + boot/time-change receiver
└── ui/          TaskEditorActivity (add/edit sheet), MainActivity, theme
```

Run the unit tests with `./gradlew testDebugUnitTest`.
