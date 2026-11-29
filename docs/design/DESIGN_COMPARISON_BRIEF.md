# Design Comparison Brief — Screen Masters vs Implementation Renders

> Binding for every design comparison commissioned under the client directive
> of 2026-11-27: screen masters are the design standard. A screen is implemented
> only when a matching-state render beside its master shows compliance.
> Comparison is always **whole-screen, side by side** (master left, app render
> right, same 412×916 dp portrait viewport, same theme), never cropped or
> component-only.

## Masters

| # | Screen | Light master | Dark master |
|---|---|---|---|
| S01 | Open / empty state (no document loaded) | `S01_open_empty_light.svg` | `S01_open_empty_dark.svg` |
| S02 | Document surface with top/bottom bars | `S02_document_surface_light.svg` | `S02_document_surface_dark.svg` |
| S03 | Pen sheet (colour + thickness, velocity affordance) | `S03_pen_sheet_light.svg` | `S03_pen_sheet_dark.svg` |
| S04 | Signature capture sheet (draw, Clear / Place on page) | `S04_signature_capture_place_light.svg` | `S04_signature_capture_place_dark.svg` |
| S04b | Placed-signature state (move/rescale handles, Delete / Done) | `S04b_signature_place_light.svg` | `S04b_signature_place_dark.svg` |
| S05 | Field editors (text + IME, dropdown, radio group, Done) | `S05_field_editors_light.svg` | `S05_field_editors_dark.svg` |
| S06 | Free-text item (placed, selected, size stepper, Done) | `S06_free_text_light.svg` | `S06_free_text_dark.svg` |
| S07 | Export / share dialog (flattened vs prefilled) | `S07_export_share_light.svg` | `S07_export_share_dark.svg` |

All 16 files are well-formed XML at 412×916; light/dark pairs are
structurally identical (normalised diff: colours only). All strings English.
Minimalist, sleek, no decorative chrome.

## Geometry standard (measured from the masters)

- Viewport 412×916 dp. System status band y 0–24 (exempt, §Insets).
- Top app bar y 24–88 (64 dp) on every screen; title 22 sp, baseline y 64
  (x 16 on S01; x 64 beside the 48 dp back button on document screens).
- Page-indicator band y 88–124 (36 dp, S02/S04b/S06/S07 only), 13 sp centred.
- PDF page frame x 36, w 340, h 480 (A4 ratio 0.708), y 140–620 on every
  document screen; 4 dp corners; never resized between masters.
- S02 bottom bar y 636–892 (256 dp): prev/slider/next row (slider track
  x 88–324, thumb cx 147 = 3/12 of track), page-jump row (label + 56 dp
  outlined field + filled Go), three equal 104×48 segmented pills.
- Bottom sheets: top corners 28 dp, bottom corners square (extend behind the
  gesture inset); 32×4 dp drag handle. Dialog S07: inset 36 dp all round,
  container 28 dp, surfaceContainerHigh.
- Type scale: app-bar title 22 sp; sheet/dialog titles 20 sp; body 14–15 sp;
  captions 11–13 sp. Touch targets ≥ 44 dp (icon buttons 48 dp; swatches
  44 dp circles; buttons 48 dp tall). Caret rule: a text caret is drawn
  **iff** the system IME is visible (S05); unfocused fields show no caret (S06).

## Colour roles (same role in both themes; M3 tokens only)

- Light: primary `#6750A4`, onPrimary `#FFFFFF`, primaryContainer `#EADDFF`,
  onPrimaryContainer `#21005D`, surface `#FEF7FF`, onSurface `#1D1B20`,
  onSurfaceVariant `#49454F`, surfaceContainerLow `#F7F2FA`,
  surfaceContainerHigh `#ECE6F0`, surfaceContainerHighest `#E6E0E9`,
  outline `#79747E`, outlineVariant `#CAC4D0`, page `#FFFFFF`.
- Dark: primary `#D0BCFF`, onPrimary `#381E72`, primaryContainer `#4F378B`,
  onPrimaryContainer `#EADDFF`, surface `#141218`, onSurface `#E6E0E9`,
  onSurfaceVariant `#CAC4D0`, surfaceContainerLow `#1D1B20`,
  surfaceContainerHigh `#2B2930`, surfaceContainerHighest `#37343E`,
  outline `#938F99`, outlineVariant `#49454F`, page `#2B2930`.
- Scrim `rgba(0,0,0,0.32)` in both themes. Pen-ink blue `#1D4ED8` is page
  content, identical in both themes. Selected states use primary /
  primaryContainer; the black pen swatch is selected in **both** themes.

## Component forms (Material 3)

- Selected radio: primary disc r 10 with surface-coloured inner dot r 4.5;
  unselected: 2 dp outline ring. Checkbox 18 dp, r 2. Sliders: active track
  primary, inactive track surfaceContainerHighest, thumb primary r 10.
