# Todo Widget: Research & Approach

First built and tested on a OnePlus Nord CE 3 Lite (Android 13/14). It targets any Android 8.0+ phone; manufacturer-specific behaviour is described below.
Supported range: Android 8.0 (API 26) and newer, with the best experience on Android 12+.

## 1. Research: what good todo widgets do

I compared the home-screen widgets of the popular todo apps (TickTick, Todoist, Google Tasks,
Microsoft To Do, Any.do) against Google's Android widget quality guidelines. The features that
come up again and again:

| # | Feature | Why it matters | In v1? |
|---|---------|----------------|--------|
| 1 | **One-tap complete** (a checkbox in the widget) | The main reason to have a widget. Android 12+ has real interactive checkboxes. | ✅ |
| 2 | **Quick add from the widget** ("+" opens a small dialog, not the full app) | Capturing a task in under 3 seconds is the other main reason. | ✅ |
| 3 | **Automatic rollover** of unfinished tasks to today | Asked for. Nothing silently drops off. | ✅ |
| 4 | **"Carried over N days" indicator** | Shows you what you keep avoiding. | ✅ |
| 5 | **Defer / snooze** (tomorrow, +1 week, pick a date) | Asked for. One tap from the widget for "tomorrow". | ✅ |
| 6 | **Deferred count** ("deferred 3×") | A procrastination signal; TickTick and Any.do surface this. | ✅ |
| 7 | **Inactive / Someday list** | Asked for. Gets ideas off today's list without deleting them. | ✅ |
| 8 | **Priorities** shown as a colour bar, sorted high to low | Puts the most important task at the top of a small list. | ✅ |
| 9 | **Progress in the header** ("3/7 done") | Motivating, and shows how the day is going at a glance. | ✅ |
| 10 | **View switcher** in the widget (Today → Upcoming → Someday) | Different lists without opening the app. Saved separately for each widget. | ✅ |
| 11 | **Completed items stay visible today, struck through, and tap again to undo** | Widgets have no snackbar, so this is how you undo there. | ✅ |
| 12 | **Recurring tasks** (daily, weekdays, weekly, monthly) | Habits and chores, the most requested feature in every todo app. | ✅ |
| 13 | **Resizable/responsive layout** (2×2 compact up to 4×4+ detailed) | Required by the widget quality guidelines. | ✅ |
| 14 | **Material You dynamic colour + dark mode** | Matches the OxygenOS wallpaper theme. | ✅ |
| 15 | **Widget picker preview** | A quality guideline; it shows in the OnePlus launcher's widget picker. | ✅ |
| 16 | **Empty state** ("All clear") | Avoids a blank rectangle. | ✅ |
| 17 | Reminders / notifications at a time | Useful, but needs the exact-alarm + notification permissions. | Roadmap |
| 18 | Subtasks / checklists | Adds complexity to the widget rows. | Roadmap |
| 19 | Cloud sync / backup | Needs a backend. | Roadmap |
| 20 | Natural-language quick add ("call mom tomorrow !high") | Nice extra. | Roadmap |

### Manufacturer-specific behaviour (first seen on OnePlus / OxygenOS)

* **Aggressive battery management.** OxygenOS, and several other makers' Android versions, kill background work and can delay or drop
  alarms. A widget that depends *only* on a midnight alarm to roll tasks over will sometimes show
  yesterday's list. **Approach:** rollover is *lazy and idempotent*. It runs on every widget
  render, every app open and every system time change, as well as from the midnight alarm. If
  every scheduled job is killed, the first time anything draws the widget it is still correct.
* Launchers that support pinning let the app's "Add widget" button place the widget; others need the long-press widget picker.
* Dynamic colours work through `GlanceTheme`, which uses the system Material You palette on Android 12+.

## 2. Behaviour spec

**Task states:** `ACTIVE` (has a date), `DONE`, `INACTIVE` (Someday, no date).

