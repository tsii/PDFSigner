# REVIEW — D1 seam classification (`production-visible-fix-owed`, P3)

- **Attempt:** `D1-CLASS-REVIEW-20261205T190402Z`
- **Reviewing branch / HEAD:** `close-d1-classification` / `6a5b728`
- **Artefact under review:** `reports/close_d1/D1_CLASSIFICATION.md`, `summary.json`,
  `seam_metrics.json`, `row_scan_metrics.json`, `reference_metrics.json`, `reference_samples.json`,
  `fw4_fit_p1_row781_crop.png`, `multipage_p2_row828_crop.png`,
  `reports/close_d1/reference/*.png`, `tools/close_d1_seam_metrics.py`
- **Scope:** read-only. No product-code change, no build, no emulator, no commit. Every number below
  was recomputed independently from the preserved PNGs with a separate NumPy/Pillow script; the
  preserved tool was re-run from a `/tmp` copy against the same inputs.
- **First action:** attempt + UTC appended to `docs/SESSION_LOG.md`.

## Verdict

**PASS_WITH_CHANGES.** P0 = 0, P1 = 0. The central claim is reproducible and correctly reasoned:
there are one-device-pixel, lighter abutment impurites at the tile-destination seams of real,
quiescent tile bitmaps, they sit on the 256 pt pitch at the logged fit scales, they are not
placeholder rows, they are absent from the mapped untiled references, and the capture commit
`e8a8153` → HEAD change to the render source is logging-only. The classification
`production-visible-fix-owed` is **supported, not overstated**. Two evidence-presentation gaps
(P2-1, P2-2) must be closed before a fix lane is briefed; both *strengthen* the finding rather than
weaken it. A fix lane may be commissioned (see §5).

## 1. Independently reproduced claims

| Claim | Check | Result |
|---|---|---|
| Input hashes (`s6_fit_start.png`, `f15_pre.png`, references, tool, crops, json) | `sha256sum` | all match the report byte for byte |
| `seam_metrics.json` + both crops reproducible | tool re-run from `/tmp` copy | **byte-identical** (json + both PNGs `cmp` clean) |
| Crops are lossless 4× nearest-neighbour of the stated boxes | regenerated crops | identical hashes (1240×96, 1000×96) |
| `PdfRendererTileSource.kt` e8a8153..HEAD is logging-only | `git diff --numstat` + full diff | **4 insertions / 8 deletions**, only `Log`→`AppLog` and message rewording; no bitmap, matrix, `getPixels`, dimension or dst change |
| Compositor unchanged | `git diff --exit-code` on `DocumentSurface.kt`, `TileGrid.kt` | exit 0, empty diff |
| Equal-neighbour residuals rows 781/1298/828 | recomputed independently | **81 / 62 / 99** — exact match |
| Non-abutment maximum on both pages | full-row scan | **3** (fw4 663 and 375; multipage 725 = 3, not enumerated in the report) |
| Blank controls | recomputed | pure 255, zero residual |
| Placeholder exclusion | E8/EE counts, longest run, seam-row counts | matches (max E8 row 48 px / run 15; seam rows 1–6 px); no tile-sized or full-width placeholder band |
| Reference controls at mapped boundaries | `reference_samples.json` + own recompute | all six triplets `[0,0,0]`; boundary-row `equal&>10` = 0; **±3-row neighbourhood at each sampled column is also pure black**, so the control survives a ±2 px registration error |
| 256 pt pitch geometry | `TileGrid.kt:21 TILE_PT = 256f`, `tilePt()` = 256 for zoom 4; page top + scale | 264 + 2.02·256 = **781.12/1298.24**; 296 + 2.08·256 = **828.48** — ≤0.5 px from observation |
| Fit scales 2.02 / 2.08 | independent page-width arithmetic | 1236/612 (US Letter) = 2.0196; 1236/594 ≈ 2.08 (A4) — consistent |
| Quiescence | `pending=0`, `cachedVisible==visible` at gen 668 / gen 717; no `FR15TileAudit` or tile-failure line between 01:30:04.068 and the 01:30:32 capture (next audit 01:32:47, i.e. after the pinch starts) | holds |
| 1/3 dp visibility | AVD `acc3_a37` `hw.lcd.density=480` (3.0×), 1236×2748 native | **1 device px = 1/3 dp** — correct |

## 2. P2 findings (must be closed before the fix lane is briefed)

**P2-1 — The artefact is two-dimensional; the report presents it as horizontal only.** The same
equal-neighbour definition applied along columns shows seams at the exact pitch in the same frames:

| Frame | Pitch columns | `equal&>10` at seam | Highest non-pitch column |
|---|---:|---:|---:|
| fw4 p1 | 517, 1034 | **19, 17** | 7 (col 852) |
| multipage p2 | 531 (pitch 532) | **6** | 3 (col 734) |

