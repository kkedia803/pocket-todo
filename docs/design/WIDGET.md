# Widget redesign: decision

**Status:** decided on 27 December 2026 and built.

## Chosen: 4B, "Quiet rows, two lines"

![The chosen widget](widget-chosen.png)

For the large widget:

- A dark background, matching the app's header card.
- A short header: "Today" with the number left in orange, then the mic and add buttons.
- Dark rows. Colour marks only the circle and the detail line: orange for high priority, yellow for carried
  over, mint and grey for everything else.
- The title on the first line, cut off with "…" when long. The time, priority, repeat or carried-over note
  on the second.
- A **»** button on every row, to move the task to tomorrow.
- Tapping the circle finishes a task.
- Today, Upcoming and Someday as pills at the bottom.
- Five tasks visible.

## How the open questions were settled

- The widget stays dark in both system themes and whatever the app's theme setting is.
- **✓ n** (show finished tasks) and the page arrows sit beside the tabs. On narrow widgets they get their own line.
- The small sizes use the same dark rows, one line each in the 2×2.
- The simple list setting has no effect on the widget.
- **»** appears in Today only, where moving to tomorrow makes sense.

## Differences from the picture

A home screen widget uses the phone's own font, so long titles are cut at a different point. The tabs leave out the
count, which the header already shows. Medium priority is named on the second line, as in the app.

## Options considered

The four layouts first compared (layout 4 was chosen):

![All four layouts](widget-options.png)

Ways of adding **»**, with a long task name. 4D, which wraps long names onto two lines, was not chosen.

![Long task names](widget-long-names.png)
