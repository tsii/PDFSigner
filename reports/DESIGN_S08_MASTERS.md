# DESIGN S08 field-fill masters (+ S05 amendment)

## File inventory (`docs/design/`, all 412x916, M3 tokens mirroring S06)
- `S05_field_editors_amended_light/dark.svg` — amendment: anchored sheet, "Full name, 1 of 5", Previous disabled @0.38.
- `S08_field_fill_light/dark.svg` — canonical: "Address line 2, 2 of 5", both nav pills enabled, ghost at widget rect.
- `S08_field_fill_ime_light/dark.svg` — IME-lifted: sheet shifted up 140 over the S05-style IME block. Old S05 SVGs: archive only.

## What changed vs S06
S06 geometry/tokens cloned (sheet chrome, A-/N pt/A+ 52x48 pills, Done 152x48, scrim, gesture pill). New: title "Form field" + "label · field n of 5" subtitle; ghost anchored at widget rect (primaryContainer 50%, primary dashed 2dp 6/4, rx6, NO handle); Previous/Next tonal pills (176x44, disabled @0.38 at list ends); sheet top 600 (taller, fits nav row); IME variant lifts sheet to top 460, page rect shortened 480->300.

## ACC judgement set (whole-screen, beside master)
S08 light/dark, S08_ime light/dark, S05-amended light/dark, plus S06 regression.

## Recycling verdict (from DESIGN_FORM_FIELDS)
| Element | Verdict |
|---|---|
| S06 sheet (field + Size + Done) | REUSE as-is, new title/subtitle + nav row |
| Ghost via overScrim slot, widget-anchored, non-draggable, no handle | REUSE adapted |
| "N pt" label, 6..72 ladder | REUSE |
| S04b 3-pill row / S05 mask | NOT reused / REMOVED |
| Focus highlight, auto-pan, size rule, Previous/Next stepping | NEW |
