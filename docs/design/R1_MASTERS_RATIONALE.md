# R1 masters rationale — S04c recapture + landscape variants

Design seat only. No acceptance, review, or validation judgement is expressed here.

## Source idiom (existing 16 masters)

- Portrait viewport 412x916; status bar 24, app bar 64 (#F7F2FA light / #1D1B20 dark).
- Bottom sheets: full-bleed rounded-top path, drag handle 32x4, title 20sp, hint 12-13sp
  secondary, action row = outlined pill (left) + filled pill (right), each h48, rx24.
- Mode pills: selected = #EADDFF/#21005D (light), #4F378B/#EADDFF (dark);
  unselected = #E6E0E9 (light), #37343E (dark). Ink is always #1D4ED8.
- 48dp touch targets, 24dp side margins, gesture inset 24 at the bottom.

## S04c — signature recapture (portrait, same sheet geometry as S04)

- Sheet starts at y=328, identical path/handle/title metrics to S04.
- The dashed capture box shows the SAVED signature drawn with the masters' placed-ink
  stroke (#1D4ED8, 3.5, round caps) — visually "the current signature, as placed".
- Title changes Draw signature -> Your signature; hint reads
  "Saved signature, shown as placed. Replace it below."
- Action row keeps the masters' pill idiom: outlined "Capture new" (left, replaces
  "Clear" position) + filled "Place on page" (right, unchanged). Tapping "Capture new"
  returns the box to the blank S04 capture state; saving replaces the stored signature.
- Footnote: "Capturing a new signature replaces the one above." (DR-4 fix: re-entry
  is always one tap away, never a dead end.)

## Landscape idiom (viewport 916x412)

Landscape rule: the DOCUMENT is always the dominant area (>= 57% of viewport width);
chrome/controls never exceed ~38%. Proportions are drawn as spec labels inside each SVG.

| Screen | Document | Control surface | Document share |
|---|---|---|---|
| S02 | 620 wide, full content height | right rail 256 wide (28%), full content height | 68% |
| S03 | 520 wide, fully visible | right side sheet 348 wide (38%) | 57% |
| S04b | 520 wide with handles | right side sheet 348 wide (38%) | 57% |

- S02: the portrait bottom stack (page nav + go-to + Pen/Text/Sign) becomes a vertical
  rail: prev/next 48dp targets flanking the progress bar, a condensed go-to row (h40),
  then the three mode pills stacked full-rail-width (h48 each, same selected/unselected
  fills as portrait). Page indicator moves into the app bar. This makes the DR-11
  failure ("menu so large that no document is visible") structurally impossible:
  the rail is width-capped at 28% and the document keeps 68%.
- S03/S04b: bottom sheets become RIGHT side sheets (same surface fill, scrim
  rgba(0,0,0,0.32), handle kept horizontal at sheet top for idiom continuity).
  Controls keep portrait order and shapes: swatch row r18 (fits 300 inner width),
  slider + value, velocity preview, Cancel/Done pills side by side (h44, rx22 —
  proportionally identical to h48 pills on the narrower portrait sheet).
- S04b side sheet adds a full-width outlined "Capture new signature" pill below
  Delete/Done, binding the DR-4 re-capture entry to the placement state too.
- Minimums the implementation must respect: document width >= 0.55 * viewport width
  in landscape; rail/sheet width <= 0.40 * viewport width; all touch targets >= 40dp
  (48dp where the portrait master uses 48dp); document content height fully visible
  (no control may overlay the page rect).
