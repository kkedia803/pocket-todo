# Widget redesign: decision

**Status:** decided on 27 December 2026. **Not built yet.** The app still ships the old widget.

## Chosen: layout 4, "Quiet rows"

![The chosen widget](widget-quiet-rows.png)

For the large widget:

- A dark background, matching the app's header card.
- A short header: "Today" with the number left in orange, then the mic and add buttons.
- One-line dark rows. Colour appears only in the circle: orange for high priority, yellow for carried over,
  mint for everything else. The time or status sits on the right.
- Today, Upcoming and Someday as pills at the bottom.
- Five tasks visible.

Tapping the circle finishes a task.

## Trade-off accepted

The layout has no **»** button, so a task is moved to tomorrow in the app, not from the widget.

## To settle before building

- Light mode: does the widget stay dark, or get a light version?
- The **Done** fold and the page arrows aren't in the picture. Where do they go when there are more than five tasks?
- The small sizes (next up 4×1 and compact 2×2): only an early picture exists, not yet approved.
- Simple list setting: does it change anything here? The rows are already quiet.

## Limits to expect

The picture uses the Figtree font. A home screen widget will most likely have to use the phone's own font.

## Options considered

![All four layouts](widget-options.png)