- Text fields r 4; focused field 2 dp primary stroke. Dropdown caret trailing
  at the field end. Sheet handle 32×4. Buttons full-pill (r = half height);
  filled = primary, outlined = outline stroke + primary label.
- Iconography maps 1:1 to Material Symbols (24 dp glyphs on 48 dp targets):
  top-bar back = `arrow_back`, share = `share`, overflow = `more_vert`;
  pager arrows = chevron pair; filename trailing icon = `edit`;
  dropdown caret = `arrow_drop_down`. The SVGs draw these shapes as paths
  (no font dependency); implementations use the Material Symbols font.

## Insets and exemptions

- System-owned surfaces are exempt from the four criteria: status band
  (0–24), gesture inset (892–916, 108×4 pill), and the system IME area
  (S05 bottom region, labelled "reference only"). Sheets run edge-to-edge
  behind the gesture pill; the S02 bottom bar ends at y 892.
- Overflow menu (behind `more_vert`) is specified, not drawn open:
  Open PDF · Export / Share… · Flatten a copy · Remove from recents · About.
  The visible share icon in the S02/S04b/S06 top bar is the primary export
  entry point (F5).

## Matching-state definitions (render this app state beside the master)

- **S01:** fresh start with no document: kill app state / clear recent, launch
  via launcher icon (not via share intent). Top bar only, empty illustration,
  "No document open" copy, single "Open PDF" button.
- **S02:** `contract.pdf` (12 pages) open at page 3, one text field filled
  ("Jane Appleseed"), one checkbox checked. File-name title, share + overflow
  actions, "Page 3 of 12" band, pager with slider thumb at 3/12 (cx 147),
  page-jump row (field "3" + Go), Pen/Text/Sign segmented pills (Pen selected).
- **S03:** S02 state + pen sheet open: black swatch selected, thickness 3.0 pt,
  tapered velocity preview stroke, Cancel/Done, dimmed page behind.
- **S04:** signature capture sheet open with one drawn stroke in the dotted
  box, Clear / "Place on page" buttons; page behind plain (no placement).
- **S04b:** signature placed on the page: dashed placement frame with four
  corner handles, sheet with "Drag to move…" instruction, Delete / Done.
- **S05:** `form.pdf` with "Address line 2" focused: sheet with focused field
  + caret, Country dropdown "Germany" (closed, trailing caret),
  delivery-preference radios (Home selected), Done commit button, open
  system IME.
- **S06:** `notes.pdf` with one free-text item "Received, thanks!" placed and
  selected (dashed frame, handle); sheet field unfocused (no caret, no IME);
  A− / 18 pt / A+ stepper and Done.
- **S07:** S02 state + Export dialog: "Flattened final PDF" selected, filename
  field `contract-signed.pdf` with trailing edit icon, Cancel / Share…
  buttons, single save-and-share caption.

Each pair is rendered in the **same theme** (light master ↔ light render, dark
master ↔ dark render); both themes are judged separately.

## Explicit non-goals (no master; not judged)

Dropdown option list (open), signature-field tap → pen auto-switch,
inking-active page state (undo/redo, exit pen), open overflow menu,
free-text item deletion, IME autocorrect/suggestion behaviour.

## Whole-screen side-by-side judgement criteria

Score each criterion **pass / minor deviation / fail** per screen per theme.
A screen passes only if all four criteria pass (minor deviations allowed
solely for PDF page-content pixels, never for app chrome).

1. **Composition** — app bar 24–88, indicator band 88–124, page frame
   340×480 at y 140, S02 bottom bar 636–892, sheet top radius 28 (square
   bottom), dialog inset 36; element order and spacing match the master;
   no extra chrome, no missing affordance; scrim dims the background on
   S03–S07.
2. **Colour roles** — surfaces, primary/primaryContainer fills, on-surface text
   hierarchy and outline strokes use the M3 roles tabled above for the judged
   theme; selected states (swatch ring, radio disc, checked box, slider
   thumb + active track) use primary/primaryContainer; no hard-coded greys
   or brand colours in chrome.
3. **Hierarchy** — app-bar title 22 sp, sheet/dialog titles 20 sp, body
   14–15 sp, captions 11–13 sp; primary action is the filled button,
   secondary is outlined; focused field carries the 2 dp primary stroke;
   page content stays visually subordinate to bars/sheets.
4. **Action shapes** — buttons full-pill (radius = half height), radio /
   slider / checkbox in the M3 forms tabled above; sheets carry the 32×4 dp
   drag handle; touch targets ≥ 44 dp; capture box dotted primary border;
   placement frame dashed primary with four circular corner handles;
   icons match the specified Material Symbols shapes.

## Procedure

1. Render the matching state at 412×916, same theme, system font size 1.0.
2. Place master left, render right, full-bleed, no scaling or cropping.
3. Judge the four criteria; record verdict + evidence (screenshot ref) per
   screen per theme. Failing screens return to implementation with the exact
   criterion and region cited.
