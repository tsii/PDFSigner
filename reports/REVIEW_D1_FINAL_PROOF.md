# REVIEW — D1 final emulator proof (merged main)

- **Attempt:** `D1-FINAL-PROOF-REVIEW-20261205T231157Z`
- **Artefact under review:** `reports/final_validation/d1/D1_EMULATOR_PROOF.md`,
  `d1_emulator_metrics.json`, `before_after.json`, `verify_seams.py` / `verify_seams_run.txt`,
  `raw/`, `crops/`, `comparisons/`, `old/`, `reference/`, plus the preserved
  `D1_CLASSIFICATION.md`, `REVIEW_D1_CLASSIFICATION.md`, `D1_REVIEW_ADDENDUM.md` under
  `reports/final_validation/d1/old/`.
- **Fix under proof:** D1 `47a7b44` (merge of `cfdd653`), device-pixel-snapped tile abutments.
- **Scope:** read-only. No product-code edit, no emulator/Gradle/merge. Independent NumPy/Pillow
  recomputation of the two-sided metrics and the reference mapping only.

## Verdict

**PASS_WITH_CHANGES.** P0 = 0, P1 = 0, P2 = 1, P3 = 1. No further product work is required.

The real-bitmap seam is removed on **both axes in both states** with no replacement peak, no
softening, and matched geometry. The proof's two literal `<=3` natural-max failures are
**source-content structure, not seam residuals and not a new defect**; they require a
criterion-correction (P2) at closure, not code. D1's tile-edge risk is cleared; final C1/R3
capture may proceed on this evidence.

## 1. Independently reproduced claims

| Claim | Check | Result |
|---|---|---|
| Pitch rows fw4 781/1298 `equal&>10` | own two-sided green-channel scan | **81/62 → 3/0** — matches |
| Pitch cols fw4 517/1034 | own scan | **19/17 → 0/0** — matches |
| Pitch row/col multipage 828 / 531 | own scan | **99 → 0**, **6 → 0** — matches |
| fw4 natural (non-pitch) row max = 10 at row 1624 | own scan | **10 at row 1624** — matches |
| multipage natural (non-pitch) col max = 4 at col 567 | own scan | **4 at col 567** — matches |
| No replacement peak at pitch | pitch rows/cols ≤ natural max | holds (781=3 vs natural 10; all else 0) |
| Geometry/alignment | `before_after.json` | `geometry_matches_historical: true`, best dy=0 both cases |
| Quiescence | audits in proof + JSON | `pending=0`, `cachedVisible==visible` both cases |
| Gradient ratio (no softening) | proof §"Softening" | 0.99937 / 0.99885, well inside 0.5% |

## 2. The `<=3` natural-max failures are source content (verified)

The two exceedances are **not at the tile pitch** and are **not a moved/blurred seam**:

- **fw4 row 1624 (10):** 326 px from pitch row 1298, 191 px from the next abutment (1815). Mapping
  each of the 10 `equal&>10` columns into the preserved untiled zoom-4 reference
  (`x·1.9805`, `(y−264)·1.9805`) lands on genuine bright/dark structure, e.g. ref
  above/at/below `23/50/36`, `72/108/91`, `83/109/99` (the proof's `[23,50,36]` example reproduces).
- **multipage col 567 (4):** 36 px from pitch col 531. Mapped into the untiled reference, two of the
  four signals sit on real content (`3/21/53` left/at/right).
- **Decisive bound — the source itself:** the pristine untiled references have their *own* natural
  `equal&>10` maxima of **10** (fw4 reference row 1018) and **6** (multipage reference cols
  1379/1147/440; col 853 = 4, exactly the proof's figure). A seam residual would be pinned to the
  pitch and absent from an untiled render; instead these signatures are a property of the source
  content's thin features.
- **The `<=3` bound was already violated pre-fix on columns:** old fw4 column natural max was
  **7** (col 852; addendum P2-1 / `before_after.json`), so a two-sided `<=3` was never attainable
  against this content. The bound was calibrated on old **row** data (max 3), and applying it to
  columns was stricter than the historical baseline from the outset.
- The old→merged natural change (fw4 rows 3→10) cannot be a D1 abutment regression: D1 snaps only
  tile-to-tile edges (<0.5 px, at the pitch only), not mid-tile rows. The change is consistent with
  the merged build's other content (C1/C2 resampling) plus capture-phase aliasing; the exceedance
  rows/cols map to real content either way.

Conclusion: the report's attribution ("real source-content structures, not seam residuals") is
**confirmed**.

## 3. Findings

- **P2-1 (wording, blocking the closure text only):** the acceptance criterion `non-abutment
  maximum <=3` is source-structure-naive and must be restated as source-structure-aware before
  `OWED-FR15-SEAM` is closed. Concrete wording in §5.
- **P3-1 (note, no action):** multipage seam-row samples are impulse-free and near-black
  (`2/9/12`) but not byte-equal to the untiled reference zeros; the old bright impulse (63–65) is
  gone. Recorded honestly in the proof; it is a residual fidelity note, not a seam.

## 4. Residual risk

Low. The source-structure-aware bound rests on the untiled reference's natural distribution at
zoom-4 (8 px/pt) vs the capture at fit-width (2.02/2.08 px/pt); `equal&>10` counts are
resolution-dependent, so the reference maximum is corroborating evidence, not a strict numeric
upper bound on the screen. This does not weaken the verdict: the exceedance rows/cols are mid-tile
(≥36 px from pitch), map to real content, and the pre-fix column baseline (7) already exceeded 3.
No evidence of a residual seam, replacement peak, white gap, or softening.

## 5. Exact OWED-FR15-SEAM closure wording (if accepted)

> **OWED-FR15-SEAM closed.** Device-pixel-snapped tile abutments remove the one-pixel compositing
> impulse on both axes: fw4 rows 781/1298 `equal&>10` 81/62→3/0, cols 517/1034 19/17→0/0;
> multipage row 828 99→0, col 531 6→0 — with no replacement peak, impulse-free samples, gradient
> ratio ≥0.999 (no softening), matched geometry, and quiescent audits (`pending=0`,
> `cachedVisible==visible`). The non-pitch natural `equal&>10` maxima (fw4 row 10, multipage col 4)
> are source-content structure, not seam residuals: they sit mid-tile (≥36 px from any pitch), map
> to real content in the preserved untiled references (whose own natural maxima are 10 rows / 6
> cols), and the pre-fix fw4 column natural max was already 7 — so the literal `<=3` bound is
> superseded by a source-structure-aware criterion (no seam signature at pitch; non-pitch maxima
> within the source's reference/pre-fix distribution).

## 6. May final C1/R3 capture proceed?

**Yes.** D1 touches tile edges; on this evidence the seam signature is gone at every pitch row and
column with no replacement peak and no softening, and geometry is byte-matched to the historical
state. C1/R3 final capture may proceed on this merged main. Limits unchanged (one emulator, fit
width, light theme; the source-structure-aware criterion applies to any re-verification).
