# Pocket Todo

**An offline to-do list that lives on your Android home screen.** Add, finish and move tasks from the widget
without opening the app. No account, no ads, no internet permission. Free and open source.

**[Download the latest APK](https://github.com/kkedia803/pocket-todo/releases)** · Android 8.0 or newer · **Beta**

<p>
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_WidgetScreenshotTest_light_light.png" width="200" alt="Home-screen widget in three sizes">
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_AppScreenshotTest_home.png" width="200" alt="Today's tasks">
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_V7ScreenshotTest_history.png" width="200" alt="History calendar">
  <img src="app/src/test/snapshots/images/io.github.kkedia803.pockettodo.screens_V7ScreenshotTest_ideasWithMedia.png" width="200" alt="Ideas with attachments">
</p>

## Why Pocket Todo

- **The widget does the daily work.** Tick off, postpone and add tasks right from the home screen.
- **Nothing gets lost overnight.** Unfinished tasks carry over to the next day on their own.
- **Type the way you talk.** `Pay bill tomorrow 6pm !high` becomes a task with a date, time and priority.
- **Private by design.** The app can't go online, so your tasks aren't sent to us or anyone else by the app.
- **Your data stays yours.** Back up everything to a `.zip` in a place you choose.

It's a young app. Please [keep backups](#backup-and-restore) and [tell me what breaks](#feedback).
There's no iPhone version and no sync between devices.

## Install

1. On your phone, open [Releases](https://github.com/kkedia803/pocket-todo/releases) and pick the newest one.
2. Under **Assets**, download the `pocket-todo-v….apk` file and open it.
3. If Android asks, allow **Install unknown apps** for your browser or file manager. If Play Protect warns you,
   tap **More details → Install anyway**.
4. Add the widget: long-press the home screen → **Widgets** → **Pocket Todo**. Or use
   **Settings → Appearance → Add widget to home screen** in the app.

**Updating:** install the newer APK over the old one. Your tasks stay.

**Coming from the older Todo Widget app?** Make a backup there (Backup → Back up now), install Pocket Todo,
use **Settings → Backup and restore → Restore from backup**, check your tasks, then uninstall the old app.

### If reminders arrive late

Some phone makers (Xiaomi, OnePlus, Samsung, Oppo, Vivo, Huawei and others) stop background apps to save battery.

1. Allow notifications, and **Alarms and reminders** (the app asks once a task has a time, and
   **Settings → Reminders** shows it until it's allowed).
2. In Android's settings, open **Apps → Pocket Todo → Battery** and allow background activity (the wording
   varies: *Unrestricted*, *Don't optimise*, *Auto-launch*). **Settings → Help and feedback** in the app
   opens this page, and **Reminders arriving late?** shows the steps for your phone
   (from [dontkillmyapp.com](https://dontkillmyapp.com)).

## Features

### Home-screen widget
- **Three sizes:** a full list (4×3 or larger), a compact 2×2, and a one-line 4×1 "next up". Resize it freely.
- **Tabs:** Today, Upcoming (grouped by day) and Someday. Each widget remembers its own tab.
- **Tap the ring** to finish a task. Tap **✓ n** to show what you finished, and a ticked circle to undo.
- **»** moves a task to tomorrow. **+** opens quick add. **🎤** records a voice idea.
- **Colour only where it means something:** orange is high priority and yellow is carried over. Red text means overdue.
- Long lists split into pages (**‹ ›**) instead of scrolling.
- The widget is always dark, so it reads well on any wallpaper.

### Tasks
- **Quick add understands plain text.** Type `Pay bill tomorrow 6pm !high` and it picks up the date, time and priority, then shows what it understood before you save.
  - Dates: `today`, `tonight`, `tomorrow` / `tmrw`, weekday names, `next week`, `someday`
  - Times: `6pm`, `18:30`, `at 9`
  - Priority: `!high` `!med` `!low` (or `!!!` `!!` `!`)
  - Repeats: `daily`, `weekdays`, `weekly`, `monthly`, `every 2 weeks`, `every other day`, `every tue and thu`
- **Custom repeats:** every so many days, weeks or months, or on the weekdays you choose.
- **Search:** tap the magnifying glass to find a task, finished or not, or an idea by any words in it.
- **Forgot to tick something off?** Open the task and tap **I did this yesterday**.
- **Each task can have** a due time, a reminder, a priority, a repeat, notes and attachments.
- **Carry-over:** anything unfinished moves to the next day. "Carried over 2 days" and "Deferred 3×" show what keeps slipping.
- **This week at a glance:** tap a day in the date bar to see what's planned, or what you finished.
- **Light, dark or system theme:** choose in Settings → Appearance.
- **Two list styles:** rows filled with colour (orange for high priority, yellow for carried over), or a plain list.
- **In the app:** swipe a task right to finish it, or left (or tap **»**) to move it to tomorrow.

### Ideas
A separate tab for thoughts that aren't tasks yet.
- Type an idea, or tap the mic button to speak one. Voice ideas play back in the list with a waveform.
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
Open the **Calendar** tab.
- **A GitHub-style calendar:** each day is shaded by how many tasks you finished. Tap a day to see only that day.
- **Stats:** total completed, current streak, best streak and your busiest day. Switch between the past year and each calendar year.
- **A list of everything you've finished, by day.** Tap a ring to reopen a task.
- Completed tasks are kept forever. You can change that in Settings → History and data.

### Backup and restore
Open it from Settings → Backup and restore.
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

Turn each one on or off and change its time in Settings → Reminders. A reminder missed while the phone was off still arrives after it starts up, as long as it's less than 6 hours old.

## Privacy and permissions

Tasks, ideas, attachments, recordings and settings are kept in the app's private storage. There are no ads,
analytics, accounts or online service. Two things can move a copy off your phone, both under your control:

- **Android's own backup** can include the database and settings, depending on your device settings. A direct
  phone-to-phone transfer can also include media.
- **Your ZIP backups** go to the folder or provider you choose. They contain readable data and media, so keep
  them somewhere you trust.

Opening or sharing an attachment with another app gives that app access to that item. The full text is in the
[privacy policy](PRIVACY.md).

| Permission | Why |
|---|---|
| Notifications (asked) | Reminders, morning plan and evening check-in |
| Microphone (asked, optional) | Voice ideas and audio attachments |
| Alarms and reminders (you allow it) | Reminders at the exact minute. Without it they may be late |
| Run at startup | Restore reminders after a restart |

No internet, storage, camera or location permission. Android's WorkManager library adds some standard
background-work permissions, such as wake lock and network state.

## Feedback

- In the app: **Settings → Help and feedback**, then email or GitHub.
- [Open an issue](https://github.com/kkedia803/pocket-todo/issues) for bugs and ideas.
- Or email [kkdev011@gmail.com](mailto:kkdev011@gmail.com).

For a bug, say your phone model, Android version and what you did just before it happened.

---

## For developers

**Stack:** Kotlin, Jetpack Compose (Material 3), Room and WorkManager (backups). The widget uses plain
`RemoteViews` rather than Glance, for speed.

### Build and run

You need JDK 17 or newer and Android SDK Platform 35. Open the project in Android Studio, or set `sdk.dir` in
`local.properties` and run:

```bash
git clone https://github.com/kkedia803/pocket-todo.git
cd pocket-todo
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

A debug build is signed with a different key from the released APK, so Android won't install one over the
other. Back up and uninstall first.

### Tests

```bash
./gradlew verifyPaparazziDebug lintDebug    # what to run before a pull request
./gradlew recordPaparazziDebug              # re-render screenshots after an intended visual change
```

Unit tests, Robolectric tests and Paparazzi screenshot tests all run without a phone or emulator. The
screenshots in this README come from them.

### Project layout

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
└── ui/          Welcome, main screen, History, Settings, task sheets, theme
```

### Contributing

Issues and pull requests are welcome. For anything large, open an issue first. Please:

- keep the app offline, with no accounts, ads or tracking;
- add a test for a behaviour change, and include updated screenshots for a visual one;
- add a Room migration for any database schema change. Never use a destructive migration.

### Docs

- [Release guide](docs/RELEASE.md): signing and publishing
- [Approach](docs/APPROACH.md): behaviour rules, architecture and reasoning
- [Reliability fixes](docs/RELIABILITY_FIXES.md): known limits and what still needs checking on real phones
- [Google Play review](docs/PLAY_STORE_REVIEW.md) and [fix plan](docs/PLAY_FIXES.md)

---

## Licence

[MIT](LICENSE). Free to use, copy, modify and share. There's no warranty, so keep your own backups. The app
name "Pocket Todo" and its logo aren't covered by the licence: if you publish a modified version, please give it
a different name.