| Action | Result |
|--------|--------|
| Add | `ACTIVE` for the chosen date (Today by default), or `INACTIVE` if "Someday" is picked |
| Complete | `DONE`, stays visible (struck through) in Today until midnight. A recurring task creates its next occurrence. |
| Un-complete (tap again) | Back to `ACTIVE` today. The next occurrence it created is removed. |
| Defer | Moves to tomorrow, +1 week or a picked date. `deferCount += 1`, carried-over counter resets. |
| Make inactive | `INACTIVE`, date cleared, shown under Someday |
| Activate | `ACTIVE` for today |
| **Day rollover** | Every `ACTIVE` task with date < today is moved to today, `rolloverCount += days missed`. Done tasks older than 30 days are purged. |

**Sort order (Today):** priority high to low, then most carried-over, then oldest first. Completed tasks go last.

## 3. Architecture

```
┌──────────────── Home screen ────────────────┐
│ TodoWidget (Jetpack Glance)                 │
│  header: view · date · progress · +         │
│  LazyColumn rows: ☐ title  meta  ⏭          │
└───┬─────────────┬────────────────┬──────────┘
    │checkbox/⏭   │tap row / +     │tap title
    ▼             ▼                ▼
 ActionCallbacks  TaskEditorActivity (dialog)   CycleFilterAction
    │             │                              (per-widget Glance state)
    └──────┬──────┘
           ▼
     TaskRepository  ── all business rules (complete, defer, rollover…)
           │  after every write → TodoWidget().updateAll()
           ▼
     Room DB (tasks table)  ── Flow<List<Task>> observed by widget + app

DayChangeReceiver ← midnight alarm, BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED
   → repository.rollover() → widget refresh → schedule next midnight
```

**Tech choices**

* **Kotlin + Jetpack Glance 1.1.** Glance is Google's recommended widget toolkit. It builds the
  RemoteViews for you, handles scrolling lists across API levels, interactive checkboxes and
  responsive sizes, and provides `GlanceTheme` for dynamic colour.
* **Room.** A real local database with reactive `Flow` queries. Rollover is a single SQL `UPDATE`.
* **Jetpack Compose (Material 3)** for the small companion app and the add/edit dialog.
* **AlarmManager `setAndAllowWhileIdle`** (inexact) for the midnight refresh. It needs no
  exact-alarm permission. Correctness never depends on it (see lazy rollover above).
* No network, no special permissions except `RECEIVE_BOOT_COMPLETED`.

**Modules / files**

| File | Responsibility |
|------|----------------|
| `data/Task.kt` | Entity, `TaskStatus`, `Recurrence` (+ next-date maths) |
| `data/TaskDao.kt`, `TodoDatabase.kt` | Room |
| `data/TaskLists.kt` | Pure filtering/sorting/labels shared by widget and app (unit-tested) |
| `data/TaskRepository.kt` | All mutations + widget refresh |
| `widget/TodoWidget.kt` | Glance UI |
| `widget/WidgetActions.kt` | Toggle, defer-to-tomorrow, cycle view |
| `widget/TodoWidgetReceiver.kt` | Widget provider |
| `scheduling/*` | Midnight alarm + system-event receiver |
| `ui/TaskEditorActivity.kt` | Dialog for quick add / edit / defer / inactive / delete |
| `ui/MainActivity.kt` | Full list (Today, Upcoming, Someday, Done) + "Add widget to home screen" |

## 4. v2: redesign + notifications

### Design
The visual design was made as a canvas: https://claude.ai/artifact/3y5ygtQitutKLqr1QjDq93
(private to the owner until shared). Key decisions:

* **Priority lives in the checkbox ring** (colour + stroke weight), not a separate bar. One less
  element per row, and it can be read without relying on colour alone.
* **Tabs instead of tap-the-title**, so you can see that the other lists exist.
* **Big date + progress ring** header, so the widget also works as a glance at "how's today going".
* **Due soon / Overdue chips**. Text is static (no "in 35 min" countdown), because widgets only
  redraw on events and a countdown would go stale.
* **Completed tasks collapse** into one row, so finished work doesn't push open tasks off screen.
* **Three sizes**: 4×1 shows only the most urgent task, 2×2 a compact list, 4×3+ everything.

### Notifications
* New task fields: `dueMinutes` (time of day), `reminderMinutes` (offset), `snoozeUntil`. Room
  migration 1→2 adds the columns, so existing tasks are kept.
