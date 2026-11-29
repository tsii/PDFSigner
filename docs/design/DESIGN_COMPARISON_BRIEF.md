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
| S04 | Signature capture sheet + placement on page | `S04_signature_capture_place_light.svg` | `S04_signature_capture_place_dark.svg` |
| S05 | Field editors (text + IME, dropdown, radio group) | `S05_field_editors_light.svg` | `S05_field_editors_dark.svg` |
| S06 | Free-text item (place, typed, size affordance) | `S06_free_text_light.svg` | `S06_free_text_dark.svg` |
| S07 | Export / share dialog (flattened vs prefilled) | `S07_export_share_light.svg` | `S07_export_share_dark.svg` |

Material 3 roles used — light: primary `#6750A4`, surface `#FEF7FF`,
surfaceContainerLow `#F7F2FA`, primaryContainer `#EADDFF`;
dark: primary `#D0BCFF`, surface `#141218`, surfaceContainerLow `#1D1B20`,
primaryContainer `#4F378B`. All strings English. Minimalist, sleek, no
decorative chrome.

## Matching-state definitions (render this app state beside the master)

- **S01:** fresh start with no document: kill app state / clear recent, launch
  via launcher icon (not via share intent). Render must show top bar only,
  empty illustration, "No document open" copy, single "Open PDF" button.
- **S02:** `contract.pdf` (12 pages) open at page 3, one text field filled
  ("Jane Appleseed"), one checkbox checked. Top bar with file name, "Page 3
  of 12" indicator, bottom bar with prev/next arrows, slider at 3/12, "Go to
  page" row, Pen/Text/Sign segmented actions.
- **S03:** S02 state + pen sheet open: black swatch selected, thickness 3.0 pt,
  velocity preview stroke visible, Cancel/Done buttons, dimmed page behind.
- **S04:** signature capture sheet open with one drawn stroke in the dotted box,
  Clear / "Place on page" buttons; page behind shows the same signature inside
  a dashed placement frame with four corner handles.
- **S05:** `form.pdf` with "Address line 2" focused: bottom sheet with filled
  text field + caret, Country dropdown showing "Germany", delivery-preference
  radio group (Home selected), open IME with suggestion strip.
- **S06:** `notes.pdf` with one free-text item "Received, thanks!" selected
  (dashed frame, handle), sheet with same text + caret, A− / 18 pt / A+ stepper
  and Done.
- **S07:** S02 state + Export dialog: "Flattened final PDF" selected, filename
  field `contract-signed.pdf`, Cancel / Share… buttons, save-and-share caption.

Each pair is rendered in the **same theme** (light master ↔ light render, dark
master ↔ dark render); both themes are judged separately.

## Whole-screen side-by-side judgement criteria

Score each criterion **pass / minor deviation / fail** per screen per theme.
A screen passes only if all four criteria pass (minor deviations allowed
solely for PDF page-content pixels, never for app chrome).

1. **Composition** — top/bottom bars, sheet/dialog position and corner radius
   (bars 64 dp, sheet top radius 28 dp, dialog inset 36 dp), element order and
   spacing match the master; no extra chrome, no missing affordance; scrim
   dims the background on S03–S07.
2. **Colour roles** — surfaces, primary/primaryContainer fills, on-surface text
   hierarchy and outline strokes use the M3 roles tabled above for the judged
   theme; selected states (swatch ring, radio dot, checked box, slider thumb)
   use primary; no hard-coded greys or brand colours in chrome.
3. **Hierarchy** — title 20–22 sp, body 14–15 sp, captions 11–13 sp;
   primary action is the filled button, secondary is outlined/text; focused
   field carries the 2 dp primary stroke; page content stays visually
   subordinate to bars/sheets.
4. **Action shapes** — buttons full-pill (radius = half height), switch/slider/
   checkbox/radio/menu in M3 form; bottom sheets carry the 40×4 dp drag handle;
   touch targets ≥ 44 dp; capture box dotted primary border; placement frame
   dashed primary with four circular corner handles.

## Procedure

1. Render the matching state at 412×916, same theme, system font size 1.0.
2. Place master left, render right, full-bleed, no scaling or cropping.
3. Judge the four criteria; record verdict + evidence (screenshot ref) per
   screen per theme. Failing screens return to implementation with the exact
   criterion and region cited.
