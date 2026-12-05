# BOARD_C2_READOUT_RECHECK — C2 R1–R6 re-check of `677e7cf` (OWED-F16-P3-2)

- BOARD_ATTEMPT_START utc=2026-12-05T20:41:16Z seat=UI/UX-acceptance-board(C2 re-check) model=my/China-GLM5.4 (fresh instance)
- BOARD_ATTEMPT_END utc=2026-12-05T20:48:30Z result=**ACCEPT** (R1–R6 met; P0 0 / P1 0 / P2 0 / P3 4)
- Scope: worktree `wt/close-c2impl` @ `677e7cf` "Fix C2 manual-path readout on short pages". Read-only on product code; no Gradle,
  emulator or compilation (per brief). Inputs: `BOARD_C2_READOUT_STANCE.md`, `REVIEW_C2_READOUT_IMPL.md`, `git show --stat`,
  the `currentPage()` hunk, the R3/R5/R6 hunks of the same commit, JUnit XML under `app/build/test-results/`, and this seat's own
  replay of the rule as written in the diff. Author ≠ reviewer (not the author of the fix, the stance or the simple review).

## Verdict: **ACCEPT** — OWED-F16-P3-2 may be CLOSED

The simple review's R1–R6 conclusions and its four P3 findings are confirmed. Nothing open at P0/P1/P2. The readout rule on the
manual path is now the viewport-centre page with a two-part short-page aligned-stop hold; it is monotone, never names a page with
0 dp in the window, leaves the jump path and portrait/Letter/200 % behaviour unchanged, and its consumers and texts follow it.

## R1–R6 matrix

