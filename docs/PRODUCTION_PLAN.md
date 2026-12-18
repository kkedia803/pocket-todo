# Taking the app to production: research and plan

Written 2026-12-18 against v7.0 (6.6k lines of app code, 13 test files, 51 tests).
Goal: a public GitHub repo, signed APKs served from GitHub Releases and a website, shared on Reddit
and similar channels so strangers can install, test and file issues.

How to read this: **P0** = do before the first public link. **P1** = do before you promote it
widely. **P2** = after launch, driven by feedback. Facts marked *(verify)* came from secondary
sources, so check the linked official page before relying on them.

---

## 0. The three things that change your plan

1. **Pick the final name and `applicationId` now.** The app is `com.todowidget` ("Todo").
   The id can never change once people have installed it (a change is a different app, with no upgrade
   path and no data carry-over). "Todo" and `com.todowidget` are also generic and hard to search
   for. Decide the brand (e.g. `ringdone`, discussed earlier) *before* the first public release.
   Renaming is cheap today and expensive after launch.
2. **You must stop signing with the debug key.** `app/build.gradle.kts` signs release with the debug
   key (that key lives in the build machine's `~/.android` and was never meant to be kept). Public
   users can only ever update an app if every release is signed by the same private key. Generate a
   real key once, store it safely (section 2), and treat losing it as losing the app.
   **Your own phone** has a debug-signed copy, so it won't update to a properly signed one: do
   *Back up now* in v7, uninstall, install the new build, *Restore*. (The v7 backup exists for this.)
3. **Google's developer verification affects "download from a website".** See section 1.

---

## 1. Distribution and Android's developer verification (the biggest external risk)

What the sources say *(verify on Google's own pages)*:
- Google is requiring apps on certified Android devices to come from a **verified developer**,
  including apps installed outside Play. Enforcement reportedly began 30 Sep 2026 in Brazil,
  Indonesia, Singapore and Thailand, with a global rollout in 2027.
  [Android Authority](https://www.androidauthority.com/android-developer-verification-requirements-3590911/),
  [Android Developers Blog (Mar 2026)](https://android-developers.googleblog.com/2026/03/android-developer-verification.html),
  [official FAQ](https://developer.android.com/developer-verification/guides/faq?hl=en).
- It is a registration requirement, not a ban. Two lighter paths exist:
  - a **limited distribution** account (free, no ID check, capped at a small number of devices:
    50 per the official guide, 20 per one secondary source), and
  - an **"advanced flow"** that lets power users install unverified apps after a developer-mode and
    anti-coercion check.
  - Full verification reportedly costs about US$25 and needs an identity check.
- ADB installs and your own debug builds are unaffected.

What this means for you:
- For a public launch to strangers, register as a **verified developer** and register the
  package name and signing key. Do it as soon as the name and key are final (section 0).
  Testers you invite personally could use the limited route.
- Put an **"Installing" page** on the site explaining: enable "install unknown apps" for the browser or
  file manager, and what to do if Play Protect or the verifier warns.
- Get listed in channels that handle trust for you (below), so users aren't relying only on your site.

Where to publish, in order of effort:
| Channel | What it gives | Notes |
|---|---|---|
| **GitHub Releases** | The canonical signed APK + checksums + changelog | Required anyway |
| **Obtainium** | Users install and auto-update straight from your Releases | Zero work for you except good release hygiene and publishing your signing-certificate SHA-256 in the README ([Privacy Guides](https://www.privacyguides.org/en/android/obtaining-apps/)); Obtainium itself does not fully verify signatures, so users compare the hash with AppVerifier |
| **IzzyOnDroid** | An F-Droid-style repo that takes your own signed APK from GitHub | Needs a FOSS licence, no trackers, ~30 MB size guideline ([policy](https://izzyondroid.org/docs/general/AppInclusionPolicy/)). This is the quickest "store" for you |
| **F-Droid (main)** | Biggest FOSS audience, builds from your source | Needs a FOSS licence (GNU licences preferred), no Google services or analytics ([policy](https://f-droid.org/en/docs/Inclusion_Policy)). Your app qualifies. Takes weeks; you need `fastlane/metadata` (section 8) |
| **Google Play** | Reach | Later. Costs money, needs 12+ testers for 14 days on new personal accounts *(verify)*, and **USE_EXACT_ALARM is restricted to alarm and calendar apps**, so a to-do app may be refused. You'd need the user-granted `SCHEDULE_EXACT_ALARM` flow instead |

---

## 2. Signing and release integrity (P0)

1. **Generate the release key once**
   `keytool -genkeypair -v -keystore release.jks -alias todo -keyalg RSA -keysize 4096 -validity 10000`
   (or EC). Back it up in at least two offline places (password manager + encrypted drive). It is
   never committed. Losing it means you can never update existing installs.
2. **Signing config reads from environment or `local.properties`**, never from files in git. Debug
   builds keep using the debug key.
3. **Sign in CI, not on your laptop**: a GitHub Actions workflow on a `v*` tag runs tests, builds
   `assembleRelease`, signs with the key held in **encrypted repository secrets** (base64 keystore +
   passwords), and attaches the APK to a GitHub Release. Pin third-party actions to a commit SHA, and
   keep the signing step in an environment that needs your approval ("protected environment").
   [Android signing docs](https://developer.android.com/studio/publish/app-signing).
4. **Publish verification info in the README and on each release**:
   - the **signing certificate SHA-256** (`apksigner verify --print-certs`). This is different from
     the file hash GitHub shows, and users need both explained
     ([why](https://forum.obsidian.md/t/publish-signature-certificate-sha-256-hash-for-android-app-apk/112113)),
   - a `SHA256SUMS` file for each APK,
   - **GitHub artifact attestations** (`actions/attest-build-provenance`, free for public repos), so
     anyone can run `gh attestation verify app.apk -R owner/repo` and prove it was built from this
     repo by this workflow
     ([docs](https://docs.github.com/actions/security-guides/using-artifact-attestations-to-establish-provenance-for-builds)).
     Note GitHub now recommends `actions/attest` for new setups; both work.
5. **Plan for key loss or compromise**: APK Signature Scheme v3 supports key rotation, so keep the
   old key so you can ever rotate. Decide it before you need it.
6. **Reproducible builds** (nice to have, needed for F-Droid's "verified" badge): pin the JDK and
   Gradle versions in CI, avoid timestamps, and check by building twice.
7. Also produce a **universal APK** (one file for all phones) and keep the file size small (it is 1.9 MB now).

---

## 3. Security hardening (audit of the current code)

Good already: no internet permission, no analytics, no ads, private storage, `file://` shares are
refused, FileProvider is not exported and serves only `media/` and `ideas/`, the restore validates
every zip path (zip-slip tested), media files get random names, the PendingIntents are immutable.

Findings, with severity:

| # | Finding | Severity | Fix |
|---|---|---|---|
| S1 | **`TodoWidgetReceiver` is exported and also handles the widget's own action intents** (`TOGGLE`, `DEFER`, `SET_FILTER`, …). Any app on the phone can send it an explicit intent with a task id and complete or defer your tasks. | Medium | Keep the exported receiver for `APPWIDGET_UPDATE` only. Move taps to a second receiver with `exported="false"`; the widget's PendingIntents can still reach it |
| S2 | **`DayChangeReceiver` is exported.** It only reacts to system actions but needn't be reachable. | Low | `exported="false"` (the system can still deliver boot, time and package-replaced broadcasts) |
| S3 | **No limits on what gets imported.** `ShareActivity` accepts `*/*` of any size, and `MediaRepository.import` has no maximum size and no free-space check. A 5 GB video, or a full phone, fails badly. | Medium | Size cap per file (e.g. 500 MB, adjustable), check `usableSpace` first, clear message, clean up partial copies |
| S4 | **Restore has no limits on entry sizes or counts** (a hostile or corrupt zip could fill the disk). Paths are safe, sizes are not. | Medium | Cap uncompressed size and entry count, check free space against the manifest before unpacking, and verify per-file checksums stored in the manifest |
| S5 | **Backups are plaintext.** A zip on Drive contains every task, idea, voice note and photo. | Medium | Optional passphrase encryption (AES-GCM with a key from Argon2/scrypt/PBKDF2; keep the format versioned), off by default, with a clear warning that a lost passphrase can't be recovered |
| S6 | **The database is unencrypted at rest.** Private storage already protects it on a normal phone. | Low | Don't add SQLCipher yet (it adds a native library, bigger APK, and an F-Droid build burden). Offer an **app lock** instead (S7) |
| S7 | **No app lock.** People put private things in an ideas app. | Feature | Optional biometric/PIN lock (`androidx.biometric`) and `FLAG_SECURE` to hide the recents thumbnail. Needs a "widget shows titles" setting, since a lock is pointless if the widget shows everything |
| S8 | **The widget and notifications show task titles on the lock screen.** | Low | Setting to hide titles on the lock screen (`VISIBILITY_PRIVATE` + public version) |
| S9 | `allowBackup="true"` sends tasks to Google's cloud backup (without media). Fine, but undocumented. | Info | State it in the privacy page; offer an opt-out in settings |
| S10 | **Dependencies are old and unscanned** (Room 2.6.1 vs 2.8.x, WorkManager 2.10 vs 2.12, Compose BOM 2024.12, AGP 8.7.3). | Medium | Update, then enable **Dependabot** + GitHub's dependency graph and `osv-scanner` in CI |
| S11 | Lint warns on 4 static `Context` singletons (they hold the *application* context, so no real leak). | Info | Silence with a justified suppression, or pass context in |
| S12 | The repo has **no `SECURITY.md`** and no private reporting route. | Medium | Add one and turn on GitHub private vulnerability reporting |

Also decide and document the **threat model** in one paragraph: "protects against other apps and
remote attackers; does not protect against someone who has your unlocked phone or root."

---

## 4. Reliability and data safety (P0/P1)

- **R1 (bug): the backup reads tasks, ideas and attachments in three separate queries, not one
  transaction.** If you complete a task while a backup runs, the zip can be internally inconsistent.
  Wrap the reads in `db.withTransaction`. *(small fix, P0)*
- **R2: restore swaps the database and then the folders in two steps.** A crash between them leaves
  rows pointing at missing files. The safety copy covers it, but make the swap resumable (write a
  "restore in progress" marker, finish or roll back on next launch).
- **R3: verify backups.** After writing, re-read the zip and check it opens and the counts match.
  "A backup you haven't tested isn't a backup." Show "Last verified" in settings.
- **R4: crash reporting without a network.** No analytics means you won't hear about crashes. Install an
  uncaught-exception handler that saves a small local log (stack trace + app version + Android
  version, no task content), and add **Settings → Report a problem**, which pre-fills a GitHub issue or
  email with that log, for the user to review and send. Also read `ApplicationExitInfo` (Android 11+)
  to detect "killed by the system" cases.
- **R5: reminders on aggressive OEMs.** Several makers do this (OnePlus, Xiaomi, Samsung, Oppo, Vivo, Huawei); OnePlus's App Auto-Launch, "Advanced
  optimization"), and these settings can reset after system updates
  ([dontkillmyapp](https://dontkillmyapp.com/oneplus)). Add a **"Reminders health check"** screen: notification
  permission, exact-alarm permission, battery setting, last time an alarm fired, and a test
  notification button. Most "it didn't remind me" issues will land on this.
- **R6: the exact-alarm fallback.** `ReminderScheduler` already falls back to an inexact alarm when
  exact isn't allowed. Make that visible to the user, and handle `SCHEDULE_EXACT_ALARM` being revoked.
- **R7: scale.** `observeAll()` loads every task ever, and History keeps them forever. At 5k to 10k completed
  tasks, the list and the heatmap recompute on every change. Test with a generated 20k-task database;
  move the heatmap counts to a SQL `GROUP BY completedOn` query and page the list.
- **R8: migration safety.** Keep every exported schema (`app/schemas`), and add **instrumented
  migration tests** (`MigrationTestHelper`) that open a real v1, v2 and v3 database and migrate it. Today
  only the SQL text of 3→4 is compared. Also a test that a future backup format still opens in old
  code (the format has a version field and refuses newer files, which is right).
- **R9: time and calendar edge cases.** Test DST changes, time zone travel, a device date set backwards,
  and 29 Feb / month-end repeats (`MONTHLY` from the 31st).

---

## 5. Quality, testing and CI (P0/P1)

Today: 51 JVM tests (pure logic + Paparazzi screenshots), no instrumented tests, no CI, no coverage.

1. **GitHub Actions on every push and PR**: `testDebugUnitTest`, `lintDebug`, `assembleRelease`, and a
   screenshot diff check (`verifyPaparazziDebug`) so UI changes show up in review.
2. **Instrumented tests** (`androidTest`, run on a Gradle-managed emulator in CI): Room migrations,
   restore round-trip on a real file system, the share flow, the widget receiver, notification actions,
   and a Compose UI test for add → complete → history.
3. **Smoke-test the minified release build on a real device every release.** R8 can break things the
   debug build doesn't show. (I built the release APK but have not run it on a phone.)
4. **Add R8 keep rules where needed** and `isShrinkResources = true` (currently off) to cut size.
5. **Baseline Profiles + a Macrobenchmark** for cold start and scroll. A profile directory is already
   generated for the release, but you aren't measuring anything yet.
6. **Test matrix before each release**: Android 8, 10, 12, 13, 14, 15, 16; a small phone, a tablet and a
   foldable; OnePlus/OxygenOS, Samsung One UI, Xiaomi HyperOS, a Pixel.
7. **Static analysis**: `detekt` and `ktlint` in CI, and turn lint warnings into errors for new code.
8. **Beta channel**: mark pre-releases on GitHub ("beta" APKs with a different version suffix) so
   testers can opt in through Obtainium.

---

## 6. Platform compliance and polish

- **Target SDK 36 (Android 16).** Raise `compileSdk`/`targetSdk`. Behaviour changes that matter
  ([Android 16 changes](https://developer.android.com/about/versions/16/behavior-changes-16)):
  edge-to-edge can no longer be opted out of, predictive back animations are on by default, and
  orientation/resizability restrictions are ignored on large screens. Your app already draws edge-to-edge; check
  every sheet and dialog, and adopt `OnBackPressedCallback` correctly.
- **16 KB page size:** the only native code in the APK is `libandroidx.graphics.path.so` (from
  Compose), so you depend on the library version being 16 KB-aligned. Updating Compose handles it;
  confirm with `zipalign -c -P 16`.
- **Predictive back** in the editor sheets, and **per-app language** (`locales_config.xml`).
- **Large screens**: the layout is phone-only. Add width classes (two panes on tablets and unfolded
  phones), and test landscape.
- **Android 14/15 specifics**: notification permission rationale flow, `ForegroundServiceType` (you use no
  foreground service, keep it that way), partial photo access handled by the photo picker already.
- **Material You**: you follow system colours on the widget. Add a **theme setting** (system / light /
  dark / true-black) and make dynamic colour optional in the app.
- **Haptics and animation** (`HapticFeedbackConstants.CONFIRM` is API 30; lint flags it for older phones).

---

## 7. Accessibility and internationalisation (P1)

- **Strings are hardcoded.** `strings.xml` has 13 lines while the UI and notifications contain about
  66 literal `Text("…")` calls plus notification text. Move all to resources, use plurals
  ("1 task / 3 tasks"), and ICU date formatting. This is the prerequisite for any translation, and
  contributors (and F-Droid's Weblate integration) need it.
- **Translations**: start with the languages your Reddit audience uses (Spanish, Portuguese, German,
  French, Hindi); let the community help via Weblate or PRs.
- **RTL**: `supportsRtl` is on; test Arabic and Hebrew layouts, and use `start/end` padding (lint
  flagged 4 RtlSymmetry warnings).
- **TalkBack**: the code sets no semantics roles or states anywhere, and 8 icons have
  `contentDescription = null` (some decorative, some not). Icon-only buttons need a description. The ring (complete) control needs a role and a state ("Done / Not done"),
  swipe actions need accessible alternatives (custom actions), and the heatmap needs a text summary
  ("12 tasks on 26 Nov"). Test with TalkBack and Switch Access.
- **Touch targets** of 48 dp, **contrast** of 4.5:1 (check the amber and grey text), **font scale**
  up to 200% (the widget especially, since RemoteViews don't reflow), and **reduce motion**.
- The widget rows use custom ring images; give them content descriptions.

---

## 8. Open-source repo hygiene (P0 for going public)

Missing today: `LICENSE`, `SECURITY.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, issue and PR
templates, `CHANGELOG.md`, CI, `.github/`, store metadata.

1. **Licence: MIT (decided; see `LICENSE`).** Without one, nobody may legally use or copy the code.
   - **GPL-3.0**: any copies must stay open; F-Droid prefers GNU licences
     ([F-Droid licences](https://f-droid.org/en/docs/Licenses/)); discourages closed-source re-skins.
   - **Apache-2.0 / MIT**: more permissive; others may build closed products on it.
   - If you may want a paid or closed version later, decide that before accepting outside code (use a
     CLA or DCO), because relicensing later needs every contributor's consent.
2. **Name and trademark**: search for conflicts before you buy the domain and the brand.
3. **Issue templates**: bug (with fields for phone, Android version, OEM, app version, steps, and
   "attach the problem log" from R4), feature request, and a "question" link to Discussions.
   Turn on **GitHub Discussions** and a labels scheme (`bug`, `good first issue`, `needs-device-info`).
4. **PR template and CI as a required check**, branch protection on `main` (rename the branch from
   `ccr-f5b28cb7-jomg8a` first), and **signed commits** if you like.
5. **Repo files to add**: a README with screenshots and install steps (already done), `docs/` for
   architecture, a **"Known issues: OnePlus/Xiaomi/Samsung"** page, and a roadmap issue pinned.
6. **Store metadata in `fastlane/metadata/android/en-US/`** (title, short and full description, changelogs
   per `versionCode`, screenshots). F-Droid, IzzyOnDroid and Obtainium use it.
7. **Clean the repo before it's public**: history includes an old `tools/liquid9.py` and the removed glass
   UI (fine to keep), but scan history for secrets (none found in a quick grep) with `gitleaks`, and
   confirm `local.properties` was never committed (it is in `.gitignore`).
8. **Release process**: Semantic versions (`1.0.0`, not `7.0`), a changelog written for users, tags
   `v1.0.0`, and a release checklist (section 12). Reset the public version to **1.0.0-beta1**
   but keep `versionCode` increasing (7 → 8…) so it still upgrades your own copy.

---

## 9. Privacy and legal (P0, short)

- Write a **one-page privacy policy** and put it on the site and in the repo: "No data leaves your
  phone. No account, analytics, ads, or network permission." Mention exactly what *can* leave: the
  backups *you* create, Android's own cloud backup (if on), and files you share. Even a no-data app
  needs it for store listings.
- **State the truth about permissions.** WorkManager adds `WAKE_LOCK`, `ACCESS_NETWORK_STATE`,
  `FOREGROUND_SERVICE` entries to the merged manifest (they show up in the APK). Either remove what you
  don't need (`tools:node="remove"`) or explain them. "No internet permission" is true and checkable.
- **Terms/disclaimer**: "as is", no warranty; recommend backups; don't use for anything life-critical.
- **GDPR/CCPA** are simple when you collect nothing, but a *feedback* form or a mailing list on your
  website would change that; add a cookie-free website (no Google Analytics) and keep the claim honest.
- **Third-party licences screen** (the Apache-2.0 notices for Compose, Room, AndroidX): use
  `com.google.android.gms:oss-licenses` *or* a Gradle plugin that doesn't need Google services (e.g.
  AboutLibraries), which also fits F-Droid.
- Don't ship copyrighted fonts or icons; the logo and Material icons are fine, but record their licences.

---

## 10. Product and features (P1/P2): what users will ask for

*(Search results for specific demand were thin and anecdotal, so this is ordered by my judgement and
by what comparable apps ship.)* Your differentiator is already: **offline, private, widget-first,
calm.** Protect it; don't turn it into a project manager.

**Before launch (expected by anyone who installs it):**
1. **Search** across tasks, notes, ideas, history.
2. **Subtasks / checklist** with "2/5" progress on the row.
3. **Tags or lists** (Work / Home) plus a filter, and optionally a widget per list.
4. **Edit and reorder** within a day (drag handle), and **multi-select** for bulk move or delete.
5. **Undo snackbar** after complete, delete, and defer (widget too, if feasible).
6. **Onboarding**: 3 screens (add the widget, allow reminders, battery tip) and a sample task.
7. **Import** from CSV / plain text / Todoist export, and **export** to CSV / Markdown (so people feel
   safe leaving, which also builds trust).

**Soon after:** custom repeat rules ("every 2 weeks", "last Friday"); a **calendar view**; **share a
task** as text; **voice quick-add** (speech to task); **Quick Settings tile** and **app shortcuts**;
**snooze presets**; a **weekly review** and "most deferred" list (the data already exists); a
**Pomodoro/focus** timer; **location reminders** (only if they can be done without Google Play services).

**Later / only if asked for:** device-to-device sync (without a server: local network, Syncthing-style
folder sync, or "sync via your own Drive/WebDAV file"); Wear OS; Android Auto; widget themes;
attachment OCR.

**Avoid** (hurts your positioning): accounts, social features, AI features that send data off the
phone, ads and subscriptions inside an offline app.

---

## 11. Website and launch

**Website** (a static one-page site on GitHub Pages or Cloudflare Pages, no analytics):
what it is (one sentence and a GIF of the widget), screenshots, **Download** button that links to the
latest GitHub Release, the **signing certificate SHA-256**, **"How to install"** with screenshots
for the unknown-apps prompt and Play Protect, **FAQ** (battery on OnePlus, Samsung, Xiaomi and others, backups, data safety),
privacy policy, changelog, link to Issues and Discussions, and an "Open source, MIT" badge.
Also add Open Graph images, because the link preview matters on Reddit.

**Sharing on Reddit and similar** *(rules vary by community, so read each sidebar first)*:
- Reddit's baseline is the 90/10 guideline, and each subreddit sets its own self-promotion rules:
  some ban it, some allow it on set days, some need mod approval
  ([overview](https://redship.io/blog/reddit-self-promotion-rules-2026)).
- Start with **r/SideProject** and similar launch-friendly places, plus the open-source and Android app
  communities **if their rules allow**; use designated self-promo threads where they exist, **say you
  are the developer**, don't cross-post the same text everywhere, and answer every comment.
- Lead with the *problem* ("offline to-do widget with reminders and no account") and a 15-second GIF,
  not the tech stack. Be explicit that it's a **beta**, and that sideloading is required for now.
- Other places: Hacker News "Show HN", Product Hunt (needs a good visual), the F-Droid and
  IzzyOnDroid forums once listed, and XDA, plus the subreddit for each phone brand your testers use (for example r/oneplus, r/samsung, r/Xiaomi), where battery questions come up often.
- Have **issue templates and a "known issues" page ready first**, because the first day of traffic
  produces the most bug reports, and many of them are "didn't remind me" on aggressive OEMs.

**Feedback loop without telemetry:** pinned roadmap issue, `good first issue` labels, an in-app
**Report a problem** (R4), a short opt-in survey link in the About screen, and a monthly changelog post.

---

## 12. Recommended order of work

**Phase 1: before the repo goes public (about 1 week)**
1. Decide name, `applicationId`, licence. Rename the branch to `main`.
2. Generate and back up the release key; signing config from secrets; CI workflow that tests, builds,
   signs, attests and publishes a Release on tag.
3. Security fixes S1, S2, S3, S4, R1; `SECURITY.md`; dependency update (S10); `targetSdk 36`.
4. Repo files (section 8), privacy policy (section 9), fastlane metadata.
5. Verified-developer registration (section 1) and version reset to `1.0.0-beta1`.

**Phase 2: before wide promotion (about 2 to 3 weeks)**
6. Crash log and "Report a problem" (R4), reminders health check (R5), onboarding.
7. Strings to resources and plurals; TalkBack pass; large-screen layout; theme setting.
8. Search, subtasks, tags/lists, undo, export/import (section 10).
9. Instrumented tests and the real-device matrix (section 5).
10. Website, IzzyOnDroid submission, Obtainium instructions.

**Phase 3: after launch**
11. Triage issues weekly, ship a patch release every 1 to 2 weeks at first.
12. Encrypted backups, app lock, custom repeats, calendar, translations, then F-Droid main.

**Release checklist (every release):** tests and lint green; screenshots reviewed; migration test on
the previous version's database; release APK installed over the previous one on a real device
(upgrade, widget still works, reminders fire); `apksigner verify`; certificate hash matches the one in
the README; changelog and fastlane text updated; tag; attestation; announce.

---

## 13. Open questions for you

1. Final **name** and **applicationId**?
2. ~~Licence~~: decided, **MIT**.
3. Will you ever want a paid or closed version? (Affects licence and contributor terms.)
4. Which countries are your first users in? (Developer verification started elsewhere; check when it
   reaches yours.)
5. Do you want Google Play eventually, or only GitHub, IzzyOnDroid and F-Droid?
6. Willing to take one **real-device test round** (your OnePlus plus at least one Samsung and one Xiaomi/Oppo/Vivo, borrowed or on an emulator image where possible) before each release?

---

### Sources
- [Android developer verification: FAQ](https://developer.android.com/developer-verification/guides/faq?hl=en) and
  [guide](https://developer.android.com/developer-verification/guides)
- [Android Developers Blog, Mar 2026](https://android-developers.googleblog.com/2026/03/android-developer-verification.html)
- [Android Authority: developer verification](https://www.androidauthority.com/android-developer-verification-requirements-3590911/)
- [Sign your app (Android docs)](https://developer.android.com/studio/publish/app-signing)
- [GitHub: artifact attestations for build provenance](https://docs.github.com/actions/security-guides/using-artifact-attestations-to-establish-provenance-for-builds)
- [Privacy Guides: obtaining apps (Obtainium, AppVerifier)](https://www.privacyguides.org/en/android/obtaining-apps/)
- [Signing-certificate hash vs GitHub file hash](https://forum.obsidian.md/t/publish-signature-certificate-sha-256-hash-for-android-app-apk/112113)
- [IzzyOnDroid inclusion policy](https://izzyondroid.org/docs/general/AppInclusionPolicy/)
- [F-Droid inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy) and [F-Droid licences](https://f-droid.org/en/docs/Licenses/)
- [Android 16 behaviour changes](https://developer.android.com/about/versions/16/behavior-changes-16)
- [dontkillmyapp: OnePlus](https://dontkillmyapp.com/oneplus)
- [Reddit self-promotion rules in 2026](https://redship.io/blog/reddit-self-promotion-rules-2026)
