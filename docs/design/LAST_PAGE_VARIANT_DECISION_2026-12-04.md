# Last-page / end-of-document variant decision — S02 full-width viewer (C3, OWED-F16-P3-LASTPAGE)

- Date: 2026-12-04. Seat: UI/UX DESIGN (Muse 1.3 Spark — design work only; no acceptance, no validation).
- Attempt: design-C3-lastpage-001. Read-only product code; no masters drawn or amended; no code implemented.
- Inputs: `reports/ACC_FR16_ITER2.md` (§Last page, §F1), `reports/reviews/FR16_ACC_F1F3_REVIEW.md` (§2, P3-1),
  frozen masters `docs/design/S02_fullwidth_light.svg` / `S02_fullwidth_dark.svg` (amended @ `28ef729` / `ca8c913`).
- Task: decide whether to FREEZE a dedicated last-page/end-of-document master variant or to ACCEPT the current
  bottom-aligned stop as the master's implicit end state.

## Problem restated

At any jump or scroll landing on the last page N, `scrollTargetForPage(N) = pageTop[N]` exceeds
`maxScrollY = docHeight − visibleHeight` (fixture: target 4289.45 pt vs max 4223.98 pt; deficit 65.5 pt ≈ 45.3 dp,
because the window is 628 dp and one A4 page at fit-width is 582.7 dp). The clamp forces a bottom-aligned rest:
page N's bottom outline sits on the window bottom/divider (715.7–717.0 dp), no next-page peep, and ~34.2 dp of page
N−1 (bottom strip 88.0–121.7 + outline 121.7–124.0 + gap to 132.7, page 6 outline from 133.0) remains visible,
undimmed, above page N. The frozen masters define only the mid-document resting state (page top at window top y 88,
38 dp next-page peep, no previous-page strip) and have no document-end variant. The ACC seats booked this as P3
"last-page variant" for the design seat; both agree it is arithmetically forced, not a regression, and not a P1.

## Decision: ACCEPT — the bottom-aligned stop is the master's implicit end state

No new master variant is frozen. Rationale:

1. **The geometry is forced, not chosen.** Without overscroll (which this surface does not have), the clamp is the
   only possible rest; the pre-repair centring rule clamped to the identical position. A "variant" would therefore
   not constrain any implementation freedom — it would only re-describe arithmetic.
2. **The visible strip is content-dependent, so a frozen picture cannot match.** The 34.2 dp figure holds only for
   the 6×A4 fixture at fit-width. Any other page size, gap, zoom, or page count changes the amount of page N−1
   visible (down to zero for a tall page, up to nearly a full page for short/landscape pages). A frozen SVG would
   mismatch every real document except the fixture; a parametric rule matches all of them.
3. **No master element is violated.** Window (x 0–412, y 88–716), divider, dock, bar, and readout ("Page N of N",
   prev enabled / next disabled) are all intact; nothing is hidden and function is correct. The undimmed N−1 strip
   is the correct reading of the existing dimming rule ("never dim the page being read" — the strip belongs to a
   page that is no longer the readout page only at the clamp boundary, and dimming it would darken content the user
   is still positioned on). The review seat's "previous-page strip" wording is geometrically accurate but
   design-neutral: F1's prohibited strip was a *misaligned mid-document stop*; this one is the *document end*.
4. **The alternatives match no master either and are worse.** Overscroll padding would add a ~45 dp blank band
   above the dock that appears in no master; re-centring would reintroduce the F1 defect class. Keeping the clamp
   preserves the regression-sweep pixel identity with the accepted mid-document states everywhere except the
   window content.
5. **Master economy.** The S02 set already carries full-width / landscape / amended-editor variants. Adding one
   fixture-specific end frame buys no acceptance signal (the board can judge the end state against this written rule
   plus the committed `05`/`08`/`18` evidence frames) and risks future false rejects when real documents differ.

## Implicit end-state rule (normative for acceptance; no SVG change)

When `pageTop[N] > maxScrollY` (i.e. the last page is shorter than the window remainder), the matching state is:

- Window content bottom-aligned: last page bottom outline at window bottom (divider row ~716–717); no next-page
  peep band; whatever height remains above the last page top shows the document's own prior content
  (page N−1 bottom + outline + inter-page gap), undimmed, in normal content colours.
- All chrome identical to the frozen master: status 0–24, bar 24–80, gap fill 80–88 surface, divider, dock rows,
  readout "Page N of N" in bar and dock row 2, pager prev enabled / next disabled (tint per the N1/F6 note).
- Accept band: prior-content strip height = `pageTop[N] − maxScrollY` in dp ± 1 dp (sub-pixel scroller landing);
  last-page bottom outline within ±1 dp of the divider. Any strip content other than the document's own pages/gap
  (blank surface band, duplicated peep dim, clipped outline) is non-conformant.

## Notes for the board (acceptance follows separately)

- Judge end-of-document against this rule + evidence frames `reports/acc_fr16_iter2/05_*`, `08_*`, `18_*`, not
  against a whole-screen side-by-side with the mid-document master (which by construction cannot show this state).
- Single-page documents are the degenerate case of this rule (pageTop[1] = 0 ≤ maxScrollY): they rest top-aligned
  per the master; no end-state clause applies.
- Short/landscape-page readout-flip behaviour (review P3-2) and disabled-arrow tint (N1/F6) are orthogonal and
  unchanged by this decision.
- If a future surface gains overscroll, this decision lapses and a real end-variant must be designed then.
