# Motion

What makes glass components feel good, so new components can reuse it. How
they look (color, sizes, glass) is in [appearance.md](appearance.md).

The idea in one line: **Material 3 Expressive's shapes, color roles and
spring motion, rendered as one liquid glass surface that gets gooey while it
moves and goes crisp when it rests.**

---

## The principles

### 1. One surface, many shapes

Every piece of a component renders as part of **one surface**: a single
smooth union of shapes, not separate cards. That's why buttons can melt into
each other at all. Merging isn't an effect added on top; it comes from the
distance between shapes plus a merge radius.

- Two shapes a gap apart only bridge once the merge radius passes twice the
  gap. Size merge radii against the resting gap.
- Hidden pieces don't disappear: they're **tucked behind** the main shape and
  come out from its edge. Things come *out of* the glass; they don't fade in
  next to it.
- **Pick one anchor point and come out of it.** If every item emerges from
  the same spot, the motion reads as one source.

### 2. Gooey in motion, crisp at rest

The merge radius is always animated and is **0 at rest**. It only grows
while something travels, along a bell curve over the travel progress `t`:

```
merge = TravelMerge * 4t(1 - t)      // TravelMerge ≈ 60dp
```

It peaks mid-flight and is 0 at both ends, so shapes bridge as they leave
and pinch off before they settle.

**Travel is the only merge.** A resting merge breaks "crisp at rest", and a
press reads well enough from the squish, growth and shove (§6) without
blobbing. A resting component should read as distinct, tidy Material shapes.
The goo is a transition, not a style.

When pieces move independently, give each its own merge radius so one can
reach out while the rest stay crisp.

### 3. Lead and lag: two springs, one gesture

The finger drives an **actor** on a stiffer spring. Everything it affects
(the **reactors**) follows on a **softer, bouncier** spring:

| Role | Spring |
|---|---|
| Actor (the pressed piece) | Material's slow spatial spring |
| Reactors (its neighbors) | stiffness 60, damping 0.45 |

The difference between the two springs is what you feel. The actor grows
into the gap before the neighbors move, so the gap squeezes first; then the
neighbors get pushed clear, overshoot, and bounce back on release.
**Neighbors always give way.**

**Total size stays the same along the axis the pieces are lined up on.** A
row trades width; a column trades height. A pressed piece splits its growth
between its neighbors on either side (all of it from one side if it only has
one), and until they give it up, the growth comes out of the gap.

### 4. Choreograph sub-phases from one driver

Don't run a separate timer for each sub-animation. Drive a piece from **one
spring value** (`expansion`, 0 to 1) and remap ranges off it:

```kotlin
val collapse = 1f - expansion
val shrink   = ((collapse - 0.35f) / 0.65f).coerceIn(0f, 1f)  // starts 35% into the collapse
val widen    = ((expansion - 0.6f) / 0.4f).coerceIn(0f, 1f)   // starts 60% into the expand
val alpha    = (1f - collapse / 0.2f).coerceIn(0f, 1f)        // content gone in the first 20%
val travel   = (4f * expansion * collapse).coerceIn(0f, 1f)   // the merge bell
```

That gives a fixed order that stays in sync even when interrupted halfway:

1. **Content leaves first.** Icons and labels fade out before any blobbing.
   Coming back, they fade in only after the shapes have pinched off, so text
   never sits on goo.
2. **Shapes travel at full size**, so they're big enough to blob into the
   target when they arrive. Then they shrink away behind the main shape.
3. **Travel compact, then unroll.** Going out, a menu item travels as a
   circle (a bead) and widens into its pill only once it has mostly pinched
   off. Widening while still bridged smears the goo sideways.

**Content that changes size:** measure it unbounded and pin it to the anchor
side. While the glass is still narrow, the content spills past it (faded
out) instead of being squashed and reflowing.

### 5. Playful going out, calm coming in

| Direction | Spring |
|---|---|
| Out / expand | Low bouncy, very low stiffness: flings past its spot, settles back |
| In / collapse | No bounce, very low stiffness: slides in and merges smoothly |

- Set a tiny visibility threshold (0.0001) on progress springs so the tail
  doesn't snap.
- **Very low stiffness is the default.** Low stiffness reads fast and
  jarring next to the travel merge.
- **A main shape that moves needs the slow spring.** A toolbar that
  recenters on every toggle jolts at anything stiffer.
- **Several pieces: one spring each, staggered** about 40ms apart: nearest
  the source first going out, farthest first coming back. A re-tap
  mid-flight must reverse smoothly: only pieces still at their start wait
  for their slot; one already moving turns around at once, keeping its
  velocity. No timed sequences.

### 6. One press formula for every piece

No ripples. Pressing is shown by the glass itself, and **every pressable
piece gets the same treatment**, FABs included:

