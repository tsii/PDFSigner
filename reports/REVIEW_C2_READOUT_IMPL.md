# REVIEW_C2_READOUT_IMPL — Simple review of the C2 readout fix

- Attempt: `C2-READOUT-SIMPLE-REVIEW-20261205T201318Z` (start line appended to `docs/SESSION_LOG.md`)
- Scope: branch `close-c2-impl`, commit `677e7cf` ("Fix C2 manual-path readout on short pages")
- Seat: simple review. Read-only on product code; this file is the only write (uncommitted)
- Spec: `reports/BOARD_C2_READOUT_STANCE.md` R1–R6

## Verdict: **PASS_WITH_CHANGES** (P0 = 0, P1 = 0, P2 = 0, P3 = 4)

A fresh GLM 5.4 UI/UX board **may be convened** on R1–R6: the centre rule + short-page aligned-stop
hold is implemented as claimed, every board requirement is met by code, witness and independent
replay, and the remaining findings are non-blocking evidence-quality items.

## What was checked

- Production diff: `SurfaceTransform.currentPage()` (KDoc + rule), `TOP_EDGE_SLACK_PX` KDoc,
  `DocumentSurface.currentPage` / peep KDoc, `AppGraph.enterPlacement` comment. No other production
  behaviour change; no layout/`scrollTargetForPage`/`panBy` change.
- Rule as written: `centrePage = pageAtDocY(scrollY + visibleDocH/2)`; (1) hold when
  `topPage < centrePage && isShort(topPage) && 0 <= scrollY - pageTop[topPage] <= 0.501`;
  (2) hold the first page in `[topPage, centrePage)` with `pageTop > scrollY && isShort`;
  else centre. `isShort(p) = h[p] + gap < visibleDocH/2`.
- Independent replay (Python, same arithmetic as `PageLayout`/`SurfaceTransform.fitScale`,
  viewport 1236×1884 px @3 = 412×628 dp, 1-dp steps), board fixtures:
  - mixed A4/A4-landscape: short = {page 2}, flips 106 / 421 / 825 dp, **no back-flip**; old flips
    were 106 / 405 / 420 (back) / 719 / 825.
  - mixed A4/16:9 slide: short = {page 2}, flips 106 / 421 / 766 dp, no back-flip.
  - 6 × A4 landscape (all short): flips 1 / 300 / 599 / 898 dp. 6 × 16:9 slide: 1 / 240 / 480 / 720 dp
    (board: 239 / 478 / 716).
  - short–short runs (A4L,A4L,A4P; A4L×3,A4P): monotone, never a 0-dp page.
  - 6 × A4 portrait and 6 × US-Letter landscape: **0 % deviation** from the plain centre rule at
    every sampled position; 200 % zoom: 0 % deviation on all five documents.
  - Aligned stops (all-short): pages 0–3 read the jumped page for exact and doc-point-rounded
    landings; pages 5–6 stops are unreachable (`pageTop > maxScrollY`, out of scope per
    OWED-F16-P3-LASTPAGE). Document end reads the centre page (index 4 = "Page 5 of 6") with
    pages 5 and 6 visible.
  - No case in any sweep where the readout decreased or named a page with ≤ 0 dp visible.
- R2 structural proof: any page returned by part (2) has its top strictly inside the window
  (`pageTop > scrollY` and `pageTop < scrollY + visibleDocH/2`), part (1) names a page whose top is
  within 0.501 pt of the window top, and `centrePage` contains the centre line — so R2 holds by
  construction, not only by sampling. Loop bounds are safe (`topPage <= centrePage`,
  both in `0 until pageCount`; an empty loop when equal), page 0 is covered by part (1) at
  `scrollY = 0`, and `scrollTo` clamping makes the last-page case the bottom-aligned rest
  already booked as OWED-F16-P3-LASTPAGE (unchanged by this commit).
