# What people complain about in to-do and habit apps

Researched December 2026 through web search and a few pages read directly.

**How much to trust this:** the evidence is uneven. Much of it is review blogs, some run by competitors.
I found no usable Reddit threads, and Capterra and Android Authority blocked access. Read the themes as
leads to test with your own users, not as measured facts.

## The main complaints

| Complaint | Where it shows up | Pocket Todo today |
|---|---|---|
| **Paywalls and rising prices** | [Todoist](https://apppricer.com/app/572688855), [TickTick](https://www.capterra.com/p/170641/TickTick/reviews/), [habit apps](https://dev.to/eltacrew/i-read-18464-reviews-of-6-habit-tracker-apps-the-1-upvoted-complaint-is-something-none-of-them-go9) | **Solved.** Free and MIT licensed |
| **Reminders late or missing** | the same habit-app study, TickTick, Todoist | **Partly.** PR #2 fixes one cause. Phone makers can still [kill background apps](https://dontkillmyapp.com/) |
| **Widgets that break or don't update** | [Todoist](https://apppricer.com/app/572688855), habit apps | **Strength, unproven.** Needs testing on Samsung, Xiaomi, OnePlus |
| **Lost data, weak backup** | habit apps, [Todoist](https://uk.trustpilot.com/review/todoist.com) | **Mostly solved.** Verified backups, restore with undo. Daily backup is off until a folder is chosen |
| **Sync problems** | Todoist, TickTick, [Habitica](https://productivity-apps.com/apps/habitica) | **No sync.** No sync bugs, but no second device |
| **Clutter and learning curve** | [TickTick](https://besttodoapps.com/reviews/ticktick), [Todoist](https://uk.trustpilot.com/review/todoist.com) ("rigid and over-structured") | **Good.** Keep it that way |
| **Limited repeat rules** | [Google Tasks](https://tasksboard.com/blog/google-tasks-review) (blog) | **Gap.** Daily, weekdays, weekly, monthly only. No "Tue and Thu" or "every 2 weeks" |
| **Can't correct yesterday** | Loop, in the habit-app study (its most upvoted single review) | **Gap.** A task can't be marked as done on an earlier day |
| **Ads and tracking** | habit apps | **Solved.** Neither |
| **Accounts, email and slow support** | [Todoist](https://uk.trustpilot.com/review/todoist.com): hard to unsubscribe or delete | **Solved** for accounts. Support is just you |
| **Long overdue lists cause guilt** | [blogs only](https://www.taskloco.com/articles/the-guilt-of-an-abandoned-to-do-list.html), no research found | **Risk.** Carry-over piles up, and History shows streaks |

The [habit-app study](https://dev.to/eltacrew/i-read-18464-reviews-of-6-habit-tracker-apps-the-1-upvoted-complaint-is-something-none-of-them-go9)
is the only one with counts: 1,920 low-star Google Play reviews of six apps, sorted by keyword. Paywall 450,
notifications 267, crashes 171, lost data 149, widget 141, ads 100, confusing 98, tracking 52. Its author
sells a competing app.

## Microsoft To Do is closing

[Windows Latest](https://www.windowslatest.com/2026/11/22/do-you-actually-hate-your-users-people-are-fed-up-as-microsoft-keeps-killing-apps-they-love-from-mail-to-to-do-and-yours-could-be-next/)
and [Office Watch](https://office-watch.com/2026/microsoft-to-do-retirement/) report that it retires on
**30 June 2027**. Work accounts move to Planner; personal accounts get no replacement. People praised it for
being free and simple.

That is an opening. Those users will want to **bring their tasks with them**, and Pocket Todo can only
restore its own backups. Check what Microsoft's export produces before promising an import.

## What I'd do, in order

1. **Reliability first:** test reminders and the widget on several phone brands. Point people to the fix for
   their phone when a reminder is late (the settings link already exists).
2. **Turn backups into a habit:** suggest choosing a backup folder after a few days of use.
3. **Import** from Microsoft To Do, before June 2027.
4. **Custom repeats** ("every 2 weeks", chosen weekdays).
5. **A gentle reset** for piled-up tasks: move several to Someday at once.
6. Let people mark something done "yesterday".

Skip accounts, sync, habits, timers and calendar views unless your users ask. More features is itself a
common complaint.
