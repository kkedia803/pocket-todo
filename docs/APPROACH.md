# Pocket Todo: approach

Sections 1 to 3 describe the app as it is now. Section 4 is the roadmap, and section 5 is the design history,
including choices that were later replaced.

Runs on Android 8.0 (API 26) and newer. First built and tested on a OnePlus Nord CE 3 Lite.

## 1. Behaviour rules

**Task states:** `ACTIVE` (has a date), `DONE`, `INACTIVE` (Someday, no date).

| Action | Result |
|--------|--------|
| Add | `ACTIVE` for the chosen date (Today by default), or `INACTIVE` if "Someday" is picked |
| Complete | `DONE`, and kept in History. A repeating task creates its next occurrence and hands it the attachments. |
| I did this yesterday | Completes the task with yesterday's date |
| Un-complete | `ACTIVE` again, today or on its later date. The next occurrence it created is removed if still open. |
| Defer | Moves to the chosen date (**»** means tomorrow). `deferCount` goes up and the carried-over count resets. |
| Move to Someday | `INACTIVE`, date cleared |
| **Day rollover** | Every `ACTIVE` task dated before today moves to today, and `rolloverCount` goes up by the days missed |

Completed tasks are kept forever by default. In Settings → History and data the limit can be set to 1 year,
90 days or 30 days, and older ones are then deleted at rollover.

**Sort order (open tasks):** priority high to low, then earliest due time, then most carried-over, then oldest.
Tasks completed today come after the open ones.

## 2. Architecture

```
Home-screen widget (RemoteViews)        App (Jetpack Compose)
        │ broadcast per tap                   │
        ▼                                     ▼
  TodoWidgetReceiver ──────────────▶  TaskRepository  ── all task rules
                                              │  after every write: redraw widgets,
                                              │  drop outdated reminders, plan the next alarm
                                              ▼
                                      Room database (tasks, ideas, attachments)

DayChangeReceiver ← midnight alarm, boot, app update, time or time-zone change
```

**Tech choices**

* **Plain RemoteViews and `AppWidgetProvider`** for the widget, for speed (see v3 below). Long lists are
  split into pages.
* **Room.** Rollover is a single SQL `UPDATE`. The schema is exported to `app/schemas/`, and every schema
  change needs a migration.
* **Jetpack Compose (Material 3)** for the app and its dialogs.
* **WorkManager** for backups.
* **No internet permission.**

**Surviving battery savers.** Some phone makers stop background apps and delay or drop alarms, so the app
doesn't rely on the midnight alarm alone. Rollover also runs when the widget is redrawn or the phone starts,
and running it twice does no harm.

| Folder | Responsibility |
|--------|----------------|
| `data/` | Room entities and DAOs, `TaskRepository`, `QuickParse`, search, history stats |
| `widget/` | Widget receiver, renderer, paging, per-widget state |
| `notify/` | Reminder planning, the single "next alarm" scheduler, notifications |
| `scheduling/` | Midnight alarm and system-event receiver |
| `ideas/`, `media/`, `share/` | Ideas and voice recorder, attachments, share target |
| `backup/` | Backup format, restore, daily backup job |
| `ui/` | Welcome, home, History, Search, Settings, task editor, theme |

## 3. Reminders

* `ReminderPlanner` is pure Kotlin. It turns tasks and settings into events: REMINDER (before the due time),
  DUE (still not done), SNOOZE, MORNING and EVENING.
* `ReminderScheduler` keeps **exactly one alarm** pending, for the earliest next event. When it fires, it
  posts everything due since the last check, then plans the next one. If an alarm was late, only the newest
  event per task is shown. Events older than 6 hours are dropped.
* Exact alarms come from `USE_EXACT_ALARM`, granted automatically on Android 13 and newer. Without it the
  app falls back to inexact alarms.
* Notification buttons go to `NotificationActionReceiver`, then the repository.
* A reminder is removed once its task is done, moved, rescheduled, snoozed or deleted.

## 4. Roadmap: what else is worth adding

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

## 5. Design history

Versions v1 to v7 were built under the app's earlier name, Todo Widget. These notes record what was decided
at each step. Some of it has since been replaced, so sections 1 to 3 are the reference for current behaviour.

v1 used Jetpack Glance for the widget; v3 explains why that changed.

### Research before v1: what good todo widgets do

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

### v2: redesign + notifications

Key decisions:

* **Priority lives in the checkbox ring** (colour + stroke weight), not a separate bar. One less
  element per row, and it can be read without relying on colour alone.
* **Tabs instead of tap-the-title**, so you can see that the other lists exist.
* **Big date + progress ring** header, so the widget also works as a glance at "how's today going".
* **Due soon / Overdue chips**. Text is static (no "in 35 min" countdown), because widgets only
  redraw on events and a countdown would go stale.
* **Completed tasks collapse** into one row, so finished work doesn't push open tasks off screen.
* **Three sizes**: 4×1 shows only the most urgent task, 2×2 a compact list, 4×3+ everything.

### v3: speed + glass

#### Why the widget lagged
v1/v2 used Jetpack Glance. Each tap (tab switch, checkbox, defer):
1. went through Glance's action pipeline, which runs the widget session on **WorkManager**
   (queued background work, which OxygenOS throttles);
2. for taps inside the scrolling list, first launched an **invisible trampoline activity**
   (a collection allows only one shared click template, so Glance uses an activity for it);
3. on a fresh session, ran the **rollover SQL write** and re-queried the database, then
   recomposed and serialised two **progress-ring bitmaps** over Binder.

#### What changed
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

#### Glass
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

### v4: Liquid Glass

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

### v5: Idea mode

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

### v6: calm redesign (replaces the glass look)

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

### v7: attachments, share-to, history, backup, logo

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
| Logo | Adaptive vector: open ring + check through the gap, strokes only so it doubles as the monochrome (themed) icon and the status-bar icon. | One mark everywhere. Since replaced by the stacked stones, see [LOGO.md](design/LOGO.md). |

Lint caught a real crash before release: `SortedSet.reversed()` only exists on Android 15.
