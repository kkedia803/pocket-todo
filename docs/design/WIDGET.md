# Widget redesign: decision

**Status:** decided on 27 December 2026. **Not built yet.** The app still ships the old widget.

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

## To settle before building

- Light mode: does the widget stay dark, or get a light version?
- The **Done** fold and the page arrows aren't in the picture. Where do they go when there are more than five tasks?
- The small sizes (next up 4×1 and compact 2×2): only an early picture exists, not yet approved.
- Simple list setting: does it change anything here? The rows are already quiet.

## Limits to expect

The picture uses the Figtree font. A home screen widget will most likely have to use the phone's own font, so
where a long title is cut off will differ.

## Options considered

The four layouts first compared (layout 4 was chosen):

![All four layouts](widget-options.png)

Ways of adding **»**, with a long task name. 4D, which wraps long names onto two lines, was not chosen.

![Long task names](widget-long-names.png)
