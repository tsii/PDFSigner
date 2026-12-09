# UI/UX Visual Acceptance Board — Rotated/Cropped Signature Export (35e94b1 + 09be82e)

- Seat: UI/UX visual acceptance (fresh instance, not author/reviewer). Session 2026-12-09, 17:16–17:52 UTC (final pass 17:44–17:52).
- Inputs (read-only): `reports/fix_signature_geometry/e2e_final/png` (959×1240 / 1240×959 renders). No Gradle,
  emulator or merge. Scratch composites were kept in `/tmp` only and removed; nothing else written in the worktree.
- Scope: final exported pixels only — source vs FLATTENED vs editable (`ap-*` = real exported /AP). Code review,
  text runs and glyph extraction are out of scope (PASS elsewhere).
- Method: sight check, then per case whole-screen side-by-side (source | FLATTENED) plus one zoomed signature crop
  (source | FLATTENED | AP | control reference) for all 12 cases; supported by blue-mask bounding boxes and
  source→output diffs.

## Verdict

**ACCEPT — visually accepted for merge. All 12 cases PASS.**

- Findings: **P0 0 / P1 0 / P2 0 / P3 1** (observation, non-blocking).
- In every case: one asymmetric blue stroke, same location and same orientation in FLATTENED and editable output;
  no mirrored or stray second signature, no blank page or tile, no clipping, no composition/colour change beyond
  the signature (source→output diff confined to the stroke bbox; FLATTENED / AP / PREFILLED bboxes identical).
- 180° cases: the stroke sits at the same screen point as the control (left of centre, upper half) on the
  upside-down page — it is **not** rotated/mirrored to the opposite corner.
- Crop/offset cases: the form is unchanged and unshifted; the stroke sits at the oracle's visual point measured
  from the CropBox corner (offset from the control position by exactly the crop offset) — no translation error,
  no clip.

## Sight check

PASS — renders displayed and were legible (W-4 2026 form text readable; blue stroke clearly visible).

## Per-case results

| Case | Result | What was seen (whole screen + signature crop) |
|---|---|---|
| Control `fw4` | **PASS** | Upright W-4; same "Λ"-shaped stroke (thick riser, thinner right arm) over the TIP/Step 2 paragraph in FLATTENED and AP; form otherwise unchanged. |
| `fw4-r90` | **PASS** | Landscape, form rotated 90° CW; stroke at the same screen point over "Extra withholding / Deductions" in FLATTENED and AP, same shape; no stray stroke. |
| `fw4-r180` | **PASS** | Page upside-down in source and output; stroke at the control's screen point over the "3(b) / Multiply…" block in FLATTENED and AP; not at the opposite corner. |
| `fw4-r270` | **PASS** | Landscape, form rotated 270°; stroke over the exemption/"Single…" block at the same point in FLATTENED and AP. |
| `fw4-crop` | **PASS** | Upright form unchanged; stroke over "(c) If there are only two jobs…" at the CropBox-relative visual point in FLATTENED and AP; glyph identical to control; no clip. |
| `fw4-offset-r180` | **PASS** | Upside-down form unchanged; stroke over "Complete Steps 3–4(b)…" at the offset visual point in FLATTENED and AP; no translation. |
| `fw4-userunit` | **PASS** | Indistinguishable from the control in FLATTENED and AP. |
| mixed p1 | **PASS** | Page 1 upright; stroke over the "Single or Married…" checkboxes; FLATTENED ≡ AP ≡ control glyph. |
| mixed p2 | **PASS** | Page 2 landscape (/Rotate 90 + crop); stroke over the TIP line at the same point in FLATTENED and AP; page intact. |
| mixed p3 | **PASS** | Page 3 upside-down (/Rotate 180); stroke in the blank lower area at the same point in FLATTENED and AP; not at the opposite corner. |
| mixed p4 | **PASS** | Page 4 landscape (/Rotate 270 + offset crop); stroke over the withholding tables at the same point in FLATTENED and AP; page intact. |
| mixed p5 | **PASS** | Page 5 upright tables; stroke over the "Married Filing Jointly" table; FLATTENED ≡ AP ≡ control glyph. |

## Observation

- **P3-1 (not a regression of this fix):** on rotated pages the stroke turns with the page (90°/180°/270° on
  screen), identically in FLATTENED and editable output. This is the modelled in-app visual, so export ≡ app
  holds. Whether a saved signature should instead stay screen-upright on rotated pages is a product/UX decision
  outside this fix; route to the UX seat if wanted.
- Evidence note: the `reopened-fw4-mixed-geometry.pdf-<MODE>-N.png` set contains page-1 renders only
  (unsigned for N≠0) and was not used; the per-page `p1..p5` set is the relevant one.

## Limitations

- Judgement is on host renders (MediaBox, /Rotate applied). On-device overlay rendering is covered by the
  emulator E2E oracle, not by this board.
- Renderer portability beyond the host renderer and Android PdfRenderer was not assessed.
