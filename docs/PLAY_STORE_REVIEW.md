# Google Play readiness review

Reviewed 2 January 2027 against `main` at `0380b8e` (1.0.0-beta.3).

**Verdict: not ready yet.** The app is in good shape and needs no redesign. It needs five release changes, a few
bug fixes and the Play Console paperwork.

**Since the review:** all of section 1 and the three High bugs in section 2 are fixed, see
[PLAY_FIXES.md](PLAY_FIXES.md). The text below describes the code as reviewed.

## 1. Must change before submitting

| # | What | Where | Change |
|---|---|---|---|
| 1 | `USE_EXACT_ALARM` is declared. Google allows it only for alarm, timer and calendar apps | `AndroidManifest.xml`, `notify/ReminderScheduler.kt` | Use `SCHEDULE_EXACT_ALARM` on all versions. Ask the user to allow it, and re-plan alarms when they do |
| 2 | The daily automatic backup runs as a `dataSync` foreground service. Google's declared uses are for user-started work, and it asks for a demo video | `backup/BackupWorker.kt`, manifest | Remove the foreground service. The backup stays an ordinary job, with the existing catch-up when the app opens |
| 3 | Targets Android 15 (API 35) | `app/build.gradle.kts` | `targetSdk = 36` |
| 4 | No privacy policy, on a web page or in the app. Google requires both, even if nothing is collected | Settings → Help and feedback | Publish a page and link it |
| 5 | Releases are APK only. Play takes an app bundle | `.github/workflows/release.yml` | Also build and keep `bundleRelease` |

Notes:

- **Exact alarms:** on Android 14 and newer, new installs don't get `SCHEDULE_EXACT_ALARM` until the user turns
  it on. People updating from the GitHub build lose exact timing until then. Without it the app already falls back
  to inexact alarms, which can be late.
- **Large backups:** without the foreground service, a job is normally stopped after about 10 minutes. The app
  already retries when opened, but a very large backup may only finish while it is open.
- **Target API:** tried on a copy. `targetSdk = 36` with `compileSdk = 35` passes all 141 tests and lint, and
  builds the bundle. Raising `compileSdk` to 36 breaks all 22 screenshot tests (Paparazzi 1.3.5), so leave that for
  a separate tooling upgrade. Passing tests don't show how it behaves on an Android 16 phone.

## 2. Bugs to fix before a public launch

| Priority | Bug | Where | How it was found |
|---|---|---|---|
| High | **Automatic backup can delete your manual backups.** Both are named `todo-backup-*.zip`, and clean-up keeps only the newest 7 of that name in the folder | `BackupManager.prune`, `suggestedName` | Reading the code |
| High | **Unsaved edits are lost.** Change a title or notes, then tap Tomorrow, Someday, Pick date, the circle or "I did this yesterday": the edit is discarded | `TaskEditorActivity.TaskSheet` (`act`) | Reproduced for Tomorrow |
| High | **A double tap on "Add task" adds it twice.** The share sheet's Save has the same pattern | `QuickAddSheet.save`, `ShareActivity.save` | Reproduced for quick add with two immediate taps |
| Medium | **Audio attachment recording keeps running after you leave the app**, with no time limit | `media/MediaUi.kt` (`AudioRecordDialog`) | Reading the code |
| Medium | **After Android's own cloud restore, attachments and voice notes are listed but their files are gone.** The backup rules copy the database, not the media | `res/xml/*backup*`, `data_extraction_rules.xml` | Reading the code |
| Low | Un-ticking a repeating task deletes the next occurrence even if you edited it | `TaskRepository.reopen` | Reading the code |
| Low | A damaged or edited backup with an out-of-range priority would crash the app on every start | `BackupFormat.validateRows` | Reading the code |

## 3. Worth improving, not blocking

- The microphone permission is asked on the first screen. Asking only when recording is the usual practice.
- The "remove attachment" button is small (22 dp). Play's pre-launch report may flag it.
- No tablet layout. It has not been tried on a large screen or at a large font size.
- Text is English only and mostly written into the code.
- Android's backup also restores "welcome screen seen", so a new phone never shows the permission screen.
- No test runs on a real device.

## 4. Already fine

- No internet permission, no ads, no analytics. The merged release manifest adds only `WAKE_LOCK` and
  `ACCESS_NETWORK_STATE` from WorkManager.
- 16 KB page size: the one native library in the bundle is aligned for it.
- Edge-to-edge layout, which Android 16 enforces, is already used.
- Components that need not be public are not exported. Pending intents are immutable.
- Shared `file://` links are refused. Imports and backups have size limits and path checks.
- Code shrinking is on, and the release key is kept out of the repository.

## 5. Play Console (the owner does these)

1. Create a developer account (US$25, identity verification). Your legal name and a contact email are shown publicly.
2. Turn on Play App Signing using the **existing** release key, so GitHub installs can update from Play.
3. Store listing: 512 px icon, 1024×500 feature graphic, phone screenshots, short and full descriptions.
4. Data safety form (on the current code, nothing is collected), content rating, target audience, ads: no.
5. Declarations for any restricted permission left in the manifest.
6. Personal accounts created after November 2023: a closed test with 12 testers opted in for 14 days in a row.

The privacy policy should say that Android's own backup may copy tasks to the user's Google account, and that
feedback email is sent only when the user sends it.

Before listing: change the version to `1.0.0` (with a higher `versionCode`), and check the name and logo against
existing apps and trademarks. A quick web search found no Play listing called "Pocket Todo", which is not a
trademark check.

## Order of work

1. Section 1 and the three High bugs.
2. The two Medium bugs.
3. Try it on an Android 16 phone: reminders with exact alarms off and on, widget, backup, restore.
4. Play Console setup and closed test.

## Sources

- [Sensitive permissions, exact alarms](https://support.google.com/googleplay/android-developer/answer/16558241)
- [Foreground service declarations](https://support.google.com/googleplay/android-developer/answer/13392821)
- [Target API level](https://support.google.com/googleplay/android-developer/answer/16561298)
- [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Privacy policy](https://support.google.com/googleplay/android-developer/answer/9859455)
- [16 KB page sizes](https://developer.android.com/guide/practices/page-sizes)
- [Testing requirement for new personal accounts](https://support.google.com/googleplay/android-developer/answer/14151465)
