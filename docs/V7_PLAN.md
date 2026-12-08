# v7 plan: backup, media, share-to, history, logo

Written before implementation. Each feature has the approach, then the case **against** it and
what changed because of that.

Constraints carried over from the blueprint: offline, private (no login, no server, no network
permission), fast widget, calm design, data never silently lost.

---

## 1. Backup (to a phone folder or Google Drive)

### Research
- **Storage Access Framework (SAF).** The system "save file" picker (`ACTION_CREATE_DOCUMENT`)
  lets the user choose *any* location: phone storage, an SD card, or Google Drive (Drive is a
  document provider). No Drive API, no sign-in, no internet permission in our app.
- **Folder access** (`ACTION_OPEN_DOCUMENT_TREE`) with a persistable permission lets an app write
  to a chosen folder later without asking again. Drive does not reliably offer folder ("tree")
  access, so scheduled backups can only target local folders.
- **Android Auto Backup** (`allowBackup`) already copies app data to a hidden folder in the user's
  Google Drive, free, but **capped at 25 MB per app**. Over the cap, the system skips the cloud
  backup.

### Approach
- **One self-contained `.zip` per backup:**
  - `manifest.json`: format version, app version, date, counts.
  - `data.json`: tasks, ideas, attachments, settings.
  - Every media file, under the same folder layout as in the app.
  - Streamed with `ZipOutputStream`, so a large video never has to fit in memory.
- **Back up now:** the system save dialog with a suggested name
  (`todo-backup-2026-12-08.zip`). Pick Drive to back up to Drive.
- **Automatic backups (optional):** pick a phone folder once. A daily WorkManager job writes a new
  zip there and keeps the newest 7.
- **Android Auto Backup rules:** include the database and settings, **exclude media**, so the
  automatic Google backup stays under 25 MB and keeps working. Tasks and ideas then come back
  automatically on a new phone; media comes back from your zip.
- **Restore:** pick a zip → show what's inside (date, counts) → confirm → the app first saves a
  safety copy of the current data → replace everything in one database transaction → copy media
  back → re-plan reminders and redraw widgets.

### Against
- *"Use the Google Drive API for real automatic Drive backups."* That needs Google sign-in, an
  OAuth client, internet permission and token handling, which breaks the offline/private
  principle for one convenience. **Kept SAF.** Drive works for manual backups, and Android Auto
  Backup already puts the essentials in Drive automatically.
- *Restore replaces everything, so one wrong tap wipes data.* **Mitigated:** a confirm dialog with
  the backup's date and counts, plus a safety copy saved inside the app before restoring (and
  "Undo restore" uses it).
- *A malicious or corrupt zip could write outside the app folder ("zip slip").* **Mitigated:**
  every entry path is validated against an allow-list of folders; anything else is skipped, and
  the format version is checked.
- *Backups with videos get big.* Accepted. Settings show how much space media uses per type, and
  the automatic job keeps only 7 copies.
- *Doing the work in the midnight receiver.* Rejected: receivers get about 10 s, too short for
  big media. WorkManager is the right tool here (it's off the widget's tap path, so the earlier
  "no WorkManager" speed rule still holds).

---

## 2. Images, video, audio and files on tasks and ideas

### Approach
- **New table `attachments`:** owner (task or idea + id), kind (image / video / audio / file),
  file name, MIME type, original name, size, duration. Room migration 3→4, checked against
  Room's exported schema.
- **Dedicated folders** in private app storage:
  `files/media/images`, `files/media/videos`, `files/media/audio`, `files/media/files`.
- **Add from:**
  - Gallery (photo picker, no permission needed)
  - Camera (system camera app, no camera permission needed)
  - Record audio (reuses the idea recorder)
  - Any file (system file picker)
- Files are **copied** in, so they keep working even if the original is deleted.
- **Showing:**
  - A strip of thumbnails / chips in the task sheet, the quick-add sheet and on idea rows.
  - A paperclip count on task rows.
  - Photos open full screen with pinch-zoom.
  - Audio plays inline.
  - Videos and other files open in your usual app (via a secure `FileProvider` link).
- **Deleting** a task or idea deletes its files. For recurring tasks, attachments move along to the
  next occurrence, and move back if you undo.