So the seam is a grid, not only horizontal abutments. This does not contradict the verdict (it
reinforces "production-visible"), but the classification wording ("horizontal tile-destination
abutments"), the crop selection and `summary.json` understate the scope. Risk if left: a fix lane
that optimises the row statistics in §6 of the report can pass while the column seam survives.
Required change: add the column measurement (definition, numbers, ranking) and make the §6
acceptance criteria explicitly two-sided.

**P2-2 — The page-origin values that carry the geometry match are asserted, not derived.**
`page_rect` tops (264 / 296) are the linchpin of the ≤0.5 px pitch agreement, yet no derivation or
pixel evidence is given. Independently: the page's drawn top border band starts at row 264 (fw4:
196,225 then white) and 295–298 (multipage), and the resulting scales agree with
width/fit-scale arithmetic (§1). The values are therefore correct, but the artefact must state how
they were obtained (page border/shadow band edge, `docRect(page).y` at capture scale) so a
reviewer is not asked to accept a fitted constant. Note the visible white page starts ~2 px lower
(266 / 299) — the report should say which origin the tile-dst maths uses and why, since it is the
difference between a 0.2 px and a 2.1 px residual.

## 3. P3 findings (dispositions, no rework of the evidence)

- **P3-1** §3.2 names only `DocumentSurface.kt` and `TileGrid.kt`. Two further render-adjacent files
  changed in `e8a8153..HEAD`: `DocumentEngine.kt` (open path only — bounded read, size/page limits,
  scratch dir, exception mapping) and `SurfaceTransform.kt` (only `currentPage()` page-ownership
  slack, px→pt). Neither touches tile dst rectangles, paints or the transform used for drawing, so
  the report's conclusion is correct; the check should be recorded so the next reviewer need not
  repeat it.
- **P3-2** The multipage non-abutment 3-pixel row (725) is omitted from §4.2's enumeration; the
  stated bound "at most 3" is nevertheless correct on my recompute.
- **P3-3** Multipage quiescence rests on the audit 28 s before the capture plus log silence. I
  verified there is no intervening audit or tile-failure line, so the inference is sound; wording it
  as "no state change between audit and capture" is stronger than "28 seconds later".
- **P3-4** `summary.json` carries the preserved tool attempt ID (`D1-SEAM-20261204T123941Z`) next to
  the lane attempt ID; this is clearly explained in §1 of the report but is a possible
  cross-reference trap for automated evidence joins.
- **P3-5** Only one density (fit-width, 3.0× surface) and two fixtures were measured. The report
  states this limit; keep it in the owed-item text so later claims are not generalised.

## 4. Is the classification supported, understated or overstated?

**Supported.** The three required properties are present and quantified: exact geometry at the 256 pt
pitch, a coherent one-row impulse (target above two *equal* neighbours, median residual 14–60 levels,
in dark content), and absence in the mapped untiled reference. Placeholder and pending-tile
explanations are excluded by data (no E8/EE band, blank controls at 255, `pending=0`,
`cachedVisible==visible`).

**Priority P3 / not release-gating: defensible, and at the P2/P3 boundary.** 1 device px = 1/3 dp,
amplitude Δ15–65 on black content, content-gated, no content loss, no functional impact — P3 is the
project's own "cosmetic/minor, fix owed" band and the report states its observability limits
honestly. Two reasons to record the boundary rather than close it: the artefact occurs at *every*
abutment in both axes (a grid, not an isolated line), and it is a fidelity defect in the product's
core rendering surface. Escalating above P3 (or making it release-gating) is an operator/product
call; nothing in the pixel evidence contradicts the report's choice, and the evidence is not
sufficient to justify escalation on its own. The report's explicit "must not be closed as
cosmetic/harness-only" is correct and matches `docs/OWED_ITEMS.md:109`.

## 5. May a fix lane be commissioned?

**Yes.** Preconditions for the brief:

1. Add P2-1 and P2-2 to `D1_CLASSIFICATION.md` / `summary.json` (report edit only, no new capture
   needed — the numbers above come from the same preserved frames).
2. Commission the fix as a P3 owed item at the next FR-15/rendering touch, **not** as a release
   blocker on this evidence.
3. The lane must use the report's §6 proof list **plus** the column-side statistics of P2-1 and a
   two-sided (row *and* column) all-page/column ranking, so a horizontal-only improvement cannot be
   accepted.
4. The lane must show same-state real-bitmap before/after at `pending=0`,
   `cachedVisible==visible`, with preserved hashes, and must not accept a blanket
   smoothing/blur change (report §6.2 — endorsed).
5. Independent review of the fix, and the standing whole-screen master-comparison rule where a
   visual change is claimed.

## 6. Artefacts

This review adds only `reports/REVIEW_D1_CLASSIFICATION.md` and the `docs/SESSION_LOG.md` start/end
lines. Nothing in `reports/close_d1/`, `tools/` or product code was modified; the preserved tool's
outputs were re-generated in `/tmp` and compared, never rewritten in place. All changes are left
uncommitted.