* `ReminderPlanner` is pure Kotlin (unit-tested). It turns tasks + settings into events:
  REMINDER (offset before due), DUE (at due time, i.e. "still not done"), SNOOZE, MORNING, EVENING.
* `ReminderScheduler` keeps **exactly one alarm** pending, for the earliest next event. When it
  fires, it posts everything due since the last check, then plans the next one. If an alarm was
  late, only the newest event per task is shown (no "due in 30 min" for something already
  overdue). Events older than 6 h are dropped.
* Exact alarms come from `USE_EXACT_ALARM` (granted automatically on Android 13+, which is the
  Nord CE 3 Lite). It falls back to inexact alarms otherwise.
* Notification buttons go to `NotificationActionReceiver` → repository → widget redraws and the
  next alarm is re-planned.

## 6. v3: speed + glass

### Why the widget lagged
v1/v2 used Jetpack Glance. Each tap (tab switch, checkbox, defer):
1. went through Glance's action pipeline, which runs the widget session on **WorkManager**
   (queued background work, which OxygenOS throttles);
2. for taps inside the scrolling list, first launched an **invisible trampoline activity**
   (a collection allows only one shared click template, so Glance uses an activity for it);
3. on a fresh session, ran the **rollover SQL write** and re-queried the database, then
   recomposed and serialised two **progress-ring bitmaps** over Binder.

### What changed
* **Plain RemoteViews + AppWidgetProvider.** A tap is one explicit broadcast to our receiver,
  which builds the RemoteViews and calls `updateAppWidget` right away. No WorkManager, no Compose
  runtime for the widget, no trampoline.
* **Paging instead of a scrolling collection.** Rows are ordinary views, so each ring, row and
  "»" gets its own direct PendingIntent. Page size comes from the real widget height
  (`WidgetPaging`, unit-tested).
* **UI-only taps never touch the database.** Tab, page and "Completed" redraw from an in-memory
  snapshot. Data taps write, then redraw all widgets from one query.
* **Rollover runs once per day per process** (`rolloverIfNeeded`) instead of on every render.
* **Progress ring = 21 vector drawables** (5 % steps), sent as resource ids instead of bitmaps.
* **Colours are resources** (light/night, Material You accent on 12+), resolved by the launcher,
  so dark mode switches without a redraw from us.
* The APK went from 2.6 MB to 1.7 MB.

### Glass
Design canvas: https://claude.ai/artifact/1iHeeaDy76VnwaPQGgwbTT
* **Widget:** a translucent fill, a top highlight gradient and a 1 dp white hairline (layer-list
  drawables). Android doesn't let a widget blur the wallpaper behind it, so translucency is as far
  as it can go. **Frosted** (more opaque, for busy wallpapers) and **Solid** (Material You surface)
  are options in Settings.
* **App:** soft colour blobs from the Material You palette as the backdrop, glass cards
  (translucent fill + gradient hairline + coloured shadow), a sliding glass segmented control,
  an animated progress bar, swipe actions, and an animated settings transition.
* **Sheets:** real blur of the home screen behind the sheet (`FLAG_BLUR_BEHIND`, Android 12+
  when `isCrossWindowBlurEnabled`). Without blur support it falls back to a dim, near-opaque sheet.
* Screenshots rendered off-device with Paparazzi caught two real bugs before shipping. A plain
  `<View>` divider isn't allowed in RemoteViews ("Problem loading widget"), and dark-mode text
  was black on black.

## 7. v4: Liquid Glass

Design canvas: https://claude.ai/artifact/FZ5y5UYKtYZNata2sYi7eY

v3 was generic glassmorphism: frosted, blurred cards everywhere. Apple's **Liquid Glass**
(iOS 26) is a different idea, and v4 follows it.

