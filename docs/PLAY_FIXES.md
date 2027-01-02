# Play Store fixes: plan

Covers the five release changes and three high-priority bugs in [PLAY_STORE_REVIEW.md](PLAY_STORE_REVIEW.md).

| # | Problem | Approach | Proved by |
|---|---|---|---|
| 1 | `USE_EXACT_ALARM` isn't allowed for a to-do app | Declare `SCHEDULE_EXACT_ALARM` only. Ask from a dismissible notice on the home screen (only once a task has a time) and from Settings → Reminders. Re-plan the alarm when the permission is granted. Keep the inexact fallback | Manifest, alarm and screen tests |
| 2 | Daily backup runs as a foreground service | Remove the service, its permission and its "Backups" notification category. If Android stops a long manual backup, say so | Worker tests |
| 3 | Targets Android 15 | `targetSdk = 36`, `compileSdk` unchanged | Full test run |
| 4 | No privacy policy | `PRIVACY.md`, linked from Settings → Help and feedback and the README | Intent test |
| 5 | No app bundle | Release workflow also builds, checks the signature of and keeps the bundle. CI builds it too | Workflow steps run locally with a throwaway key |
| A | Clean-up deletes manual backups | Automatic backups get their own name, `pocket-todo-auto-…`, and clean-up only touches that | Unit test |
| B | Edits lost on Tomorrow and similar | Save changed fields before any action on the task sheet | Screen tests |
| C | Double tap adds twice | Ignore a second save while one is running: quick add, task sheet, share sheet, typed idea | Screen tests |

## Choices

- **Old automatic backups** (`todo-backup-…`) are left alone, since they can't be told apart from manual ones.
- **The notice can be dismissed**, because some people will choose late reminders over granting access. Settings
  still shows it.
- **Large backups** are ordinary jobs. When the phone is busy Android may stop one after 10 minutes; otherwise it
  may run longer. A stopped backup is not started again, and the message suggests a folder on the phone.
- **Not included:** the two medium bugs in the review, and a version change.

## Found in review of these changes, and fixed

| Problem | Fix |
|---|---|
| The dismissed alarm notice was copied to a new phone by Android's backup | Kept in a file both backup rule files leave out |
| Removing the alarm permission dropped the pending reminder | An inexact spare alarm stays behind the exact one |
| The privacy policy didn't mention the undo copies kept after a restore | Added |
| The home notice ignored the reminder switch until something else changed | It now follows the setting |
| A failed retry could blame Android when something else was wrong | A stop is recorded, and only that says so |
| Closing a sheet during a save could lose the entry or its attachment | A started save always finishes |

## Still needs a real phone

Granting and revoking exact alarms, back gestures and layout on Android 16, and a daily backup overnight.
