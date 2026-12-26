# Can I tell who installs Pocket Todo from GitHub, and whether they use it?

Researched December 2026.

## Short answer

| Question | Possible today, with no app change? |
|---|---|
| How many times was the APK downloaded? | **Yes**, roughly |
| Where did visitors come from? | **Yes**, for the last 14 days |
| How many installed it? | **No** |
| How many still use it? | **No** |
| Who are they? | **No**, and it shouldn't be |

The app has no internet permission, so it cannot report anything. GitHub sees a download, never what
happens on the phone. Knowing about installs or use means the app has to send something.

## What you get for free

**Download counts.** Every release file has a
[`download_count`](https://docs.github.com/en/rest/releases/assets). `tools/download_counts.sh` prints it
with today's date. Read it with care:

- It counts downloads, not installs or people.
- Updates count again, so one user who installs five releases is five downloads.
- Bots and mirrors are probably included.
- It is a running total with no history, so save it regularly (weekly is plenty).
- Replacing a release file starts its count again.

A useful trick: a few days after a new release, its downloads are a rough sign of how many people
still care enough to update.

**Repository traffic.** *Insights → Traffic* shows views, clones and referring sites for
[the last 14 days only](https://docs.github.com/en/rest/metrics/traffic). Look after posting on Reddit to
see which post brought people.

**What people tell you.** GitHub Issues and Discussions, and replies to your posts. For a first beta this
is worth more than any number.

## If you want real usage numbers

| Option | What you learn | Cost to the app |
|---|---|---|
| **A. Feedback button** that opens a pre-filled GitHub issue or email | What a few motivated people think | None. No permission needed; the browser or mail app sends it |
| **B. Opt-in anonymous ping**, off by default | Active installs, app and Android version, among those who agree | Adds `INTERNET`; needs a server or service and a privacy policy |
| **C. Play Console** (once on Play) | Installs, uninstalls, active devices, crashes | None, but only for Play installs |
| D. Analytics on by default (Firebase and the like) | Most complete | Breaks the app's promise; F-Droid and IzzyOnDroid flag or reject it. **Don't** |

### About option B

- **Stores:** F-Droid applies its [Tracking warning](https://f-droid.org/en/docs/Anti-Features/) to apps that
  report activity by default or without asking. Opt-in and off by default avoids it.
  [IzzyOnDroid advises the same](https://izzyondroid.org/docs/devpractices/).
- **What to send:** once a day at most: app version, Android version, and a month stamp. No task text, no
  titles, no device ID. To count monthly actives without any ID, the app sends "first ping this month" once
  per month, and you count those.
- **Service:** [Aptabase](https://aptabase.com) (open source, Kotlin SDK, can be self-hosted) or
  [TelemetryDeck](https://telemetrydeck.com) (hosted). Check current free limits; published figures disagree.
  A tiny endpoint of your own is also enough for a single counter.
- **Opt-in bias:** only some users will agree, so read the numbers as a trend, not a total.
- **Law:** a stable random ID is usually treated as personal data under GDPR, and India's DPDP notice and
  consent duties are [scheduled for May 2027](https://en.wikipedia.org/wiki/Digital_Personal_Data_Protection_Rules,_2025).
  Sending no ID keeps this simple. This is not legal advice.
- **The real cost:** "No internet permission" is your strongest privacy claim and anyone can check it.
  Option B gives it up, even for people who never opt in.

## Recommendation

1. **Now:** option A, plus saving the download counts weekly. No change to the privacy promise.
2. **After the beta,** only if a decision actually depends on usage numbers: consider option B, perhaps in a
   separate build so the default APK keeps no internet permission.
3. **On Play:** use the Console's own statistics. Add nothing.

## Not verified

- The 14-day traffic window comes from prior knowledge of GitHub; I did not re-check it.
- How GitHub treats bot or repeated downloads; it doesn't say in what I read.
- Current pricing of the services named.
