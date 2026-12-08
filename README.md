# Todo Widget for Android

A home-screen todo widget for Android 8.0 and newer, built with Jetpack Glance. It's tuned for
the OnePlus Nord CE 3 Lite (OxygenOS 13/14) and works on any Android phone.

See **[docs/APPROACH.md](docs/APPROACH.md)** for the feature research, behaviour spec, architecture and roadmap.

## Features

**v7: attachments, share-to, history, backup, new logo.** (Plan and the reasoning against it: [docs/V7_PLAN.md](docs/V7_PLAN.md).)
- **Attach photos, video, audio and files** to tasks and ideas: from the gallery (no permission
  needed), the camera, a quick audio recording, or any file. They're copied into the app's private
  storage, sorted into `media/images`, `media/videos`, `media/audio` and `media/files`. Tap to open,
  long-press to open with another app, share or remove. Tasks with attachments show a 📎 count.
- **Share to Todo** from any app: share a photo, video, PDF, link or text and choose **Idea** or
  **Task** (Today / Tomorrow / Someday), edit the text, then save. Several files at once work too.
- **History** (🕘 at the top of the app, or **History** next to Completed): every task you've
  finished, with a **GitHub-style calendar** shaded by how many you finished each day, streaks,
  your best day, and a day-by-day list. Tap a day to filter; tap a ring to reopen a task.
  Completed tasks are now **kept forever** (⚙ → History to keep 1 year / 90 / 30 days instead).
- **Backup & restore** (⚙ → Backup): **Back up now** writes one `.zip` with everything (tasks,
  history, ideas, attachments, voice notes, settings) to any folder or to **Google Drive**.
  **Automatic daily backup** into a folder you choose keeps the last 7. **Restore** shows what's in
  the file first, keeps a safety copy of your current data, and can be undone. Android's own cloud
  backup also covers tasks and settings (media goes in the zip, which has no 25 MB cap).
- **New logo**: an open ring with the check leaving through its gap. Supports Android 13
  themed icons, and the same mark is the notification icon.

**v6: calm redesign.** Researched against Things 3, Linear, Notion, TickTick and Android's widget
guidelines, and applied to the widget, the app, the sheets and the recorder (design:
https://claude.ai/artifact/JK3oRapCFsuCVoPieSGfxy):
- **Colour means something.** Red ring = high priority, amber ring = medium, amber text = due soon,
  red text = overdue or carried over. Everything else is neutral, with one accent for the main action.
- **The widget is an opaque surface** in your phone's theme colours (Material You), with text tabs
  (Today / Upcoming / Someday) underlined, flat rows, and a tonal mic next to the accent **+**.
  It reads on any wallpaper and follows dark mode.
- **The app uses standard Material 3:** large title, flat rows, a navigation bar with four
  destinations (**Today, Upcoming, Someday, Ideas**) and an extended **New task / Record** button.
  The old Done tab is now a **Completed · n** row (with **All completed** for the 30-day history).
- The glass effect was removed. It is in git history (commit `bad8ff7`) if you ever want it back.

**v5: Idea mode.** A separate **Ideas** section for thoughts that aren't tasks:
- **Type an idea** in the "Write an idea…" box at the top of the Ideas tab.
- **Record a voice idea** with the mic, which replaces the + button on the Ideas tab. The
  recording is saved as audio and plays back right in the list.
- **The widget has a mic button** on every size. One tap opens a small recorder over the home
  screen and starts recording at once. Tap stop and it's saved. Ideas are **not shown on the
  widget**; open the app to see them.
- **Edit an idea** to add a note to a voice idea, or edit or delete a text idea.
- **Private:** audio stays in the app's private storage on the phone (about 0.5 MB per minute).
  Pressing Home mid-recording saves what you said rather than losing it.

**(Superseded by v6) v4: Liquid Glass.** It follows Apple's Liquid Glass model, not generic "glassmorphism":
- **The content is solid**: lists and cards.
- **The controls float above it as Liquid Glass**: a capsule tab bar, round buttons and sheets.
- **The glass is clear and bends the content behind it at its edges** (a GPU shader, Android 13+).
- **It has a specular rim** that is bright top-left with a glint bottom-right.
- **The selected tab is a glass droplet** that stretches as it slides.

The widget gets the same clear body, rim, glow and lens-capsule tabs, and **adapts its text
colour to your wallpaper**. More detail is in [docs/APPROACH.md](docs/APPROACH.md#7-v4-liquid-glass).

**v3: speed + glass.** The widget no longer uses Jetpack Glance. It's drawn with plain
RemoteViews, so tab switches, paging and ticking a task are a single broadcast and an immediate
redraw (details in [docs/APPROACH.md](docs/APPROACH.md#6-v3-speed--glass)). There's a new
"liquid glass" look for the widget, the app and the add/edit sheet, with a **Glass / Frosted /
Solid** widget style picker in ⚙ Settings (v4 renames Glass to **Liquid**).

**Widget** (resize it: 4×1 "Next up", 2×2 compact, 4×3+ full)
- **Tap the ring** to complete a task. The ring's colour and thickness show priority (red = high, amber = medium, blue = low).
  Finished tasks fold into **Completed · n**; tap that to expand, and tap a ticked ring to undo.
- **Tabs**: Today / Upcoming (grouped by day) / Someday. Each widget remembers its own tab.
- Long lists are split into pages (**‹ 1/2 ›**) instead of scrolling. That keeps every tap instant.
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

**App**: glass cards over a soft Material You colour backdrop. A progress card shows done,
due soon, carried over and upcoming. **Swipe a task right to complete it, left to move it to
tomorrow.** 🏠 pins the widget; ⚙ opens Settings (widget style, notifications, battery).
The add/edit sheet **blurs your home screen behind it** on Android 12+ devices that support it.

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
├── widget/      TodoWidgetReceiver (taps) + WidgetUpdater, WidgetRenderer (RemoteViews), WidgetPaging, WidgetState
├── notify/      ReminderPlanner (pure), ReminderScheduler (one "next alarm"), Notifier + actions, settings
├── scheduling/  Midnight alarm + boot/time-change receiver
├── ideas/       Ideas tab, recorder (widget mic → RecordIdeaActivity)
├── media/       MediaRepository (private media folders, import, orphan sweep), attachment UI, thumbnails, viewer
├── share/       ShareActivity ("Save to Todo" from the share sheet)
├── backup/      BackupFormat (zip + JSON, pure), BackupManager (backup/restore/auto), BackupWorker (daily)
└── ui/          MainActivity (+ settings), HistoryScreen, BackupSection, TaskEditorActivity, theme
```

Run the unit tests with `./gradlew testDebugUnitTest`.
Screenshots of the widget and app are rendered without a device by Paparazzi:
`./gradlew recordPaparazziDebug` writes them to `app/src/test/snapshots/images/`.