| Liquid Glass principle | How it's done here |
|---|---|
| Glass is for the **control layer** only; content stays solid | `LiquidScaffold`: the content is recorded as a backdrop, and the tab bar, buttons and "+" float above as siblings. Cards are solid (`contentCard`). |
| **Lensing**: the glass bends what's behind it at its edges | AGSL shader (`LiquidGlass.kt`): a rounded-rect distance field, a circular bevel profile, sampling inward along the edge normal. Blur → lens → vibrancy (×1.6 saturation) via `RenderEffect`, Android 13+. |
| **Clear, not frosted** | 2 dp blur and a light tint (white 22 % / ink 30 % in dark). |
| **Specular highlights** | A rim gradient that is bright top-left, dims along the sides and glints faintly bottom-right, plus a blurred inner glow. |
| **Capsules, concentric radii** | Tab bar 32 dp, selection droplet 27 dp (= 32 − 5 padding); widget 32/20/18 dp. |
| **Fluid, morphing motion** | The selected-tab droplet slides on a spring and stretches by its speed (scaleX up, scaleY down), then settles. |
| No glass on glass | Widget rows sit directly on the glass. Only the moving selection is a lens. |

The refraction approach follows Kyant's Apache-2.0 "Backdrop" library. That library needs
Kotlin 2.3 and Compose 1.10, so a small version written for this project's toolchain is used
instead (about 200 lines). If the GPU rejects the shader, it falls back to blur-only glass.

**Widget limits.** Android doesn't let a widget read the wallpaper's pixels, so it can't refract.
It gets everything else:
- clear body, specular rim, inner glow, refraction band and soft shadow, rendered by
  9-patches generated by `tools/liquid9.py` so the corners stay crisp at any size;
- lens capsules for the selected tab and pager;
- a **wallpaper-adaptive ink colour**, from `WallpaperColors.HINT_SUPPORTS_DARK_TEXT`:
  white text on dark wallpapers, dark text on light ones.

**Frosted** is there for very busy wallpapers. **Solid** follows the system dark mode.

## 8. v5: Idea mode

**Scope (this iteration):** a separate Ideas section in the app, with text or voice ideas. The
widget gets a record button only; ideas are never listed on the widget.

| Piece | Decision |
|---|---|
| Storage | Room table `ideas` (`text`, `audioFile`, `durationMs`, `createdAt`). Migration 2→3 creates it; its SQL is checked against Room's exported schema (`app/schemas/`). Tasks are untouched. |
| Audio | `MediaRecorder`, mono AAC `.m4a` at 64 kbps (about 0.5 MB/min), in `files/ideas/` (private, deleted with the idea). Recordings under 0.7 s are discarded; the limit is 10 min. |
| Recording from the widget | The widget mic opens `RecordIdeaActivity`, a small glass sheet with the home screen blurred behind it, which **starts recording immediately**. Android only lets apps use the microphone from a visible screen, which is why this isn't a background recorder. |
| Never lose an idea | Tapping outside the sheet, pressing Home or turning the screen off while recording all **save** the recording. Only "Discard" throws it away. |
| Permission | `RECORD_AUDIO` is asked for on the first recording. If it's denied, the sheet offers "Open Settings" or "Type instead". |
| App UI | A fifth tab, **Ideas**: a write box, then ideas grouped by day, newest first. Voice ideas have a play/pause button, a progress bar and the duration. Tap an idea to edit it, add a note, or delete it. On this tab the floating button becomes a mic. |
| Playback | One `MediaPlayer` for the screen: starting one note stops the previous one, and it's released when you leave. |

Possible next steps: on-device transcription (Android `SpeechRecognizer`), "turn into task",
search, and tags.

## 9. v6: calm redesign (replaces the glass look)

Why: liquid glass looked impressive but is wrong for a utility. A translucent widget over a busy
wallpaper is the least legible option (Android treats low-contrast text as the lowest widget
quality tier), and a task list gains nothing from refraction.

Research (Things 3, Linear, Notion, TickTick, Android widget guidelines) converged on:
1. **Colour only for meaning** (Things 3 is about 95% neutral).
2. **Chrome recedes, content advances** (Linear: "don't compete for attention you haven't earned").
3. **Restraint over novelty** (Notion).
4. **A plain, fast widget** is what people praise (TickTick).
5. **System theming, contrast and the system corner radius** (Android widget guidelines).

