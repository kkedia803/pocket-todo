# Todo Widget: Research & Approach

Target device: OnePlus Nord CE 3 Lite (OxygenOS 13/14, Android 13/14, 1080×2400, Material You supported).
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

### OnePlus / OxygenOS specifics

* **Aggressive battery management.** OxygenOS kills background work and can delay or drop
  alarms. A widget that depends *only* on a midnight alarm to roll tasks over will sometimes show
  yesterday's list. **Approach:** rollover is *lazy and idempotent*. It runs on every widget
  render, every app open and every system time change, as well as from the midnight alarm. If
  every scheduled job is killed, the first time anything draws the widget it is still correct.
* The OnePlus launcher supports resizing and pinning widgets from the app ("Add widget" button).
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

## 4. Roadmap (v2 ideas)

1. Per-task reminders (needs the `POST_NOTIFICATIONS` + `SCHEDULE_EXACT_ALARM` permissions)
2. Natural-language quick add (`tomorrow`, `!high`, `every monday`)
3. Subtasks
4. Backup/export to JSON, then sync
5. Streak stats for recurring tasks
