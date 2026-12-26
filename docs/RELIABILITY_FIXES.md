# Reliability and accessibility fixes (items 1 to 7)

Seven problems found in a review of `bb4f5da`, the cause of each, the chosen approach and how it is checked.

| # | Problem | Cause | Approach | Proof |
|---|---|---|---|---|
| 1 | Rotating (or a theme change) loses what you typed and deletes its attachments | Drafts live in `remember`; the sheet deletes staged files whenever it leaves the screen | Text and choices in `rememberSaveable`; imports and the recorder in a `ViewModel`; delete staged files only when the screen really closes | Robolectric: recreate the activity and read the fields back |
| 2 | A late or lost alarm means the reminder never shows | `reschedule()` marks everything up to "now" as handled | Remember when the pending alarm was meant to fire. If it is already past, post what is due before moving the marker | Unit tests on the planner; Robolectric on the scheduler |
| 3 | Ticking a task waits while a backup is written | The whole ZIP is written inside a database transaction | Read rows in a short transaction, write the ZIP outside it, and postpone file deletions while a backup is reading them | Robolectric: write to the database during a backup; delete an attachment during a backup |
| 4 | Rotating during "Back up now" can delete the finished backup | The work belongs to the screen, and cancellation is treated as failure | Manual backup runs in WorkManager; restore runs in an app-wide scope. The screen only watches | Robolectric with WorkManager's test support |
| 5 | A repeating task can gain two next occurrences | Read, then write, with no transaction | Each change is one transaction. The widget sends "done" or "not done", not "toggle" | Robolectric: complete the same task concurrently |
| 6 | A large automatic backup never finishes | Background jobs stop after about 10 minutes | Run as a `dataSync` foreground job when Android allows it, stop cleanly when it doesn't, remove the partial file, and catch up when the app is next opened | Unit and Robolectric tests; needs a real-phone check |
| 7 | The task circle says nothing to a screen reader | A plain clickable box | A checkbox with a label and state, plus a "Move to tomorrow" action for the swipe | Robolectric: assert the semantics |

## Choices worth knowing

- **Why not `android:configChanges` for item 1?** It would stop rotation from recreating the screen, but
  drafts would still be lost on language changes and when Android reclaims memory. It is used only on the two
  small pop-ups (share and voice recorder) that already relied on it.
- **Item 6 limit.** Android 12 and later usually refuses to let a job that started in the background become a
  foreground job. The [allowed cases](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
  include the app being visible and the user having turned off battery optimisation. So a very large backup
  may only finish the next time the app is opened. That is why the catch-up run exists.
- **Item 3 and files.** Attachment files never change once saved, so postponing deletion is enough to give
  the backup a consistent set without copying media twice.

## Not covered

Target SDK 36, the exact-alarm permission, an app bundle and store listing material (Play only).

## Verification

`./gradlew verifyPaparazziDebug lintDebug assembleDebug assembleRelease` passes (81 tests). The seven tests
in `DataTest` and `ScreenTest` were also run against `bb4f5da`, where all seven fail.

Not verified, because no phone or emulator was available. Check these by hand before a release:

- Rotate while quick add has text and a photo, and while the audio recorder is running.
- "Back up now", then rotate, leave the app, and confirm the file and the message.
- A backup large enough to run more than 10 minutes, with the app closed (item 6).
- A reminder that the phone delays (battery saver), then open the app.
- TalkBack on the task list: the circle and the "Move to tomorrow" action.
