# App blueprint: offline Android app + home-screen widget

Give this brief to a new Claude Code session along with your app idea. It describes **how**
the app is built and how it should look and behave. **What** it does comes from your idea.
(Reference implementation: this repo, `kkedia803/Widget`.)

## Product principles
- **Offline-first and private.** All data stays on the phone. No account, login, server,
  analytics or network permission.
- **The widget is the main way in.** The common actions take one tap on the home screen.
  The app is for details, history and settings.
- **Fast.** Every tap gives feedback immediately. Never use slow background-job frameworks
  on the tap path.
- **Reliable on aggressive Android skins** (OnePlus/OxygenOS, Xiaomi). Work that runs on a
  schedule must still give correct results if the system kills it. Re-check whenever
  anything draws.
- **Target:** any Android 8.0+ phone (minSdk 26), developed first on a OnePlus Nord CE 3 Lite. Test on more than one maker.

## Tech stack
- Kotlin, Gradle (Kotlin DSL), single `:app` module, package-by-feature
  (`data/`, `widget/`, `notify/`, `scheduling/`, `media/`, `share/`, `backup/`, `ui/`).
- **Room** for storage (KSP). Write a **real migration for every schema change** so users
  never lose data on update.
- **Jetpack Compose + Material 3** for the app UI.
- A single **repository** class holds all business rules. After every write it calls
  `onChanged()`, which redraws all widgets and re-plans alarms.
- Keep logic (filtering, sorting, labels, parsing, scheduling) in **pure Kotlin objects**
  with JUnit tests.

## Widget (important: lessons learned)
- **Plain `RemoteViews` + `AppWidgetProvider`. Do not use Jetpack Glance.** Glance sends taps
  through WorkManager and trampoline activities, which felt laggy on OxygenOS.
- Each tap is an explicit broadcast to the provider. Handle it with `goAsync()` and a
  coroutine, then call `updateAppWidget` immediately.
- Changes that only affect the UI (switching tabs or pages, expanding a section) re-render
  from an **in-memory snapshot** without touching the database.
- **Pages instead of a scrolling list**, so every row gets its own direct PendingIntents. Work
  out the page size from the real widget height (`OPTION_APPWIDGET_MAX_HEIGHT`).
- **Responsive layouts** chosen by size: 4×1 "next up", 2×2 compact, 4×3+ full.
- **Colours as resources.** `setBackgroundResource` and layout colours resolve in the launcher, so
  dark mode just works. For colours that change at runtime, use
  `RemoteViews.setColorStateList(id, "setTextColor", @ColorRes)` on Android 12+.
- **RemoteViews only allow certain view classes.** A plain `<View>` breaks the widget with
  "Problem loading widget". Use `ImageView`/`FrameLayout`/`LinearLayout`/`TextView`.
- **No bitmaps over Binder.** Use vector drawable resources whose colours are colour resources
  (for example one ring drawable per priority).
- Keep the provider class name stable across versions, or the widgets users have already
  placed will break.
- Provide a widget picker preview (`previewLayout`), a description, `targetCellWidth/Height`,
  and an in-app "Add widget" button (`requestPinAppWidget`).

## Scheduling and notifications
- **Day-change work** (rollover, resets, streaks): run it lazily and make it idempotent. Do it
  on every widget render and every app open, plus a midnight alarm, `BOOT_COMPLETED`,
  `TIME_SET` and `TIMEZONE_CHANGED`.
- **Reminders:** one "next alarm" design. A pure planner computes the next event, and only a
  single exact alarm (`USE_EXACT_ALARM`) is pending at any time. When it fires, post
  everything due since the last check, skipping events more than 6 hours old, then plan the
  next alarm.
- **Notification channels**, and action buttons handled by a receiver (for example
  done / snooze / later).
- Ask for `POST_NOTIFICATIONS` on Android 13+ at the moment it's needed.
- Settings include a shortcut to the app's battery settings ("Allow background activity" on
  OnePlus).

## Design language: calm utility
(Researched against Things 3, Linear, Notion, TickTick and Android's widget guidelines. An earlier
Liquid Glass version felt gimmicky for a utility and is in git history, commit `bad8ff7`.)
- **Colour means something.** Neutral text and surfaces. One accent, used only for the primary
  action and the active tab. Semantic colour only where it carries information: for example
  red/amber ring = priority, amber text = due soon, red text = overdue.
- **Solid, system-themed surfaces.** Material 3, dynamic colour on Android 12+ (Compose
  `dynamicLightColorScheme`; widgets use `@android:color/system_*` resources), light and dark.
  No glass, blur, gradients or shadows on content.
- **Standard structure.** Large title, flat list rows with hairline dividers (no card boxes),
  a Material `NavigationBar` with at most four destinations, an extended FAB for the primary
  action, and standard modal bottom sheets over a plain dim scrim.
- **Widget** is an opaque surface so text is legible on any wallpaper. It fills the launcher
  grid and uses the launcher's own corner radius (`@android:dimen/system_app_widget_background_radius`
  on 12+). Tabs are plain text with an underline. All colours come from colour **resources**
  (not set from code), so dark mode and the wallpaper theme apply with no redraw.
- **Touch targets ≥ 44dp, text contrast ≥ 4.5:1.** Rare things (history, clear all) go behind a
  quiet "Completed" row or a settings page, not into the tab bar.
- Nice touches: swipe actions on rows, a natural-language quick-add field that shows what it
  understood as chips, and an empty state for every list.

## Data you must not lose
- **Media:** copy anything the user attaches or shares into private storage, in one folder per
  kind (`media/images`, `media/videos`, `media/audio`, `media/files`), and serve it through a
  FileProvider. Delete files with their owner, and sweep orphans.
- **Backup:** one zip the user owns (`manifest.json` + `data.json` + files), written through the
  Storage Access Framework, so Drive works with no sign-in. Restore validates paths, keeps a
  safety copy and swaps everything in one transaction. Daily auto-backup with WorkManager, which
  is fine here because it is off the tap path.
- Set `dataExtractionRules` so Android's own backup carries the database and settings.
- Keep history (completed items) unless the user chooses otherwise. It is what stats and
  calendars are built on.

## Icon
- An adaptive icon made of strokes only, so the same vector is the themed (monochrome) icon.
  Use the same mark, cropped to its safe zone, for the notification icon.

## Quality checks
- JUnit tests for all pure logic.
- **Paparazzi screenshot tests** render the real widget RemoteViews (on a sample wallpaper)
  and the Compose screens without a device. Look at them before shipping: they caught real
  bugs.
- Lint with 0 errors. Lint's NewApi check catches newer-JDK methods such as `SortedSet.reversed()`
  that crash on older Android. Release build with R8 minification.
  - The release build is signed with the same debug key each time, so a new APK installs
    over the old one and keeps the data.
- Bump `versionCode` every release.

## Deliverables in every session
- Research the domain first, then write `docs/APPROACH.md` covering the feature research,
  behaviour spec, architecture and roadmap.
- A README with build and install steps and the battery tip for phones that close background apps.
- Commit and push to the session branch, and send the release APK file in chat.
