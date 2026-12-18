# Pocket Todo: plan to fix the code for production

Companion to [PRODUCTION_PLAN.md](PRODUCTION_PLAN.md) (the research). This file is the *work plan* for
the code only: what to change, where, how to prove it works, and in what order.
Item ids (S1, R1…) match the research doc. New ones found while planning are marked **new**.

Scope: v7.0 (6.6k lines, 51 tests). Features (search, subtasks, tags…) are out of scope here.
Effort: **S** ≤ 2 h, **M** ≈ half a day, **L** ≈ 1 to 2 days (my working time, excluding your decisions).

---

## 0. Decisions needed from you (they unblock the plan)

| # | Decision | My default |
|---|---|---|
| D1 | **Application ID** (permanent once public) | `io.github.kkedia803.pockettodo`. Needs no domain, and is accepted by F-Droid and IzzyOnDroid. If you'd rather buy `pockettodo.app`, use `app.pockettodo` instead. |
| D2 | **Licence** | **MIT (decided).** `LICENSE` added. |
| D3 | **Repo name** | `pocket-todo` (rename on GitHub; old URLs redirect) |
| D4 | **Version** | `1.0.0-beta.1`, `versionCode 1` (it's a new app id, so the old counter no longer matters) |

---

## Phase A: identity reset (do first; it's cheap now and impossible after launch)

**Status: done** (commit `de1ff3f`): A1 to A4 complete, plus **B1** (monthly repeat drift) because the baseline reset made the new column free. A5 is a visual check on a phone; A6 is done on GitHub (repo renamed to `pocket-todo`; the `main` branch still needs to be brought up to date).

A new application ID is a **new app**, so nothing installed today can "upgrade" to it, and that frees us
to remove legacy baggage before anyone depends on it.

| # | Task | Where / how | Done when | Effort |
|---|---|---|---|---|
| A1 | Rename the app id and the Kotlin package to match D1 | `applicationId` and `namespace` in `app/build.gradle.kts`; move `com.todowidget.*` sources and tests; update `AndroidManifest.xml`, `settings.gradle.kts` (`rootProject.name`), the intent actions `com.todowidget.widget.*`, and the `todowidget://task/…` deep link; FileProvider authority follows `${applicationId}` automatically | App builds, and a grep for `todowidget` / `com.todowidget` finds nothing except history in `docs/` | M |
| A2 | Rename user-visible strings to **Pocket Todo** | `app_name`, `widget_name`, `share_label` ("Save to Pocket Todo"), settings footer, README, docs, notification text | No "Todo Widget" left in the UI | S |
| A3 | **Reset the database baseline to version 1** | `@Database(version = 1)`; delete `MIGRATION_1_2/2_3/3_4`, the old schemas in `app/schemas/`, and `MigrationSqlTest`; regenerate `1.json` and **commit it**. Keep the rule from then on: every schema change gets a migration + `MigrationTestHelper` test | Fresh install works; `app/schemas/<new package>.TodoDatabase/1.json` exists | S |
| A4 | **Make restore accept your existing v7 backups** | `BackupFormat.decodeManifest` currently requires `"app":"todo-widget"`. Accept both `todo-widget` and `pocket-todo`, and write `pocket-todo` going forward. Keep a **golden v7 backup file** in `src/test/resources` and a test that restores it | You can move your real data from the old app to the new one via Back up → Restore | S |
| A5 | New logo is already done; confirm the launcher label and share label render fully on a 2-line launcher | Visual check | | S |
| A6 | Rename the git branch to `main` and the repo to `pocket-todo` | GitHub settings (a `main` branch already exists on the remote; check what's on it first) | CI and docs use `main` | S |

**Your own data:** Back up now (old app) → install Pocket Todo → Restore. Then uninstall the old one.

---

## Phase B: security and data-integrity fixes

**Status: done** for S1, S2, S3, S4, R1, R2, R3 and B2. S10 (dependency update) moves to Phase D with the CI work, and S11/S12 to Phase F. Notes on what was built:
- **S1/S2:** `WidgetActionReceiver` (not exported) handles taps, after `WidgetActionRules.validate` (widget must exist, task id real, arguments in range). `DayChangeReceiver` is not exported. Confirmed in the release APK's manifest.
- **S3:** `ImportLimits` (500 MB per file, 100 MB free-space headroom, 20 files per batch, copy cut off by real bytes, partial copies deleted) with plain-language messages.
- **S4/R3:** backup **format 2** adds `checksums.json` (size and SHA-256 per file, written last). Restore verifies every file before touching any data, and caps entries, entry size and total size by the free space. Every backup (manual and automatic) is re-read and checked after writing; Settings shows "Last checked backup". Format 1 backups (including the golden v7 file) still restore.
- **R1/R2:** backup reads the three tables in one transaction. Restore is now: unpack and verify into staging, write a safety copy, move files in, replace the rows in one transaction, delete unreferenced files. A crash at any point leaves an app that opens.
- **B2:** the reminder window can no longer be inverted by a clock set back (clamped, with tests). On inspection the old code did not skip reminders (an inverted window was already empty), so this is a safety clamp, not a bug fix.

| # | Issue | Fix | Proof | Effort |
|---|---|---|---|---|
| **S1** | The exported widget receiver also accepts the widget's own action intents, so any app can complete or defer your tasks | Split in two. `TodoWidgetReceiver` (exported) keeps only provider callbacks (`onUpdate`, `onAppWidgetOptionsChanged`, `onEnabled`, `onDeleted`). New `WidgetActionReceiver` (`exported="false"`) handles `TOGGLE`, `DEFER`, `SET_FILTER`, `CYCLE`, `PAGE`, `TOGGLE_COMPLETED`. `WidgetRenderer.broadcast()` (line ≈315) targets the new class. Also validate inputs: the widget id must be one of `AppWidgetManager.getAppWidgetIds`, the task id must exist, and `arg` must be in range | Instrumented test: `getReceiverInfo(...).exported` is false for the action receiver; sending the action from the test app is rejected; tapping a ring on an emulator still works | M |
| **S2** | `DayChangeReceiver` is exported without need | `exported="false"`. The system still delivers boot, time-change and package-replaced broadcasts | Emulator: reboot → `dumpsys alarm` shows the day-change alarm re-armed; change the time zone → widget redraws | S |
| **S3** | Import has no size or space limits (`MediaRepository.import`, `ShareActivity`) | Per-file cap (500 MB default, one constant), free-space check with headroom before copying (`usableSpace`, and abort mid-copy if the cap is exceeded for streams of unknown size), a cap on files per share (e.g. 20), delete partial copies on any failure, and a clear message ("File is 1.2 GB; the limit is 500 MB") | Unit tests with a fake `InputStream` for over-cap, `IOException` mid-copy (no leftover file), and unknown length | M |
| **S4** | Restore and zip handling: sizes are unbounded, and corrupt files aren't detected | `BackupFormat.read`: count **actual bytes written** (headers can lie), cap total size, entry count and per-entry size, and check free space against the manifest before unpacking. **Format 2**: the manifest lists every file with `size` and `sha256`; restore verifies each one **before** touching any data. Reader keeps accepting format 1 | Tests: a zip bomb (high ratio), too many entries, a flipped byte (checksum fails, app data untouched), format 1 golden file still restores | L |
| **R1** | Backup reads 3 tables in 3 queries; a concurrent edit yields an inconsistent zip | Read tasks, ideas and attachments inside one `db.withTransaction { … }` in `BackupManager.export` | Unit/instrumented test that writes during export and verifies a consistent snapshot | S |
| **R2** | Restore swaps DB and folders in two steps; a crash between them leaves rows without files | **Reorder instead of adding a marker.** (1) unpack and verify into staging under `filesDir` (not `cacheDir`, which the system can clear); (2) **copy files in additively** (random names never collide with different content); (3) one DB transaction replacing all rows; (4) delete files no row references. A crash at any point leaves a consistent app (extra files are swept later). Drop `swapDir` | Test with an injected failure after each step; the app opens and data is either fully old or fully new | M |
| **R3** | Nobody checks that a backup is readable | After writing, re-open the output and verify the manifest and checksums. Store "last verified backup" and show it in Settings, plus a warning if the last auto backup failed | Test that a truncated output is reported as failed | M |
| **S10** | Old, unscanned dependencies | Move to `gradle/libs.versions.toml`; update AGP, Kotlin/KSP, Compose BOM, Room, WorkManager, AndroidX; add **Dependabot** (gradle + github-actions), `gradle/actions/wrapper-validation`, and an OSV scan job; consider Gradle dependency verification (`verification-metadata.xml`) | CI green; Dependabot PRs appear | M |
| **S11** | Lint warns on static `Context` fields | They hold the application context. Add a one-line justified `@SuppressLint("StaticFieldLeak")` on each | `lintDebug` clean | S |
| **S12** | No security policy | `SECURITY.md` + enable GitHub private vulnerability reporting (your click) | | S |
| **new B1** | **Monthly repeats drift.** `Recurrence.MONTHLY` does `from.plusMonths(1)` from the *previous occurrence*, so a task on 31 Jan becomes 28 Feb, then 28 Mar, 28 Apr… forever | Keep an anchor day: store `recurrenceAnchorDay` on the task (free now, because of the A3 reset), and compute the next date as `YearMonth.plusMonths(1).atDay(min(anchor, lengthOfMonth))`. Also check `WEEKDAYS` and a repeat completed late | Unit tests: 31 Jan → 28/29 Feb → 31 Mar → 30 Apr; leap years; completing 3 days late | S |
| **new B2** | **Clock set backwards**: the reminder catch-up window (`lastCheck` > `now`) can go negative or skip reminders | Clamp the window (`last = min(last, now)`), log it in the health screen | Unit test in `ReminderPlannerTest` | S |
| **new B3** | The manifest keeps WorkManager's merged permissions (`WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`) | **Document, don't strip.** WorkManager reads network state for its constraints and removing it risks runtime errors. Mention it on the privacy page and in the README | README "Permissions" table and privacy page agree with the merged manifest (check with `aapt2 dump badging`) | S |

**Not doing (on purpose):** SQLCipher (adds a native library and F-Droid build work; use the app lock
instead), network-based anything.

**Later in this track (feature-sized, after launch):** encrypted backups (AES-GCM, key from a passphrase
using a memory-hard KDF, versioned header), app lock (biometric + `FLAG_SECURE`), hide titles on lock screen.

---

## Phase C: reliability and observability (offline, so we build our own)

| # | Task | Design | Proof | Effort |
|---|---|---|---|---|
| **R4a** | Local crash log | `CrashLog` installs a default uncaught-exception handler that writes `filesDir/crash/crash-<time>.txt`: app version, Android version, device model, thread and stack trace; keep the last 5. **No exception messages by default** (they can contain task text); the user sees the text before sharing. Debug builds enable `StrictMode` | Test the writer and the redaction; a forced crash on a device produces a file | M |
| **R4b** | Settings → **Report a problem** | Shows the log and device info, then opens a pre-filled GitHub issue URL or the share sheet (no network permission needed, since the browser or mail app does the sending). Also records `ApplicationExitInfo` (Android 11+) for "killed by system" and ANR reasons on next launch | Manual run on a device; issue template has a matching field | M |
| **R4c** | Readable stack traces from users | In R8, keep shrinking but turn off name obfuscation (`-dontobfuscate`), which is normal for open-source apps. Otherwise attach `mapping.txt` to every release | A release-build crash shows real class names | S |
| **R5** | **Reminders health** screen (Settings) | Checks: notifications allowed and channel not silenced, exact alarms allowed (`canScheduleExactAlarms`), battery optimisation (`isIgnoringBatteryOptimizations`), background restriction (`isBackgroundRestricted`), the **last alarm that fired** (store a timestamp in `ReminderReceiver`), and the **next planned alarm**. A **Send test notification** button; deep links to the exact settings page; a link to the dontkillmyapp page for the phone's maker (**already added** to Settings → Battery and background), and per-brand wording for the setting names | Screenshot test of each state; manual run on your phone | L |
| **R6** | Exact-alarm fallback is silent today | Surface the fallback in R5; register for `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` and reschedule (applies on Android 12 where `SCHEDULE_EXACT_ALARM` can be revoked) | Emulator API 31: revoke → notice → re-grant → alarms re-armed | M |
| **R7** | **Scale.** Everything loads through `observeAll()`, and History keeps completed tasks forever | DAO: `observeOpen()` (not done) and `observeDoneSince(day)` for Home; History uses `SELECT completedOn, COUNT(*) … GROUP BY completedOn` for the heatmap and a **paged** or per-day query for the list. Seed 20,000 tasks in a test or debug tool. **Targets (proposed):** History opens in under 300 ms, Home cold start under 1 s, no dropped-frame spikes while scrolling | Macrobenchmark and an instrumented timing test on the seeded database | L |
| **R9** | Time edge cases | Inject a `Clock`/`ZoneId` into the pure logic and add tests: DST spring-forward gap and fall-back overlap, time-zone travel (due times are "wall clock" by design; reminders recompute on `TIMEZONE_CHANGED`), a task due 00:00, month-end and leap-day repeats (B1), a midnight rollover with the phone off for 3 days | New test cases in `TaskListsTest`, `ReminderPlannerTest` | M |

---

## Phase D: build, test and release pipeline

| # | Task | Details | Effort |
|---|---|---|---|
| **D1** | **CI** (`.github/workflows/ci.yml`) | On push and PR: JDK 17, Gradle cache, `testDebugUnitTest`, `lintDebug`, `verifyPaparazziDebug` (UI diffs fail the build), `assembleDebug`; upload reports as artifacts | M |
| **D2** | **Real signing** | `signingConfigs.release` reads `keystore.properties` or environment variables, never files in git (`*.jks`, `*.keystore`, `keystore.properties` in `.gitignore`); debug builds stay on the debug key. **You** generate and back up the key (I'll give you the exact commands; I never see it) | S |
| **D3** | **Release workflow** (`release.yml`, on tag `v*`) | Needs the `release` environment (your approval): build `assembleRelease`, sign from encrypted secrets, `apksigner verify`, write `SHA256SUMS`, run `actions/attest-build-provenance`, create the GitHub Release with notes from `CHANGELOG.md`. Pin every third-party action to a commit SHA | M |
| **D4** | Smaller, safer release build | `isShrinkResources = true`; review keep rules; check no `.so` alignment problem (only `libandroidx.graphics.path.so`, which comes from Compose): `zipalign -c -P 16` | S |
| **D5** | **Instrumented tests** (`androidTest`, Gradle managed device, API 26 and 35) | Room (first real migration test when schema 2 appears), restore round trip on a real file system, share flow, widget action receiver (S1), notification actions, one Compose UI journey (add → complete → History) | L |
| **D6** | Lint to zero | Fix: `android.media.ExifInterface` → `androidx.exifinterface` (1 dependency); RTL padding (4); `UseCompoundDrawables`, `UselessParent` in the widget layouts; suppress with a comment: `ObsoleteSdkInt` (the `mipmap-anydpi-v26` rename broke resource linking once, so leave it), `UnusedAttribute` (widget attrs for API 31), `InlinedApi` (haptic constant). Then `warningsAsErrors` for new code, plus `detekt` and `ktlint` | M |
| **D7** | **Target SDK 36** | Raise `compileSdk`/`targetSdk`; set `android:enableOnBackInvokedCallback="true"`; check edge-to-edge in every sheet and dialog; run on an API 36 emulator; adopt predictive back in the sheets | M |
| **D8** | Baseline Profile + Macrobenchmark | A `baselineprofile` module generating a profile for start-up and the main scroll; benchmarks feed the R7 targets | M |
| **D9** | Real-device matrix (manual, your phones) | Pre-release: OnePlus, one Samsung or Xiaomi if you can borrow one, Android 8, 10, 12, 14, 16 emulators; the release checklist at the end of PRODUCTION_PLAN.md | ongoing |

---

## Phase E: accessibility and internationalisation

| # | Task | Details | Effort |
|---|---|---|---|
| **E1** | Strings to resources | ~66 literal `Text("…")` calls plus notification, widget and error strings. The pure logic objects (`TaskLists`, `Notifier`) build English text today, so **return structured data** (e.g. `Due.Soon(minutes)`, `Label.CarriedOver(days)`) and format in the UI layer with `plurals`. Lint rule `HardcodedText` plus a unit test that fails on new literals in `ui/` | L |
| **E2** | Translation readiness | Pseudo-locale (`en-XA`, `ar-XB`) Paparazzi shots to catch clipping and RTL problems; `locales_config.xml` (per-app language); a `CONTRIBUTING` section on translating; Weblate later | M |
| **E3** | TalkBack and semantics | Ring = `toggleable` with `Role.Checkbox` and a state; swipe actions as `customActions`; heatmap `contentDescription` summary ("12 tasks on 26 Nov") and per-cell semantics; `contentDescription` on the 8 icons that have `null` and are not decorative; **widget**: `setContentDescription` on ring, `»`, `+`, mic and tabs | M |
| **E4** | Touch size, contrast, font scale | 48 dp targets; contrast check for amber and grey text in light and dark (the colour tokens are in `Theme.kt` and `values*/colors.xml`); screenshots at font scale 1.3 and 2.0, including the widget (RemoteViews don't reflow, so check truncation) | M |
| **E5** | Large screens | Add `material3-window-size-class`; max content width on tablets; two panes (list and detail) at expanded width; landscape test | M |

---

## Phase F: repository and legal files

`LICENSE` (MIT, added; optional `SPDX-License-Identifier: MIT` header per source file), third-party licence screen (AboutLibraries, no Google
services), `SECURITY.md`, `CONTRIBUTING.md` (under MIT, contributions are licensed on the same terms by GitHub's Terms of Service, so no CLA; a DCO sign-off is optional), `CODE_OF_CONDUCT.md`,
`.github/ISSUE_TEMPLATE/` forms (bug with fields for phone, OEM, Android and app version, and the problem
log; feature request), PR template, `CODEOWNERS`, `CHANGELOG.md`, `fastlane/metadata/android/en-US/`, a
`PRIVACY.md` page, and a trademark note ("Pocket Todo" name and logo: forks must use another name).
**Your clicks:** 2FA with a hardware key on your GitHub account (an account takeover is the biggest
supply-chain risk), branch and tag protection on `main` and `v*`, secret scanning and push protection,
Discussions, private vulnerability reporting.

---

## Order of work and dependencies

```
A (identity) ─┬─> B (security/integrity) ─┬─> D1–D3 (CI + signing + release) ──> first beta tag
              │                           │
              └─> C (observability)       └─> D4–D8 ─> E (a11y/i18n) ─> F (repo files) ──> public
```

| Step | What | Needs you? |
|---|---|---|
| 1 | A1–A6 (rename, baseline, backup compatibility) | D1, D3, D4 answers |
| 2 | B1 (bug), S1, S2, R1, B2 | |
| 3 | S3, S4, R2, R3 | |
| 4 | D1 CI, S10 dependency update + Dependabot, D7 target 36 | |
| 5 | R4a–c, R5, R6 | test on your OnePlus; a second brand if you can |
| 6 | D2 signing + D3 release workflow | **you generate the key, add secrets** |
| 7 | R7 scale + D8 benchmarks; D5 instrumented tests | |
| 8 | E1–E5 | |
| 9 | F repo files, then tag `v1.0.0-beta.1` | GitHub settings |

Rough total: **A 0.5 day, B 2 to 3 days, C 2 days, D 3 days, E 3 days, F 0.5 day**, about 2 to 3 weeks of
focused work. The earliest **safe public beta** is after steps 1 to 6 and F (about 1 week), with E and R7
following in the first beta updates.

## Definition of done for "production-grade beta"

- [ ] CI green on `main`; a tagged release is built, signed, attested and published by the workflow only
- [ ] No known exported-component, unbounded-input or backup-integrity issues (S1 to S4, R1 to R3)
- [ ] Crash log + Report a problem + Reminders health work on a real phone from at least two different makers
- [ ] Lint, tests and screenshot diffs clean; instrumented tests pass on API 26 and 35
- [ ] Upgrade tested: install the previous beta, upgrade, widget and reminders still work
- [ ] All user-visible text is in resources; TalkBack walkthrough of add → complete → History → Backup passes
- [ ] README, PRIVACY, SECURITY, LICENSE, CHANGELOG, fastlane metadata present and accurate
- [ ] Signing-certificate SHA-256 published in the README and on the website
