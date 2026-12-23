# Appearance

How glass components look: color, shape, size and the glass itself. Follow
these so a new component sits naturally next to the existing ones. How they
move is in [motion.md](motion.md).

---

## Color: one family, container plus accent

A component draws from **one Material color family**, primary by default:

| Role | Use |
|---|---|
| Container / on-container | Resting pieces: pills, side buttons, menu items, a toolbar's bar |
| Accent / on-accent | The active or emphasized piece: a playing play button, a toolbar's FAB, a menu's close button |

- The container color becomes the **glass tint**, at about 75% alpha, so the
  backdrop still shows through. Content colors draw on top of it.
- **Don't mix families across components that sit together.** Secondary
  pieces with a tertiary accent, or one component in secondary next to
  others in primary, reads as two systems. Pick one family per screen.
- Offer the other families (secondary, tertiary) as alternatives, but keep
  primary the default.

## Theme

- Build the scheme from **one seed color** (Tonal Spot is the calmest
  palette style and the default) or from the wallpaper's dynamic colors.
- **Animate every color role** when the seed or light/dark mode changes, so
  glass tints fade between palettes instead of snapping.
- Type is a single variable family across Material's type scale, with the
  optical size matched to each style's size. Headings get emphasis from
  weight, not size.

## Shapes

- **Pills at rest:** corner radius is half the height.
- **FABs** keep Material's corner per size (below), and morph to a circle
  when they become a close button.
- **Pressed:** every piece squishes to one even rounded rect, with a corner
  that steps with height (see [motion.md](motion.md#6-one-press-formula-for-every-piece)).
- **State is shape:** a piece can change shape with its state, like a play
  button that's a pill while paused and a rounded rect while playing.

## Sizes and gaps

| Piece | Size |
|---|---|
| Media controls | 96dp tall: side buttons 64dp wide, play 128dp |
| Floating toolbar bar | 64dp tall, hugging its buttons with 8dp padding |
| FABs | 56dp / 16dp corner, 80dp / 20dp, 96dp / 28dp |
| Menu items | 56dp-tall pills, hugging their content |

- A menu's FAB reads best at the middle size; a toolbar's FAB at the
  smallest, beside its 64dp bar.
- **Gaps:** 8dp between neighboring pieces, 4dp between stacked menu items.
  Pieces are separate shapes at rest, so a gap is always visible.

## Glass

| Setting | Default | What it does |
|---|---|---|
| Bevel width | 20dp | How far in from the edge the surface curves |
| Extrusion | 6dp | How tall the surface is; more bends the backdrop further |
| Refraction strength | 100 | How strongly the bevel bends what's behind |
| Chromatic aberration | 32 | Color fringing at the bevel |
| Blur | 2dp | Softens the backdrop; drop to 1dp over video |

The bevel was tuned on 96dp pieces. On smaller pieces it's a bigger share of
the shape and reads more warped, so scale it with the piece's height.

**Glass floats above content.** Put it only on the fixed, floating layer
(toolbars, FABs, controls), never on content that scrolls.

## Backdrops for judging glass

- **A dot grid** in theme colors (surface with primary dots, about 24dp
  apart) shows exactly how each component bends what's behind it. Use it to
  compare components.
- **Busy photos** show how the glass reads in a realistic app.