| Area | Change |
|---|---|
| Colour | Priority: red ring = high, amber = medium, else neutral. Amber text = due soon. Red text = overdue / carried over. One accent (Material You). |
| Widget | Solid surface (`wg_bg`, system radius on 12+), text tabs with an underline, flat rows with hairlines, tonal mic + accent add. Progress ring and pills removed ("4 left" replaces the ring). All colours are resources (`c_*`) with Material You overrides in `values-v31`. |
| App | Standard M3: large title, flat list, `NavigationBar` (Today, Upcoming, Someday, Ideas), extended FAB (New task / Record). |
| Done | Moved out of the tab bar into a "Completed · n" row, with an "All completed" screen (30 days, reopen, clear). |
| Sheets | Plain modal bottom sheets over a dim scrim; underlined title field; outlined chips; tonal selection. No blur. |
| Ideas | Flat day-grouped rows, a static waveform per voice note (played part in the accent colour), no decoration icons. |
| Removed | `Glass.kt`, `LiquidGlass.kt`, the widget 9-patches, the wallpaper-adaptive ink code, the widget style picker. All in git history (commit `bad8ff7`). |

## 10. v7: attachments, share-to, history, backup, logo

The full plan, with the case against each choice, is in [V7_PLAN.md](V7_PLAN.md). Summary:

| Feature | How | Why this way |
|---|---|---|
| Attachments | New `attachments` table (migration 3→4, SQL checked against the exported schema by a test). Files are copied into `files/media/{images,videos,audio,files}` with UUID names; FileProvider for open/share. | Copying (not linking) means a deleted gallery photo or a revoked grant can't break a task. Private storage needs no storage permission. |
| Pickers | Photo picker (no permission), `TakePicture` into our FileProvider (no CAMERA permission), in-app audio recorder, `OpenMultipleDocuments`. | Fewest permissions possible. |
| Lifecycle | Picked media is "staged" until the task/idea is saved; cancel deletes it. Deleting a task/idea deletes its files. Recurring tasks hand attachments to the next occurrence (and back on undo). A sweep removes unreferenced files older than 24 h. | No orphaned megabytes. |
| Share-to | `ShareActivity` (dialog) for `SEND`/`SEND_MULTIPLE` of `*/*`. Files are copied immediately (grants are temporary); `file://` is refused. Text-only → Task, media → Idea by default. | Works from every app, and the shared item can be edited before saving. |
| History | Completed tasks kept forever by default (the old 30-day purge would have emptied the calendar). `History` object (pure, tested): counts per day, quartile shading like GitHub, streaks, Monday-first weeks. One Canvas heatmap that opens on the newest weeks; tap a day to filter the list. | Shading by quartiles adapts to how many tasks *you* do. |
| Backup | A zip: `manifest.json` (first, for a quick preview), `data.json`, `files/...`. Restore validates every path against an allow-list (zip-slip safe), refuses newer formats, writes a safety copy, swaps the database in one transaction, then the folders, then re-plans reminders and widgets. Daily WorkManager job into an `OpenDocumentTree` folder keeps 7. | One readable file you own; Drive works through the system picker with no Google sign-in in the app. |
| Auto Backup | `dataExtractionRules`/`fullBackupContent`: database + settings to Google's backup; media only for device-to-device transfer. | Google's backup caps at 25 MB. |
| Logo | Adaptive vector: open ring + check through the gap, strokes only so it doubles as the monochrome (themed) icon and the status-bar icon. | One mark everywhere. |

Lint caught a real crash before release: `SortedSet.reversed()` only exists on Android 15.

## 5. Roadmap: what else is worth adding

Ranked by value for a daily todo widget:

1. **Home-screen widget for a single list or tag** (Work / Home), with tags or projects on tasks.
2. **Subtasks / checklist** inside a task, with progress "2/5" shown on the row.
3. ~~Backup & restore~~ (done in v7). Next: sync between devices.
4. ~~Stats / history~~ (History calendar and streaks in v7). Next: a "most deferred" list and a weekly review.
5. **Location reminders** ("when I reach office").
6. **Voice quick add** from the widget mic button (Android speech recognizer → QuickParse).
7. **Quick Settings tile + app shortcut** ("New task" from long-pressing the app icon).
8. **Focus timer (Pomodoro)** started from a task.
9. **Smart reschedule**: suggest spreading overdue tasks over the next days instead of piling them onto today.
10. **Wear OS tile / complication** for the next task.
