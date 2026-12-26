# UI and UX: research and concept mockups

December 2026. Direction only, not a finished design.

![Home screen, now and proposed](home.png)

![Quick add, first run and widget](screens.png)

## Principles worth following

| Principle | Source | For Pocket Todo |
|---|---|---|
| A widget should highlight one main use | [Android widget design](https://developer.android.com/design/ui/mobile/guides/widgets) | Make it "see today and tick off". Tabs and mic compete for space |
| Widgets should fill their cells, adapt to size, and follow dark and dynamic colour | same | Already largely done; keep it |
| Empty screens should say what's going on, teach, and offer the next step | [Nielsen Norman Group](https://www.nngroup.com/articles/empty-state-interface-design/) | The first-run screen above |
| Put the strongest styling on the most important action | [Material 3 Expressive guide (third party)](https://www.floow.design/blog/material-design-3-expressive-real-android-screens) | One prominent add control |
| Don't rely on colour alone; keep touch targets at 48 dp | [Android accessibility](https://developer.android.com/guide/topics/ui/accessibility/principles) | "!" on high priority |

## Similar apps

Based on their own sites and third-party comparisons, not on hands-on use.

| App | Known for | Take | Avoid |
|---|---|---|---|
| [Todoist](https://www.todoist.com/features) | Fast plain-language Quick Add | Show what was understood as you type | |
| [TickTick](https://ticktick.com/) | Very broad: habits, timer, calendar views | Voice capture up front | Density; reviewers call it cluttered with everything on |
| [Things 3](https://culturedcode.com/things/) | Calm, praised design (Apple only) | Generous spacing, clear grouping, few controls | |
| [Tasks.org](https://tasks.org/) | Open source, very customisable | Good proof that offline and private is a selling point | Too many options to start with (my judgement) |
| Microsoft To Do (retiring June 2027, see `docs/USER_COMPLAINTS.md`) | Simple, free | A focused "today" view | |

Pocket Todo's edge is **offline, private, widget first, calm**. Every change should protect that.

## Galleries to browse

Dribbble and Behance blocked automated access, so **I have not seen these** and nothing above is copied from
them.

- [Dribbble: todo app](https://dribbble.com/tags/todo-app)
- [Dribbble: minimal todo](https://dribbble.com/search/minimal-todo)
- [Dribbble: task management mobile app](https://dribbble.com/tags/task-management-mobile-app)
- [Dribbble shot: Task Management App UI Design, Rifat Sarkar for Rinex](https://dribbble.com/shots/17982564-Task-Management-App-UI-Design-To-do-list-Task-Schedule)
- [Behance: to-do list app](https://www.behance.net/search/projects/to-do%20list%20app)

## Suggested order

1. Words instead of `»` on the widget, "!" for high priority, and a better first-run screen. Small changes.
2. Group carried-over tasks and add the day's progress bar.
3. One add bar in place of the floating button, and a shorter quick-add sheet.
4. Try the widget without tabs on a few users before removing them.

The mockups also drop the header's widget button and the swipe hint. Both need a new home (Settings, and a
one-time tip).

To change the mockups: edit `mockups.py`, then `python3 docs/ui/mockups.py && node docs/ui/render.js`.