### Against
- *"Store in a public folder (Pictures/Todo) so the gallery sees them."* Then other apps can
  delete or edit them, the gallery fills with task photos, and Android's scoped-storage rules add
  permissions and edge cases. **Kept private storage.** Each attachment has "Open with / Share"
  to get a copy out, and backups contain everything.
- *Private storage is deleted on uninstall.* True. That's what the backup is for; the settings
  page says so.
- *Copying doubles storage for big videos.* Accepted for reliability: links to other apps' files
  break when those files move or permissions expire. Sizes are shown.
- *"Add an image library (Coil) for thumbnails."* It's a reasonable choice, but for small fixed
  thumbnails a 60-line loader (downsampled decode + system video frame + memory cache, off the
  main thread) avoids a dependency. **Own loader.**
- *Thumbnails on the widget.* Rejected. Images in widgets travel as bitmaps (slow, the thing we
  removed in v3), and they'd clutter a calm widget.

---

## 3. Share to Todo

### Approach
- The app appears in Android's share sheet for **text, images, video, audio and any file**,
  single or multiple (`SEND` / `SEND_MULTIPLE`).
- **A "Save to Todo" sheet:**
  - Choose **Idea or Task**.
  - Edit the text (prefilled from what was shared).
  - For tasks, pick When (Today / Tomorrow / Someday).
  - See the attached media.
  - Save.
- The shared files are **copied immediately** when the sheet opens, with progress, because access
  to them ends when the sheet closes.

### Against
- *Showing up for every share (`*/*`) is noisy.* But the request is "any image or media", and
  Android's guidance is to accept the widest reasonable range. Accepted.
- *Copying before the user decides wastes work if they cancel.* Cancelling deletes the copies.
  It's the only reliable option, because the grant may expire.
- *"Save immediately, edit later."* It's faster, but it creates half-finished items people forget.
  The sheet *is* the editor, as requested.

---

## 4. History (calendar heatmap + list)

### Approach
- **The app currently deletes completed tasks after 30 days**, which would make history
  pointless. So completed tasks are now **kept forever by default**, with a setting: Forever /
  1 year / 90 days / 30 days.
- **History screen** (replacing "All completed"):
  - **Stats:** completed in the period, current streak, best streak, busiest day.
  - **Heatmap:** 53 weeks × 7 days, GitHub-style. Five shades, with cut-offs from **quartiles of
    your own non-zero days** (how GitHub does it), so it adapts to how much you do. Tap a day to
    see its tasks. Periods: past year, or a calendar year.
  - **List:** every completed task grouped by day, newest first. Tap a task to open it; tap its
    ring to reopen it.
- **Drawn on one Canvas,** not 371 separate boxes, so it stays smooth.

### Against
- *Keeping everything forever grows the database.* A completed task is about 200 bytes, so 10
  years of 20 tasks a day is about 15 MB. Fine; the retention setting exists for anyone who
  wants less. Attachments of purged tasks are deleted with them.
- *Recurring tasks inflate counts* (each completion is a row). That's correct: they *were*
  completed that day.
- *Fixed thresholds (1, 3, 6, 10) would be simpler* but look empty for light users and
  saturated for heavy ones. **Quartiles**, as GitHub does.

---

## 5. Logo

### Approach
- **The mark:** an open ring (the app's checkbox) with a check mark leaving it through the gap. It
  reads as "done", matches the in-app rings and stays legible at 24 px.
- **Adaptive icon:**
  - Foreground and background layers.
  - A **monochrome layer** for Android 13 themed icons.
  - Kept inside the 66 dp safe zone so every launcher mask (circle, squircle, OnePlus shapes)
    works.
- **The same mark** as the notification icon. Previewed by rendering it with the screenshot
  tests.

### Against
- *A detailed or gradient logo looks richer in a store listing.* But it turns to mush at icon
  size and clashes with the calm style. **Kept a flat two-shape mark.**

---

## Build order and checks
1. **Data:** attachments table + migration, retention setting, cascade deletes, unit tests.
2. **Media:** storage, importer, thumbnails, the attachment strip, viewer, audio recording.
3. **Integration:** task sheets, ideas, row indicators.
4. **Share-to activity.**
5. **History:** stats (unit-tested), heatmap, list.
6. **Backup / restore:** format (unit-tested round trip), settings UI, automatic job, Auto Backup
   rules.
7. **Logo.**
8. **Verification:** screenshots of every new screen, all tests, lint, release APK, docs.