- R3: exactly the two board-named manual-path assertions were re-pinned
  (`Fr16JumpStopMathTest` pull-down 1 pt case 2→1, `PageJumpMathTest` half-page pan 6→7); the
  other jump assertions, `Fr16JumpStopWitnessTest` (incl. the new short-page immediate+smooth
  jump) and `AppGraphTest` are unchanged in substance (comments only). `Fr16JumpStopMathTest`
  and `PageJumpMathTest` re-pin comments state the reason correctly.
- R5: `AppGraph.enterPlacement` comment corrected (no longer claims "the page a tap in the middle
  would have resolved to"); `W-C2-SESSION` and `W-C2-AUTO-PLACE` run on the real `AppGraph`/
  session path with custom wide-page geometry at a deliberately non-aligned rest (100 pt past
  page 3's stop), assert centre = 3 and old top-edge page = 2 first (a genuine fail-before
  witness), then the surface hook → `graph.page` → `DocState.currentPage` → persisted
  `session.pss`, and the FR-17 draft page + anchor.
- R6: KDoc rewritten (centre rule, the two hold parts, tall-page inertness); `UX_FR16.md` P4,
  `FR17_AUTO_PLACE.md` C2 section and `docs/OWED_ITEMS.md` OWED-F16-P3-2 reworded to the four
  board items with "board re-check pending" (correct: this is not the board).
- No accidental most-visible-area redesign: the rule is the centre page plus threshold holds;
  portrait/Letter and 200 % geometries never satisfy `isShort`, confirmed by replay (0 % dev).

## Gate evidence (re-derived, not just quoted)

JUnit XML under `app/build/test-results/`: `testDebugUnitTest` 55 classes / **366 tests / 0 failures /
0 errors**, `testReleaseUnitTest` 55 / **366 / 0 / 0**, `frHarnessTest` 3 / **10 / 0 / 0**,
`frHarnessReleaseTest` 3 / **10 / 0 / 0**; `C2ReadoutRuleTest` 7/7 with the seven R1–R6 method
names present, `Fr17AutoPlaceWitnessTest` 6/6 (incl. both C2 witnesses). Matches
`reports/close_c2/gates/SUMMARY.md` and all six logs end `BUILD SUCCESSFUL`.

## Findings

- **P3-1 (assertion strength).** `assertForwardSweep` pins monotonicity + visibility only and does
  not assert the chosen rule per sample on short-page documents (`centreExact = false`). A future
  regression that keeps the readout one page behind the topmost visible page (monotone and visible)
  would still pass; only the single-position R2 block ("mixed @700/712/718 dp → index 2", all-wide
  end → index 4) and the local hold test guard the rule itself. Suggest asserting
  `page in {centrePage, firstShortPageWithTopInWindow}` or the exact expected page per document.
- **P3-2 (secondary consumers).** The peep band (`drawPeepDim`) and the ink-in-gap commit page
  follow the same value; on wide pages their page identity changes at the positions where the
  readout moved back to the centre rule. Its KDoc is updated, but `reports/UX_FR16.md` P4 does not
  mention the 38-dp-band side effect. No master is affected (masters define aligned stops, where
  behaviour is unchanged); one sentence would close it.
- **P3-3 (zoom boundary).** Witnesses cover 100 % and 200 % only; `isShort` flips discontinuously at
  the threshold zoom (≈ 103 % for A4 landscape, ≈ 115 % for 16:9), where the readout may step by one
  page for a small zoom change. R1 does not require this, and no master is affected — but the
  boundary is unwitnessed and undocumented.
- **P3-4 (residual, pre-existing).** In an all-short document the last page's top-aligned stop is
  unreachable; at the bottom-aligned rest (C3-accepted) the readout reports the second-last page
  while the last two pages are visible. Behaviour is unchanged by this commit and explicitly out of
  the board's scope (OWED-F16-P3-LASTPAGE); listed so the next board does not read it as a new
  defect.

## Recommendation

Merge/board-ready. The four P3 items are evidence-quality notes; none blocks a fresh GLM 5.4
R1–R6 board or a delivery-note disclosure. Board re-check remains owed (OWED-F16-P3-2 stays open).
