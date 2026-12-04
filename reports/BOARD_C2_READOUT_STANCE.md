# BOARD_C2_READOUT_STANCE — OWED-F16-P3-2 (manual-path readout on wide pages)

- BOARD_ATTEMPT_START attempt=exec-cff40f2b seat=UI/UX-acceptance-board(C2) model=my/China-GLM5.4 utc=2026-12-04T12:41:30Z mode=read-only-product-code
- BOARD_ATTEMPT_END attempt=exec-cff40f2b utc=2026-12-04T12:57:00Z result=FOLLOW-UP-REQUIRED (owed fix, not release-gating)
- Seat: UI/UX acceptance board, fresh instance, author ≠ reviewer (not the author of `a0d1aa7`/`f1e8e58`, of the F1/F3 review, or of the
  iter-2 ACC). Read-only on product code; this file is the only write. No master amended.

## Stance: **FOLLOW-UP REQUIRED** (owed fix, not release-gating; booked P3 — its symptoms exceed the review's P2-1)

The plan's framing ("the readout flips at the top edge instead of the centre on the manual path for wide pages") understates what the
production rule does. Replaying the compiled production `SurfaceTransform.currentPage()` over a 1-dp scroll sweep shows, on wide pages
at fit-width (portrait window), that the readout **names pages that are not on screen**, **goes backwards while scrolling forwards**, and
in all-wide documents is **one to two pages behind at every position** ("Page 4 of 6" at the document end with pages 5 and 6 fully visible). The
same value feeds the persisted session page and the FR-17 auto-place page. That is not a convention shift to document; it is a defect of the
readout's own contract. One function is affected; portrait documents are untouched (0 % deviation).

## Evidence reviewed

- `reports/reviews/FR16_ACC_F1F3_REVIEW.md` §3 + P3-2: the companion rule is mathematically right for the jump stop; "the manual scroll path
  keeps its centre-line page flips" is only true for taller pages; no witness covers the manual-scroll flip on a short-page document.
- `reports/ACC_FR16_ITER2.md`: F1 cleared on a **6-page portrait A4 fixture**; the wide-page states rest on unit witnesses only. This stance
  does not reopen that verdict (portrait states stay ACCEPT).
- Rule in code @ `48636eb` (= `a0d1aa7` content): `SurfaceTransform.kt:166-172` — `centrePage = pageAtDocY(scrollY + visibleDocH/2)`;
  `topPage = pageAtDocY(scrollY + 0.501f/scale)`; return `topPage` if `topPage < centrePage && pageHeights[topPage] + gapPt < visibleDocH/2`.
  `PageLayout.kt:72-78` attributes a gap to the page **above**, so a page "owns the top edge" for its whole band `[top, top + h + gap)`.
  KDoc `SurfaceTransform.kt:153-165`: "the page the readout announces" / "the page being read for as long as it owns the viewport's top edge".