| Req. | Result | Evidence (this seat) |
|---|---|---|
| R1 Monotonic | **MET** | Hold logic: part (1) fires only for `scrollY ∈ [pageTop[T], pageTop[T]+0.501]` (a short page is always centre-skipped there); part (2) returns the first short page in `[T, C)` with its top below the window top — a value in `[T, C)`, so never below the preceding readout and never above the centre page after the hold. Replay (own Python model of the diff's rule, 1-dp sweep, 1236×1884 px @3): mixed A4/A4L flips 106 / 421 / 825, mixed A4/16:9 106 / 421 / 766, 6×A4L 1 / 300 / 599 / 898, 6×16:9 1 / 240 / 480 / 719, A4L-A4L-A4P 1 / 300 — **no back-flip in any sweep** (old rule replayed by the same model: 106 / 405 / **420 back** / 719 / 825, i.e. the board's numbers). |
| R2 Visible | **MET** | By construction: part (1) names a page whose top is ≤ 0.501 pt above the window top; part (2) names a page with `pageTop > scrollY` and `pageTop < scrollY + H/2` (strictly inside); the centre page contains the centre line and `H/2 > gap`. Replay: 0 zero-dp reads in every new-rule sweep (old rule: 7 / 8 / 23). Witness `R2 … zero-visible mixed-document positions` (@410/700/712/718, all-wide end → index 4). |
| R3 Jump path unchanged | **MET** | Only the two board-named manual-path assertions changed value (`Fr16JumpStopMathTest` pull-down 1 pt: 2→1; `PageJumpMathTest` half-page pan: 6→7), both with correct re-pin comments. `AppGraphTest` diff is comments only; `Fr16JumpStopWitnessTest` only gains the short-page immediate+smooth jump witness. Replay of every reachable aligned stop (exact and doc-point-rounded landing) in all six documents: readout = jumped page, 0 misses (rounded-down landings are covered by part (2), as the code comment says). JUnit XML: Fr16JumpStopWitness 6/0, Fr16JumpStopMath 7/0, PageJumpMath 7/0, AppGraphTest 6/0, C2ReadoutRule 7/0, Fr17AutoPlaceWitness 6/0. The stance's "24 jump witnesses" count was not re-derived (class totals above). |
| R4 Portrait unchanged | **MET** | Replay, plain centre rule vs new rule at every 1-dp sample: 6×A4 portrait 0 / 2924, 6×US-Letter landscape 0 / 1324, 200 % on all five documents 0 deviation. Witness `R1 R4 …` (centreExact = true). `isShort` cannot fire there (`h + gap ≥ H/2`). |
| R5 Consumers | **MET** | `W-C2-SESSION` and `W-C2-AUTO-PLACE` run on the real `AppGraph`/`RealDocumentSession` with 6×A4-landscape geometry at a non-aligned rest (100 pt past page 3's stop); the helper asserts centre = 3 and old top-edge page = 2 first (fails on the old rule), then surface hook → `graph.page` → `DocState.currentPage` → persisted `session.pss`, and the FR-17 draft page + anchor. `AppGraph.enterPlacement` comment now states the readout rule ("not necessarily the centre tap's page" at a wide-page aligned stop) — matches behaviour. `FR17_AUTO_PLACE.md` corrected likewise. |
| R6 Text | **MET** | KDoc of `currentPage()` rewritten (centre rule, two hold parts, tall-page inertness; the false centre-line sentence is gone), `TOP_EDGE_SLACK_PX` KDoc, `DocumentSurface.currentPage` + peep KDoc; `UX_FR16.md` P4, `FR17_AUTO_PLACE.md` (line + C2 section), `docs/OWED_ITEMS.md` OWED-F16-P3-2 reworded to board items 1–4 with "board re-check pending" (to be replaced by the closure below). Manual-path sweep witness added: `C2ReadoutRuleTest` (7 tests) is the board replay as a permanent witness. |

## Findings (all P3, none blocking)

- **P3-1 (confirmed) — sweep witness does not pin the rule per sample on short-page documents.** `assertForwardSweep(…,
  centreExact = false)` asserts monotonic + visible only; the rule itself is pinned at a handful of positions (mixed @700/712/718 → 2,
  all-wide end → 4, local hold 1 → 2, Fr16 1-pt → 1). The review's example ("one page behind the topmost visible page would pass") is
  imprecise — that regression fails the @700/712/718 block — but the gap is real. Suggest a reference implementation of the rule in the
  test and `assertEquals(rule(s), page)` per sample.
- **P3-2 (confirmed) — secondary consumers not mentioned in the UX note.** `drawPeepDim` (bottom 38 dp band) and the ink-in-gap
  commit page follow the same value; on wide pages the peep now appears exactly when the successor enters the band (the masters'
  intent; before, it dimmed while the readout was 1–2 pages behind). No master affected (masters define aligned stops, portrait). One
  sentence in `UX_FR16.md` P4 closes it.
- **P3-3 (confirmed, numbers corrected) — zoom boundary unwitnessed/undocumented.** `isShort` flips at `z = H₁ / (2·(h+gap))`,
  i.e. ≈ **105 %** for A4 landscape and ≈ **131 %** for 16:9 slides (replay; page heights in pt are constant, only `visibleDocH`
  shrinks with zoom). The stance's and the review's "≈ 103 % / ≈ 115 %" came from a square-root formula that is off; no product or
  report text carries those numbers (the KDoc and P4 only cite "every page at 200 %", which is correct). Worth one clause in P4.
- **P3-4 (confirmed) — residual, pre-existing, not this item.** The last page's top-aligned stop is unreachable in every document
  (pages 5–6 in all-short documents); at the bottom-aligned rest the readout is the centre page ("Page 5 of 6" in 6×A4L with pages
  5 and 6 fully visible). Unchanged by this commit; = OWED-F16-P3-LASTPAGE (C3-closed as the master's implicit end state).

Observations inside the stance's explicit acceptance (no finding): in an all-short document the readout changes at 1 dp from the
document top ("Page 1" → "Page 2" while page 1 fills 46 % of the window); on 16:9 slides the hold keeps the short page for
≈ 74 dp after the centre has passed onto the successor (A4 landscape: ≈ 15 dp). Both were named acceptable in the stance
("a 1-dp pull-down reads the successor while the short page fills the top of the window — acceptable … with R1–R4 met").

Gate provenance note: JUnit XML re-derived — debug 55/366/0/0, release 55/366/0/0, frHarness 3/10/0/0, frHarnessRelease 3/10/0/0
(matches the review); XML timestamps 19:42 UTC precede the commit 20:09 UTC, gates not re-run by this seat (no Gradle per brief).

## Closure wording for `docs/OWED_ITEMS.md` (replaces the current OWED-F16-P3-2 row)

- OWED-F16-P3-2: ✅ **CLOSED — fixed in `677e7cf` (`close-c2-impl`), simple review PASS_WITH_CHANGES (reports/REVIEW_C2_READOUT_IMPL.md), board re-check ACCEPT (reports/BOARD_C2_READOUT_RECHECK.md, 2026-12-05)**: `SurfaceTransform.currentPage()` is the viewport-centre page with a two-part short-page aligned-stop hold (hold at the stop within the 0.501 pt landing tolerance; no skipping of a short page before its stop). R1 monotonic and R2 never a 0-dp page on 1-dp fit-width sweeps (mixed and all-short documents; board replay, independent re-replay, `C2ReadoutRuleTest`); R3 jump path unchanged — only the two board-named manual-path assertions re-pinned, jump witnesses green; R4 portrait A4, US-Letter landscape and every document at 200 % stay exactly on the centre rule (0 % deviation); R5 session-persistence and FR-17 auto-place witnesses on a wide page at a non-aligned rest (`W-C2-SESSION`, `W-C2-AUTO-PLACE`), `AppGraph.enterPlacement` comment corrected; R6 KDoc, `reports/UX_FR16.md` P4, `reports/FR17_AUTO_PLACE.md` and this row corrected. No master change (masters define aligned stops, portrait). Not part of this item: last-page bottom-aligned rest (OWED-F16-P3-LASTPAGE, C3). P3 notes carried, non-blocking: per-sample rule assertion on short pages, one sentence on the peep-band / ink-in-gap consumers, zoom boundary ≈105 % (A4 landscape) / ≈131 % (16:9) unwitnessed. Disclose in the next delivery note.

## Method / limits

- Replay = Python model of the rule exactly as written in the `currentPage()` hunk (fit-width scale = viewport width / widest page,
  16 pt gap attributed to the page above, scroll clamped to the document end, 0.501 pt slack). Validated against the board's old-rule
  numbers (299/923 with the back-flip at 420, 1160/1160, 2924 and 1324 samples) and the review's new-rule numbers (106/421/825,
  1/300/599/898); 16:9 flips within 1 dp (240/480/719 vs 240/480/720). It is not the compiled class; the compiled-class evidence is
  the committed `C2ReadoutRuleTest` (7/7) and the other green witnesses above.
- Not re-checked: `PageLayout`/`fitScale` source (outside the brief's read list), the "24 jump witnesses" count, emulator frames.
