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
- The dashed capture box shows the SAVED signature drawn as placed ink
  (#1D4ED8, 2.5, no cap — the same stroke as the placed signature in S04b).
  The S04/S04c capture-box stroke (3.5, round caps) is the live-capture stroke
  and is not used for saved/placed ink.
- Title changes Draw signature -> Your signature; hint reads
  "Saved signature, shown as placed. Replace it below."
- Action row keeps the masters' pill idiom: outlined "Capture new" (left, replaces
  "Clear" position) + filled "Place on page" (right, unchanged). Tapping "Capture new"
  returns the box to the blank S04 capture state; saving replaces the stored signature.
- Footnote: "Capturing a new signature replaces the one above." (DR-4 fix: re-entry
  is always one tap away, never a dead end.)

## Landscape idiom (viewport 916x412)

Landscape rule: the DOCUMENT is always the dominant area (minimum 55% of viewport
width — drawn 57% for S03/S04b, 68% for S02); chrome/controls never exceed 40%
of viewport width (drawn 28% for the S02 rail, 38% for the S03/S04b side sheets).
The proportion labels inside each SVG (e.g. "document 520/916 = 57%") are spec
annotations, not UI, and are exempt from the touch-target floors below.

| Screen | Document | Control surface | Document share |
|---|---|---|---|
| S02 | 620 wide, full content height | right rail 256 wide (28%), full content height | 68% |
| S03 | 520 wide, fully visible | right side sheet 348 wide (38%) | 57% |
| S04b | 520 wide with handles | right side sheet 348 wide (38%) | 57% |

- S02: the portrait bottom stack (page nav + go-to + Pen/Text/Sign) becomes a vertical
  rail: prev/next 48x44dp targets flanking the progress bar, a condensed go-to row
  (field h44, Go pill h44), then the three mode pills stacked full-rail-width
  (h48 each, same selected/unselected fills as portrait). Page indicator moves
  into the app bar. This makes the DR-11 failure ("menu so large that no document
  is visible") structurally impossible: the rail is width-capped at 28% and the
  document keeps 68%.
- S03: the bottom sheet becomes a RIGHT side sheet (same surface fill, scrim
  rgba(0,0,0,0.32) as the portrait sheet, handle kept horizontal at sheet top for
  idiom continuity). Controls keep portrait order and shapes: swatch row r22
  (44dp touch diameter, 56dp pitch — 268 of 300 inner width), slider + value,
  velocity preview, Cancel/Done pills side by side (h48, rx24, as portrait).
- S04b: the bottom sheet becomes a RIGHT side sheet with its own surface fill but
  NO scrim — the placed signature stays directly draggable, as in the accepted
  portrait S04b. Controls match portrait S04b exactly: Delete/Done pills side by
  side (h48, rx24). No re-capture control here — re-capture is served by S04c in
  both orientations, so orientation adds no affordances.
- Floors the implementation must respect (single rule, used consistently): every
  touch target is at least 44dp in each dimension; buttons (pills, Go) are at
  least 48dp tall; colour swatches are 44dp in diameter. Document content height
  is fully visible: no control may overlay the page rect (the document's visible
  page bounds — the white/dark page rectangle, 620x268 on S02, 520x268 on
  S03/S04b landscape).