- Consumers of the same value: readout `AppGraph.kt:334` → `BottomBar.kt:100,180` (`PageLabelRow`); `DocumentSurface.kt:740-757`
  (`drawPeepDim`, bottom 38 dp band only); `DocumentSurface.kt:1102-1103` (ink first point in a gap → commit page);
  session `AppGraph.kt:1679-1682` (`DocState.currentPage = page`) → `PssCodec.kt:109` → restore `AppGraph.kt:1761`
  (`scrollToPage(doc.currentPage)`); FR-17 auto-place `AppGraph.kt:1111-1121` (`insertAuto(surface.currentPage)`, comment: "the page a
  tap in the middle of the viewport would have resolved to") → `SignatureGeometry.kt:71-75` (draft at 1/6 height above the page bottom).
- Witnesses that **pin** the current manual-path behaviour: `Fr16JumpStopMathTest.kt:123-131` (1 px above the stop → reads the successor),
  `PageJumpMathTest.kt:51-57` (pushed up by half a page → still the top-edge page).
- Board replay (this seat, 12:45–12:51 UTC): `jshell` over the **compiled production classes** `app/build/tmp/kotlin-classes/debug`
  (class 08:14 UTC > source 03:40 UTC; source unchanged at HEAD `48636eb`), scratch via stdin, no file written. Viewport = master page window
  412 × 628 dp @3 (1236 × 1884 px); step 1 dp; "centre rule" = `layout.pageAtDocY(scrollY + visibleDocH/2)` on the same object.

## What the rule does on the manual path (replay results, fit-width, portrait window, half-window 314.0 dp)

| Document | Short pages | Readout ≠ centre rule | Back-flips | Flips of the readout (scrollY) |
|---|---|---|---|---|
| 6 × A4 portrait (control) | none | **0 / 2924 (0 %)** | 0 | at the centre line (unchanged, accepted S02 behaviour) |
| 6 × US-Letter landscape (pitch 318 dp > 314) | none | **0 / 1324 (0 %)** | 0 | at the centre line |
| mixed A4 / A4-landscape / A4 / A4 | page 2 | 299 / 923 (32 %) | **1** | 1→2 @106 (centre) · 2→**3** @405 (centre) · **3→2** @420 (back-flip) · 2→3 @719 (page 3 top at window top) · 3→4 @825 (centre) |
| mixed A4 / 16:9 slide / A4 / A4 | page 2 | 238 / 709 (34 %) | **1** | 1→2 @55 (centre) · 2→**3** @293 · **3→2** @369 (after a 76-dp band) · 2→3 @607 · 3→4 @661 (centre) |
| 6 × A4 landscape | all | **1160 / 1160 (100 %)** | 0 | 1→2 @299 · 2→3 @599 · 3→4 @898 — always when the page top reaches the **window top**; centre rule is 1–2 pages ahead |
| 6 × 16:9 slides | all | **797 / 797 (100 %)** | 0 | @239 · @478 · @716, same pattern |

Point checks (production classes, `scrollTo` then `currentPage()`):

| Case | On screen (dp of each page) | Readout | Centre rule alone |
|---|---|---|---|
| mixed @410 dp | p1 = 2.0 · **p2 (landscape) = 291.3 (full)** · p3 = 319.0 | **"Page 3 of 4"** | 3 |
| mixed @700 dp | p2 = 11.1 · **p3 = 412.0 (full)** · p4 = 189.2 | **"Page 2 of 4"** | 3 |
| mixed @712–718.5 dp | **p2 = 0 (not on screen)** · p3 = 412.0 · p4 = 201–208 | **"Page 2 of 4"** | 3 |
| 6 × A4 landscape, document end | p4 = 29.7 · **p5 = 291.3 · p6 = 291.3 (both full)** | **"Page 4 of 6"** | 5 |
| 6 × 16:9 slides, document end | p4 = 150.8 · **p5 = 231.8 · p6 = 231.8 (both full)** | **"Page 4 of 6"** | 5 |
| all-landscape, aligned stop on page 3, content pulled down **1 dp** | p3 full, top 1 dp below the window top; **p2 = 0** | **"Page 2 of 6"** (was "3" at the stop) | 4 |
| mixed, aligned stop on page 2, content pulled down 1–14 dp | p2 full (top 1–14 dp below the window top) · p3 = 315–328 · p1 sliver 0–6 | **"Page 3 of 4"**, back to "2" at 15 dp | 3 |
| mixed slide, aligned stop on page 2, content pulled down 1–75 dp | p2 full (top 1–75 dp below the window top) · p3 = 313–387 · p1 sliver 0–68 | **"Page 3 of 4"**, back to "2" at 76 dp | 3 |

Reach: the exception is active only while `h + gap < visibleDocH/2`. At zoom z above fit the page grows by z and the visible doc height
shrinks by z, so for A4 landscape it is inert from **≈ 103 %** zoom and for 16:9 slides from **≈ 115 %** (z < √(314 / pitch)); it is a
**fit-width (default resting zoom)** behaviour. A page is "short" at this window when `aspect ≳ 1.35` (A4 landscape yes, US-Letter
landscape no — pitch 318 dp). In the device-landscape window (≤ 364 dp tall, half ≤ 182 dp) no fit-width page of aspect < 4.8 is short, so
the exception is inert there (derived from the same inequality, not replayed). Net reach: **portrait orientation, wide pages, ≈ 100 % zoom,
manual scroll or a non-aligned rest position**.

## The exact mismatch

1. **Contract (`SurfaceTransform.kt:153-165`).** The KDoc promises "the page the readout announces" = "the page being read", and that the
   manual path "keeps its centre-line page flips". On wide pages both are false: the readout is the page whose band contains the window's top
   edge, for that page's entire pitch — including the trailing 7.8 dp where the page is already scrolled out (mixed @712–718.5: "Page 2"
   with page 2 at 0 dp and pages 3–4 covering the window).
2. **Monotonicity.** Scrolling forward through a short page in a mixed document the readout runs L−1 → L → **L+1 → L** → L+1: the
   successor shows for 14.9 dp (A4 landscape) / 74.4 dp (16:9), then the readout reverts to L for its whole pitch. On a slow drag this is a
   visible bounce of the bar readout and dock row 2; a 1-dp pull-down from a jump stop flips the readout to the successor (mixed) or to the
   **predecessor with 0 dp visible** (all-wide).
