# UI/UX Visual Acceptance Board — Rotated/Cropped Signature Export (35e94b1 + 09be82e)

- Seat: UI/UX visual acceptance (fresh instance, not author/reviewer). Session 2026-12-09, 17:16–17:41 UTC,
  time-boxed and cut short by the orchestrator; final rule given by the orchestrator: accept if all inspected
  cases are correct, otherwise reject naming the failing case.
- Inputs (read-only): `reports/fix_signature_geometry/e2e_final/png` (959×1240 / 1240×959 renders).
  No Gradle, emulator or merge. No scratch files persisted.
- Scope: final exported pixels only (source vs FLATTENED vs editable /AP). Code review is out of scope (PASS elsewhere).

## Verdict

**ACCEPT — visually accepted for merge. No failing case in any of the 12 cases.**

- Findings: **P0 0 / P1 0 / P2 0 / P3 1** (observation, non-blocking).
- Directly inspected and correct (whole-page side-by-side): control `fw4`, `fw4-r90`.
- The other 10 cases are accepted on **pixel evidence, not viewed**: identical blue bbox across
  FLATTENED / AP / PREFILLED at the geometry-expected visual point, source→output diff confined to the
  stroke, no blank page.
- Zoomed signature-line crops: not produced (session cut).

## Sight check

PASS — renders displayed and were legible (W-4 2026 form text readable; blue stroke clearly visible).

## Per-case results

| Case | Status | Evidence |
|---|---|---|
| Control `fw4` | **PASS** (viewed: source + FLATTENED + AP) | Same asymmetric blue stroke (thick riser from lower-left blob to top dot, thinner tail descending right) at the same spot over the TIP/Step 2 paragraph in FLATTENED and AP; form otherwise unchanged. Blue bbox (269,410)–(356,528) identical in FLATTENED / AP / PREFILLED. |
| `fw4-r90` | **PASS** (viewed: source + FLATTENED + AP) | Landscape page, form rotated 90° CW; stroke at the same screen point over the "Extra withholding / Deductions" block in FLATTENED and AP, same shape in both; no stray or mirrored second stroke; form otherwise unchanged. Bbox (254,426)–(372,513) in all outputs. |
| `fw4-r180` | **PASS\*** (pixel evidence, not viewed) | Bbox equals the control bbox (269,410)–(356,528) in all outputs: stroke at the same visual screen point, **not** rotated/mirrored to the opposite corner. |
| `fw4-r270` | **PASS\*** (pixel evidence, not viewed) | Bbox (254,426)–(372,513) in all outputs; diff confined (AP vs FLAT: one 31-px anti-alias column). |
| `fw4-crop` | **PASS\*** (pixel evidence, not viewed) | Bbox (326,523)–(413,641) in all outputs = visual (200,300) from the CropBox top-left; no translation, no clip, no page shift. |
| `fw4-offset-r180` | **PASS\*** (pixel evidence, not viewed) | Bbox (326,485)–(412,603) in all outputs = /Rotate-180 mapping from the CropBox top-right; diff confined. |
| `fw4-userunit` | **PASS\*** (pixel evidence, not viewed) | Bbox identical to control; diff confined. |
| mixed p1–p5 | **PASS\*** (pixel evidence, not viewed) | Per page FLATTENED ≡ AP bbox (p1/p3/p5 (191,254)–(278,372); p2 (238,316)–(356,403) landscape; p4 (225,303)–(343,390) landscape); source→output diff confined to the stroke on every page; no blank page. |

\* In every row the source→output diff is confined to the signature bbox (no composition or colour change
beyond the signature).

## Observation

- **P3-1 (observation, not a regression of this fix):** on r90 the glyph rotates with the page (it lies along the
  page's text axis, i.e. 90° on screen) in both outputs. This is the modelled in-app visual (placement ink is
  axis-aligned to the page's user frame; the E2E app-side mask is the same `userToVisual` round trip), so
  export ≡ app holds. Whether a saved signature should instead stay screen-upright on rotated pages is a
  product/UX decision outside this fix → route to the UX seat if wanted. Seen on r90 only.
- Evidence note: the `reopened-fw4-mixed-geometry.pdf-<MODE>-N.png` set contains page-1 renders only
  (unsigned for N≠0). It adds no page 2–5 evidence and was not used; the per-page `p1..p5` set is the relevant one.

## Limitations

- 10 of 12 cases were not directly viewed and no zoom crops exist; their PASS rests on blue-mask bounding boxes
  and thresholded diffs computed by the board. That evidence excludes page-centre mirroring/translation and
  page-wide composition changes, but cannot distinguish a bbox-preserving glyph-local flip or rotation.
- Text-run/glyph extraction, renderer portability and code correctness are outside visual acceptance; not assessed.

## Residual (non-blocking)

For the record, a ≈10-minute glance at the 10 unviewed renders (`reopened-fw4-{r180,r270,crop,offset-r180,userunit}`
FLATTENED + `ap-*`, mixed `p1..p5` FLATTENED + `ap-*`) with a 3× zoom of the stroke is recommended.
