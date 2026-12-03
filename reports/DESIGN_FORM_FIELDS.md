# DESIGN — Direct form-field filling (FR-13) + mask removal (FR-14)

## 1. Recycling verdict
- REUSE as-is: S06 sheet (`FreeTextScreen`, S06FreeText.kt:58-116) — `PdfSignerTextField` +
  Size row (A- / "N pt" / A+) + Done pill (S06FreeText.kt:198-229). Same component, new wiring.
- REUSE adapted: ghost frame via the overScrim slot (S06FreeText.kt:137-199), anchored AT the
  tapped widget rect, NON-draggable, no handle (`FreeTextPreviewFrame`, PlacementFrame.kt:291-330).
- NOT reused: S04b Cancel/Delete/Done row — widgets have no delete semantics (clear = empty + Done).
- NEW only: widget focus highlight + auto-pan + default-size rule. Toolbar, page rail, scrim unchanged.

## 2. Anchoring / focus
- Auto-pan YES: scroll the widget rect into the visible document window above the lifted
  sheet/IME before focusing (IME-up band lesson: ACC_FR78910 it-2).
- idle: native PDF widget, no overlay. focused: ghost recipe at widget rect —
  `primaryContainer` @ 50 % fill, full-alpha `primary` dashed 2 dp (6/4), rx 6, NO handle
  (`FreeTextFrameMetrics`, PlacementFrame.kt:228-246; `previewAlpha` 0.5).
- filled: native widget value, overlay removed on Done. readonly: no affordance, tap ignored.

## 3. Default font-size rule
- `sizePt_default = clamp(round(widgetH_pt * 0.7), 8, 24)` (widgetH = AcroForm rect height in pt).
- Ladder ±1 pt per tap, hard range 6..72 (reuse `FreeTextSizeRange`, S06FreeText.kt:258).
- Current size shown in the S06 "N pt" centred label (`fieldText`, 68 dp box, S06FreeText.kt:217-219).

## 4. Tap-to-resize semantics
- A-/A+ `StepperPill`s ONLY (52x48 dp, `surfaceContainerHighest` pill, disabled @ 0.38 alpha,
  S06FreeText.kt:262-283) — identical to accepted S06 behaviour. Each tap live-updates ghost + widget.
- REJECTED: pinch-on-text (pinch = document zoom, conflicts FR-12) and label-tap-to-cycle
  (undiscoverable, breaks label semantics).

## 5. FR-14 — unlabeled mask
- CLEAN REMOVAL of the `FieldEditorsScreen` production wiring (S05FieldEditors.kt:1-120): the
  7-input raw-name (`f1_01[0]`) mask with no Done goes entirely. Keep NOTHING — no read-only
  field list (discoverability = direct tap + focus highlight; a list duplicates the document).
  S05 SVGs stay as archive only.

## 6. Master impact
- NEW master required: **S08_field_fill** (light+dark) — S06 geometry cloned (sheet top 640,
  Size row, Done 236-388 x 797-845 h48), title "Form field" (+ widget name), ghost anchored at
  a sample widget rect. S06 cannot be reused as-is (title string + ghost anchor differ).
- Board judges whole-screen render beside S08 incl. the IME-lifted state (ACC_FR78910 discipline).

## Reuse vs new
| Element | Verdict | Ref |
|---|---|---|
| S06 sheet (field + Size + Done) | REUSE as-is | S06FreeText.kt:198-229 |
| Ghost frame + overScrim slot | REUSE, anchored, non-draggable | PlacementFrame.kt:291-330 |
| "N pt" label, 6..72 ladder | REUSE | S06FreeText.kt:217-219, 258 |
| S04b 3-pill row | NOT reused | no widget-delete semantics |
| Focus highlight / auto-pan / size rule | NEW | §2, §3 |
| S05 mask | REMOVE fully | S05FieldEditors.kt |
| Master S08 (light+dark) | NEW (S06 clone, new title+anchor) | §6 |