3. **All-wide documents.** Readout = top-edge page at 100 % of positions, 1–2 pages behind the centre; at the document end it reads
   "Page 4 of 6" while the last two pages fill the window. The pager's next/prev state and "Go to page" preselection follow that value.
4. **Inherited by consumers.** `DocState.currentPage` (session, `PssCodec.kt:109`) is saved with every committed change and restored via
   `scrollToPage(doc.currentPage)` (`AppGraph.kt:1761`): on a wide-page document at a non-aligned position the restore lands one to two
   pages away from the page the user was reading. FR-17 auto-place (`AppGraph.kt:1113/1121`) puts the draft on the readout page — the
   top-edge page, not "the page a tap in the middle of the viewport would have resolved to" as the comment at `:1111-1112` states; the
   draft sits 1/6 above the page bottom (`SignatureGeometry.kt:71-75`), so it is **off-screen whenever less than the bottom sixth of the
   readout page is visible** (the last 48 dp of every A4-landscape band, the last 39 dp of every 16:9 band).
5. **Evidence gap.** No witness exercises the manual path on a short-page document (review §3); the two existing assertions
   (`Fr16JumpStopMathTest.kt:129-131`, `PageJumpMathTest.kt:54-57`) pin the behaviours in items 1–2 as expected.

## Why not ACCEPT-AS-IS

"Documented behaviour" would have to say: *on wide pages the readout may name a page that is not visible, may go backwards while you scroll
forward, reads two pages low at the end of a slide deck, and the session restore / auto-place follow it.* The readout is the orientation cue
of the full-width viewer (S02 row 2 and the bar); the project's own standard for this class is a P3 **owed** item, not a waived one, and
the review routed it here precisely because the behaviour is unverified on wide pages. No master is violated (the masters define aligned
stops only, portrait) — so this is **not** a master-conformance reject and **not** release-gating; it is a behavioural defect of the readout
that the owed list should describe accurately and that has a one-function fix.

## Required of the follow-up (board will re-check against these)

- **R1 Monotonic:** on a 1-dp forward sweep (mixed-short, all-short, portrait documents; fit-width and 200 %) the readout never decreases.
- **R2 Visible:** the readout never names a page with 0 dp inside the window.
- **R3 Jump path unchanged:** every aligned stop (short and tall pages, smooth and immediate jump, whole-pixel landing) still reads the
  jumped page — ACC FR-16 iter-2 F1 result and the 24 jump witnesses stay green, except the two manual-path assertions cited above, which
  are re-pinned to the new rule.
- **R4 Portrait unchanged:** the 0 % deviation on portrait-only (and Letter-landscape) documents holds at every position — no regression of
  the accepted S02 states.
- **R5 Consumers:** one witness each that (a) the persisted `DocState.currentPage` and (b) the FR-17 auto-place page on a wide-page document
  at a non-aligned position resolve to the page the chosen rule defines; the comment at `AppGraph.kt:1111-1112` matches the behaviour.
- **R6 Text:** KDoc of `currentPage()` corrected (the centre-line sentence), `reports/UX_FR16.md` / FR-17 note updated, `docs/OWED_ITEMS.md:107`
  reworded to items 1–4 above; a manual-path sweep witness on a short-page document is added (the replay above is its specification).

Rule choice is the lane's (non-visual implementation; simple coder if one expression): e.g. confining the exception to the aligned-stop
neighbourhood restores the centre rule on the manual path but then a 1-dp pull-down reads the successor while the short page fills the top
of the window — acceptable to this board only with R1–R4 met. A "most visible area" rule would also meet R1–R2 and moves portrait flips by
≈ 5 dp (319.5 vs 314) — that is a **design-seat** (Muse) decision with a portrait re-ACC, not a board requirement. Sequence with the in-flight
F1 slack-unit fix: both touch `SurfaceTransform.kt:166-172`; F1 first (it shifts the flip points by ≤ 0.2 dp, no effect on this stance).

## Not charged / out of scope

- Last-page bottom-aligned rest (OWED-F16-P3-LASTPAGE, Muse C3) — separate decision; it also explains why even the centre rule reads
  "Page 5 of 6" at the end of an all-wide document.
- The peep dim: `drawPeepDim` reads the same `currentPage()` and only dims the bottom 38 dp band, so the readout and the peep never
  contradict by construction (review §3 holds); no visual delta beyond the band.
- Shipped APK / sent verdict: no new client mail required from this seat; the orchestrator may align the owed-row wording (R6) so the next
  delivery note does not describe the item as a mere "flip".
