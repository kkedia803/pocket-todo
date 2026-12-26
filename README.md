# Pocket Todo: offline to-do app and home-screen widget for Android

A to-do list that lives on your home screen. You can add, finish and move tasks from the widget without
opening the app. Unfinished tasks carry over to the next day on their own. There's also a place
for ideas (typed or spoken), photos and files on any task, a history calendar of what you've done,
and backups you control.

Pocket Todo works offline and keeps its database and media in app storage. Android can back up tasks and settings,
and you can export a backup to a location you choose. There's no account, no ads and no internet permission.

Requires Android 8.0 or newer.

<p>
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_WidgetScreenshotTest_light_light.png" width="200" alt="Widget">
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_AppScreenshotTest_home.png" width="200" alt="App home">
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_V7ScreenshotTest_history.png" width="200" alt="History calendar">
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_V7ScreenshotTest_ideasWithMedia.png" width="200" alt="Ideas with attachments">
</p>

---

## Features

### Home-screen widget
- **Three sizes:** a full list (4×3 or larger), a compact 2×2, and a one-line 4×1 "next up". Resize it freely.
- **Tabs:** Today, Upcoming (grouped by day) and Someday. Each widget remembers its own tab.
- **Tap the ring** to finish a task. Finished tasks fold into **Completed · n**; tap a ticked ring to undo.
- **»** moves a task to tomorrow. **+** opens quick add. **🎤** records a voice idea.
- **Colour only where it means something:** a red ring is high priority and an amber ring is medium. Amber text means due soon, and red text means overdue or carried over.
- Long lists split into pages (**‹ 1/2 ›**) instead of scrolling, so every tap responds instantly.
- Uses your phone's theme colours (Material You) and follows dark mode.

### Tasks
- **Quick add understands plain text.** Type `Pay bill tomorrow 6pm !high` and it picks up the date, time and priority, then shows what it understood before you save.
  - Dates: `today`, `tonight`, `tomorrow` / `tmrw`, weekday names, `next week`, `someday`
  - Times: `6pm`, `18:30`, `at 9`
  - Priority: `!high` `!med` `!low` (or `!!!` `!!` `!`)
  - Repeats: `daily`, `weekdays`, `weekly`, `monthly`, `every 2 weeks`, `every other day`, `every tue and thu`
- **Custom repeats:** every so many days, weeks or months, or on the weekdays you choose.
- **Forgot to tick something off?** Open the task and tap **I did this yesterday**.
- **Each task can have** a due time, a reminder, a priority, a repeat, notes and attachments.
- **Carry-over:** anything unfinished moves to the next day. "Carried over 2 days" and "Deferred 3×" show what keeps slipping.
- **In the app:** swipe a task right to finish it, or left to move it to tomorrow.

### Ideas
A separate tab for thoughts that aren't tasks yet.
- Type an idea, or tap **Record** to speak one. Voice ideas play back in the list with a waveform.
- The widget mic opens a small recorder over your home screen and starts recording at once.
- Ideas are only shown in the app, not on the widget.

### Photos, video, audio and files
- Attach them to any task or idea from the gallery, the camera, a quick audio recording, or any file.
- Copies are kept inside the app in `media/images`, `media/videos`, `media/audio` and `media/files`. Deleting the original from your gallery doesn't break the task.
- Tap to open. Long-press to share it, open it in another app, or remove it.
- No storage or camera permission is needed.

### Save to Pocket Todo (share from any app)
Share a photo, video, PDF, link or text from any app and pick **Save to Pocket Todo**.
- Choose **Idea** or **Task**. For a task, also choose Today, Tomorrow or Someday.
- Edit the text before saving. You can share several files at once.

### History
Open it with 🕘 at the top of the app.
- **A GitHub-style calendar:** each day is shaded by how many tasks you finished. Tap a day to see only that day.
- **Stats:** total completed, current streak, best streak and your busiest day. Switch between the past year and each calendar year.
- **A list of everything you've finished, by day.** Tap a ring to reopen a task.
- Completed tasks are kept forever. You can change that in ⚙ → History.

### Backup and restore
Open it from ⚙ → Backup.
- **Back up now:** saves one verified `.zip` with tasks, history, ideas, attachments, voice notes and settings. Save it to a phone folder or to a document provider such as Google Drive, if installed.
- **Automatic daily backup:** saves into a folder you choose and keeps the last 7.
- **Restore:** shows what's in the backup and asks before replacing anything. Your current data is saved first, so **Undo last restore** can bring it back.
- Android cloud backup covers the database and settings. The ZIP includes media and voice notes. Direct device-to-device transfer can also include those files.
- Attachments are limited to 500 MiB per file and 20 files per share. Backups support up to 10,000 files and 4 GiB of uncompressed data.