1. **Morph** into one even rounded rect. The pressed corner steps with
   height: 8dp at 32dp tall, 12 at 40, 16 at 56–64, 20 at 96, 24 at 136. Use
   Material's fast spatial spring, so the shape changes faster than the size
   and reads as a squish. Round corners tighten; tight ones (a split button's
   or connected group's inner corners) round up to it.
2. **Scale up a little, uniformly**: 1.12× in width and height, taking the
   space from the neighbors (§3). Pieces of the same height grow equally
   tall, so a narrow piece next to a wide one doesn't shoot up past it.
3. **Neighbors squish and get pushed, never shrink across.** Only the pressed
   piece scales. A neighbor gets narrower along the layout axis and moves
   over; its other dimension doesn't change.
4. **Grow from the anchor, if there is one.** A FAB that items come out of
   keeps its anchored corner put. Everything else scales from its center.
5. **The whole shape presses, even with buttons inside.** A toolbar's bar
   squishes on a press anywhere on it, watching the touch without consuming
   it so its buttons still get their clicks.

State changes are morphs too.

### 7. Every tap gets the full bump

On release, wait until the press is about 75% of the way in before animating
back. A quick tap still plays almost the whole press. Launch the press so a
release doesn't cancel it; the release waits, then takes over.

### 8. Presses can sweep across siblings

In a menu, a press isn't stuck to the piece it started on. Slide from one
item to the next and the press moves with it; releasing clicks whatever is
under the finger, or nothing if it's off the items.

- A swept press should look exactly like a tap: same grow, squish and shove.
- A light haptic tick each time the press moves to a new piece.
- **Sticky hit-testing:** check the current piece first, gaps included.
  Pieces grow into the gaps when pressed, so plain hit-testing hands the
  press back and forth.
- Keep each piece's click semantics for accessibility.

### 9. Overshoot is part of the effect: clamp only what has to be

- Clamp press values at 0. Only pressing can take space.
- **Don't** clamp the reactor springs. Their dip below 0 on release is the
  neighbors bouncing back past their resting size.
- Let `expansion` overshoot along the travel axis (it flings items further
  out), but clamp what would look wrong, like a menu item growing wider than
  its content.
- Corner radii can spring below 0; the shader clamps them.

### 10. Animate in layout, not composition

Read animated values only in measure, layout and draw. A press then
re-lays out the component without recomposing it. Pass animations in as
lambdas, not as values read in composition.

- **Round edges, not sizes.** Compute positions in fractional pixels and
  round each edge at the very end. Rounding each size and stacking them adds
  the errors up, so untouched pieces jitter a pixel as springs cross .5.
- **Decide what the layout's size means.** Controls can size to the animated
  row, so a centered parent keeps them centered as buttons fly out. A menu
  can size to its fully expanded stack and never resize; overshoot and
  presses just draw outside it.

### 11. Color in motion

- State changes deepen a piece from its container role to its accent role
  (a play button starting to play, a FAB becoming a close button), on
  Material's default effects spring or off the same driver as the shape.
- Icon swaps crossfade on the fast effects spring, or transform off the
  driver (a plus rotating 45° into an X, wiggling with the bounce).

---

## Cheat sheet

| What | Value |
|---|---|
| Press growth (actor) | Slow spatial spring, 1.12× uniform |
| Neighbor shove (reactor) | stiffness 60, damping 0.45 |
| Corner morph | Fast spatial spring |
| Pressed corner | 8 / 12 / 16 / 20 / 24dp at 32 / 40 / 56 / 96 / 136dp tall |
| Expand (out) | Low bouncy, very low stiffness |
| Collapse (in) | No bounce, very low stiffness |
| Stagger | 40ms, nearest first out, farthest first in |
| Shrink delay | 35% of the collapse |
| Widen delay | 60% of the expand |
| Content fade | First 20% of the collapse, last 20% of the expand |
| Travel merge | 60dp × 4t(1 − t); the only merge |
| Press-and-release threshold | 0.75 |
| Tint and content color | Default effects spring |
| Icon swap | Crossfade on the fast effects spring |

## Checklist for a new component

- [ ] All pieces render as one glass surface
- [ ] Hidden pieces tucked behind the main shape, coming out of one anchor point
- [ ] Merging only from the travel bell: 0 at rest, no press or resting merge
- [ ] Every pressable piece: morph to the pressed corner and grow 1.12× from its center (or its anchor). No ripple, no special cases
- [ ] Actor/reactor spring pair; neighbors squish and get pushed; total size constant along the layout axis
- [ ] One expansion driver per piece, remapped into sub-phases (content fade → travel → widen or shrink)
- [ ] Bouncy out, calm in; staggered pieces reverse mid-flight without waiting
- [ ] Taps play the full press (0.75 threshold)
- [ ] Sibling pieces: sweep press with haptic ticks and sticky hit-testing
- [ ] Animated values read in layout and draw only; round edges, not sizes
- [ ] Colors, sizes and glass per [appearance.md](appearance.md), every setting exposed as a default
