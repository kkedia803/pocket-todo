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
- **Large backups** lose the extension past Android's job limit (about 10 minutes). Normal sizes finish well
  inside it.
- **Not included:** the two medium bugs in the review, and a version change.

## Still needs a real phone

Granting and revoking exact alarms, back gestures and layout on Android 16, and a daily backup overnight.