### Reminders
| When | Notification | Buttons |
|---|---|---|
| Before the due time (30 min by default, set per task) | "Due soon · Due at 6:00 PM" | Mark done · Snooze 15 min · Tomorrow |
| At the due time, if still open | "Still not done" | Mark done · Snooze 1 h · Tomorrow |
| Morning plan (8:00) | "7 tasks today · 2 carried over" | Plan my day |
| Evening check-in (20:00) | "3 tasks still open" | Review · Move all to tomorrow |

Turn each one on or off and change its time in ⚙ → Notifications. A reminder missed while the phone was off still arrives after it starts up, as long as it's less than 6 hours old.

---

## Install

### Use the APK
1. Open [GitHub Releases](https://github.com/kkedia803/pocket-todo/releases) on your phone and choose a release or prerelease.
2. Under **Assets**, download the `pocket-todo-v…apk` file and open it. Allow **Install unknown apps** for your browser or file manager if Android asks.
3. To update, install the newer APK from the same Releases page over your current GitHub release.

If you use the older **Todo Widget** app, make a ZIP from its Backup settings, install Pocket Todo, and restore the ZIP there.

### Build it yourself
You need JDK 17+ and Android SDK Platform 35 (set `sdk.dir` in `local.properties`, or open the project in Android Studio).

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

See the [release guide](docs/RELEASE.md) for signing and publishing.

### Add the widget
Long-press the home screen → **Widgets** → **Pocket Todo**, then drag it onto the screen. You can also tap the widget icon at the top of the app.

### Reminders on phones that close background apps (recommended)
Some phone makers (OnePlus, Xiaomi, Samsung, Oppo, Vivo, Huawei and others) stop background apps to save battery. The
widget always shows the right day anyway, but for reminders to arrive on time:
1. Allow notifications when the app asks.
2. **Settings → Apps → Pocket Todo → Battery → Allow background activity** (the wording varies: *Unrestricted*,
   *Don't optimise*, *Auto-launch*). ⚙ → Battery and background in the app opens this page, and
   **Reminders arriving late?** opens the steps for your phone's maker (from [dontkillmyapp.com](https://dontkillmyapp.com)).

---

## Permissions

| Permission | Why |
|---|---|
| Notifications | Reminders, morning plan and evening check-in |
| Alarms (exact) | Reminders at the exact minute, and the midnight carry-over |
| Microphone | Voice ideas and audio attachments (asked only when you record) |
| Run at startup | Re-plan reminders after the phone restarts |

A foreground-service (data sync) permission lets a large backup finish, with a notification while it runs.

There's no internet, storage, camera or location permission. WorkManager supplies wake-lock, network-state, and foreground-service permissions for background work.

## Privacy

Tasks, ideas, attachments, audio recordings and settings are stored in Pocket Todo's private app storage. The app has no ads, analytics, accounts, or its own online service. Android's system backup can include the database and settings according to your device settings. Direct Android device transfer can also include media.

Manual and automatic ZIP backups go to the folder or document provider you select. A ZIP contains readable task data and media, so keep it somewhere you trust. Opening or sharing media with another app gives that app access to the item you choose.

---

## For developers

**Stack:** Kotlin, Jetpack Compose (Material 3), Room, WorkManager (only for the daily backup). The widget uses plain `RemoteViews` for speed, not Glance.

```
app/src/main/java/io/github/kkedia803/pockettodo/
├── data/        Room entities, DAOs and migrations; TaskRepository (all task rules); QuickParse; History stats
├── widget/      Widget receiver (taps), renderer (RemoteViews), paging, per-widget state
├── notify/      Reminder planning (pure), the single "next alarm" scheduler, notifications
├── scheduling/  Midnight alarm, boot and time-change handling
├── ideas/       Ideas tab and the voice recorder
├── media/       Attachment storage, import, thumbnails, viewer and picker UI
├── share/       "Save to Pocket Todo" share target
├── backup/      Backup format (zip + JSON), backup/restore, daily backup job
└── ui/          Main screen, History, Settings, task sheets, theme
```

```bash
./gradlew verifyPaparazziDebug    # unit tests and screenshot comparison
./gradlew recordPaparazziDebug    # re-render screenshots into app/src/test/snapshots/images/
./gradlew lintDebug
```

The screenshots in this README are rendered by those tests (Paparazzi) without a device.

**Docs:**
- [docs/APPROACH.md](docs/APPROACH.md): research, behaviour rules, architecture, the reasoning behind each version, and the roadmap
- [docs/V7_PLAN.md](docs/V7_PLAN.md): the plan for attachments, sharing, history and backup, with the case against each choice
- [docs/APP_BLUEPRINT.md](docs/APP_BLUEPRINT.md): a brief for building a similar offline app and widget

---

## Licence

[MIT](LICENSE). Free to use, copy, modify and share. There's no warranty, so keep your own backups. The app
name "Pocket Todo" and its logo aren't covered by the licence: if you publish a modified version, please give it
a different name.
