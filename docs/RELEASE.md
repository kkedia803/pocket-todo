# Pocket Todo releases

## Verify a candidate

Use JDK 17 and Android SDK Platform 35. Run the same checks as the Android CI workflow.

```sh
./gradlew verifyPaparazziDebug lintDebug assembleDebug assembleRelease bundleRelease
```

An ordinary release build produces an unsigned APK. To produce a locally signed candidate, set `POCKET_TODO_KEYSTORE` to the absolute path of the release keystore and supply `POCKET_TODO_STORE_PASSWORD`, `POCKET_TODO_KEY_ALIAS`, and `POCKET_TODO_KEY_PASSWORD` in the shell environment. The signed APK is at `app/build/outputs/apk/release/app-release.apk`.

Install a signed candidate on a phone before publishing. Check these flows with disposable data.

- Send yourself a message with **Email feedback** and confirm it arrives.
- Add and resize the widget. Add, complete and defer a task from it, then reboot and confirm the widget updates.
- Schedule a reminder, verify delivery and its action buttons, then change the time zone and verify the next planned reminder.
- On Android 14 or newer, install fresh: check the "Reminders may arrive late" notice, allow alarms from it, then take the permission away again in Android's settings and reopen the app.
- Share text and a file into Pocket Todo. Record a voice note and attach a file to a task.
- Back up the data, change it, then restore. Verify the rows, attachments, audio, and **Undo last restore**. Repeat with a v7 backup.
- On later releases, install over the previous APK and confirm the existing data and widget survive the upgrade.

## Configure release signing

Generate a dedicated Android signing key and keep a backup of the keystore and passwords somewhere secure. Use the same key for GitHub APK updates. Keep the key outside the repository.

```sh
keytool -genkeypair -keystore /path/outside-the-repo/pocket-todo-release.p12 \
  -storetype PKCS12 -alias pocket-todo -keyalg RSA -keysize 3072 -validity 10000
```

Enter a password when prompted. For a PKCS12 keystore, use the same password for the store and key secrets.

Create a GitHub Actions environment named `release`. Add these environment secrets.

| Secret | Value |
| --- | --- |
| `POCKET_TODO_KEYSTORE_BASE64` | Base64 encoding of the release keystore file |
| `POCKET_TODO_STORE_PASSWORD` | Keystore password |
| `POCKET_TODO_KEY_ALIAS` | Signing key alias |
| `POCKET_TODO_KEY_PASSWORD` | Signing key password |

Set the environment variable `POCKET_TODO_CERT_SHA256` under **Variables** in that environment to the signing certificate's SHA-256 fingerprint. You can read it from your keystore with `keytool -list -v -keystore /path/to/pocket-todo.jks`. The workflow checks the fingerprint before attaching the APK.

## Publish

Set `versionName` and `versionCode` in `app/build.gradle.kts`. After the candidate is tested and merged to `main`, push a tag matching the version name with a leading `v`, for example `v1.0.0-beta.1`. The release workflow runs the checks, signs and verifies the APK, and publishes it with `SHA256SUMS`. Tags with a suffix are published as prereleases.

## Google Play

The release workflow also builds a signed app bundle and keeps it for 90 days as an artifact of the run, named
`pocket-todo-v…-play-bundle`. Download it from the run's page under Actions and upload it in Play Console.

- When turning on Play App Signing, choose to provide the existing release key, so that GitHub installs can
  update from Play.
- Store listing privacy policy address: <https://github.com/kkedia803/pocket-todo/blob/main/PRIVACY.md>
- Play rejects a `versionCode` it has already seen, so raise it for every upload.
- What still needs doing is listed in [the readiness review](PLAY_STORE_REVIEW.md).
