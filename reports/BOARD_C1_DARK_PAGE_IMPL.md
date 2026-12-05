# BOARD C1 — DARK-PAGE IMPLEMENTATION ACCEPTANCE (commit `624d09c`)

- Attempt `BOARD-C1-DARKPAGE-IMPL-A1`, started 2026-12-05T21:29:48Z (start line appended to `docs/SESSION_LOG.md`; no further
  line written there — closing bookkeeping is left to the orchestrator).
- Seat: UI/UX acceptance board, fresh `my/China-GLM5.4`, author ≠ reviewer (not the author of the code under review, of the Muse
  proposal, of the masters or of the design verdict). Product code read-only; no Gradle, no emulator, no merge. This report is the
  only file written (uncommitted).
- Subject: `624d09c9081bca7ec847a00f991baf511dcfb0c3` "C1: implement dark page treatment and evidence", branch `close-c1-impl`,
  parent `6a5b728a5e8f667bfe0db087cf6a7ef455d79a97`.
- Binding criteria: `reports/BOARD_C1_DARK_PAGE_VERDICT.md` (AC-1 … AC-8, F1 – F6). Package under review:
  `reports/close_c1/IMPLEMENTATION.md`, `reports/close_c1/impl/*`, `reports/close_c1/impl_gates/*`.
- Method: whole screens displayed beside their masters, then the board's own pixel measurement of the committed PNGs (Pillow/numpy,
  exact values, no tolerance unless stated), the production diff, and the gate XML/logs. Every number below is marked
  **[B]** = board's own measurement or **[L]** = lane's figure taken from the package.

## VERDICT: ACCEPT — C1 may be merged

AC-1 … AC-8 are met on the delivered evidence. **Open counts: P0 0 · P1 0 · P2 0 · P3 1 (evidence-text row figure) ·
evidence gaps 7 (non-blocking, §7).** No master, geometry or chrome mismatch is introduced by `624d09c`.

## 1 Sight check (whole screens)

Displayed as whole screens at native file size 1236 × 2748 (the harness presents that size as 900 × 2000):
`01_night_cold_loaded_p1`, `02_night_placeholder`, `03_night_page_boundary_gap_peep`, `04_night_live_toggle`,
`05_light_regression`, `05_light_before_toggle_reference`, and the frozen masters `work/S02_fullwidth_dark@3x.png`,
`work/S02_document_surface_dark@3x.png`.

- **01 (night, cold, page 1 loaded)** beside **S02 fullwidth dark master**: dark status/top bar with back arrow, title, "Page 1 of 6",
  share, overflow; a thin dark window strip; a true-white page with black text, framed by a fine grey ring on all four sides; below it
  a dark gap, a light-grey peep band, the grey dock rule; dock with ‹ › pager, slider at 100 %, "Go to page: 1 of 6", Pen / Text / Sign
  pills; three-button nav bar. Same composition, colour roles, hierarchy and action shapes as the master.
- **02 (placeholder)** beside the **master's page rect**: dark page rect, grey ring, three groups of rounded grey skeleton bars
  (long / short / medium in each group) at the master's rows; thin dark peep strip; dock unchanged. This is the master's placeholder
  page, rendered.
- **03 (page boundary)**: bottom of white page 1, dark gap, outlined white page 2 ("Page 2"), light-grey peep of page 3 above the dock
  rule; readout still "Page 1 of 6" (page 1 still covers the viewport centre — pre-existing page tracking, untouched).
- **04 (live light → night)**: visually identical to 01 apart from the clock (9:17).
- **05 / 05_before (light)**: lavender chrome, white page, thin light outline, pale peep; the two are indistinguishable (and
  byte-identical, §4).
- **S02 document-surface master**: used for colour roles only (F6) — gutters, page rect, ring, bars all match the roles above.

## 2 Evidence integrity

- `impl/SHA256SUMS`: 14/14 `OK` **[B]**. `05_light_regression.png` ≡ `05_light_before_toggle_reference.png`
  (`f69dadd7…`, 0 differing pixels) **[B]**; `02_night_placeholder.png` ≡ `rec_heavy_placeholder_f0048.png` (`5e5d877a…`) **[B]**.
- Raw stills are RGBA 1236 × 2748 with minimum alpha 255 **[B]**. The log's first `01` shot (20:46:47Z, `ec5796a1…`) was superseded by
  the 20:47:58Z shot (`a8387b59…`) — the committed file **[B]**.
- Captures come from the release APK of the branch (debug-signed test install), `emulator-5560`, AVD `acc3_a37`, 480 dpi **[L]**.

## 3 Board pixel measurements (column x = 618 unless stated; raw console stills are exact)

| Rows / cols | 01 cold night | 04 live toggle | 03 boundary | 05 light | 02 placeholder (VP9) |
|---|---|---|---|---|---|
| 180–239 | `#1D1B20` | same | `#1D1B20` | `#F7F2FA` | — |
| 240–263 window strip | `#141218` | same | `#141218` | `#FEF7FF` | `#131217` |
| top ring | 264–266 `#49454F` | same | (page 1 continues) | 264–265 hairline blends | 264–266 `#48444F` |
| paper | 267–2009 `#FFFFFF` + neutral ink (R=G=B) | same | p1 → 1211; p2 1250–1961 | white | `#29272F` + bars |
| bottom ring | 2010–2012 `#49454F` | same | p1 1212–1214; p2 top ring 1247–1249 | blends 2010–2013 | 2010–2012 `#47454F/47464B` |
| shadow | 2013–2017 `#0B0A0D`; 2018 `#131117` | same | 1215–1219 `#0B0A0D`; 1220 partial | 2014–2017 `#D0CAD1` | 2013–2017 `#0A090E` |
| gap | 2019–2044 `#141218` | same | 1221–1246 `#141218` | 2019–2042 `#FEF7FF` | 2019–2043 `#131217` |
| next-page ring | 2045–2047 `#49454F` | same | — | blends 2043–2046 | 2045–2047 `#47454D` |
| peep | 2048–2075 `#727174` | same | 1962–2075 `#727174` (uniform at x = 300/618/900/1200) | 2047–2075 `#FEFAFF` | 2048–2075 `#1B1A1F` |
| dock rule / dock | 2076–2078 `#49454F` / `#1D1B20` | same | same | `#CAC4D0` / `#F7F2FA` | `#48444D` / `#1C191F` |
| row y = 1000, edges | x 0–2 `#49454F`, white from x 3; white to x 1232, x 1233–1235 `#49454F` | same | same | x 0 `#CAC4D0`, x 1 `#E4E1E7`; x 1234 `#E4E1E7`, x 1235 `#CAC4D0` | x 0–2 / 1233–1235 `#48444F` |

- **04 vs 01**: 1,572 differing pixels, all in y 18–53 (status clock/glyphs); **0 below y = 240** **[B]**.
- **Text reference of AC-4**: `#010101` at x = 618, rows 722–723 in 01/04 **[B]** (same rows the verdict cites).
- **02 / `rec_slow1_placeholder_f0046`**, every pixel of rows 240–2075 (2,269,296 px): maximum channel 82 / 81; pixels equal to or
  within ±12 of `#FFFFFF`, `#E8E8E8`, `#FEF7FF`, `#CAC4D0`, `#D0CAD1`: **0 / 0** **[B]**.
- **Skeleton bars (02, x = 400)**: y 351–374, 1410–1433, 1458–1481, 1740–1763 — 24 px = 8 dp high, at the master's rows
  (117 / 470 / 486 / 580 dp with page top 88 dp) **[B]**; rounded ends, ≈ 24 dp inset and ≈ 354 / 315 / 334 dp widths by sight
  (± 1 dp) and by the code constants (`SKELETON_*`) **[B/L]**.
- **Colour arithmetic**: peep 0.4 × 255 + 0.6 × (20, 18, 24) = (114, 113, 116) = `#727174` ✓; shadow 0.55 × (20, 18, 24) =
  (11, 10, 13) = `#0B0A0D` ✓; row 2018 = 11 % shadow coverage over the window → `#131117` (the page rect's bottom edge lies at
  ≈ 2012.1 px for A4 at fit-width; ring snapped outward to 2010–2012, shadow = rect + 2 dp → ≈ 2018.1) — geometry, not colour.

## 4 AC-1 … AC-8 matrix

| AC | Requirement (binding) | Evidence | Result |
|---|---|---|---|
| **AC-1** window | `#141218` everywhere around pages; no `#2B2930` in the window | Strip 240–263 and gap 2019–2044 exactly `#141218` (01/04); gap 1221–1246 (03); placeholder colour only inside page rects (02). Verdict rows 2016–2033: 2019–2033 `#141218`; 2016–2018 are shadow because this A4 page is 3 px taller than the verdict's fixture | **PASS** |
| **AC-2** placeholder | page `#2B2930`, `#49454F` 1 dp ring, `#49454F` 8 dp bars, no `#E8E8E8`; peep `#1D1B21` | 02 + slow1 f0046: `#29272F` / `#48444F` / bars / peep `#1B1A1F` (VP9 drift ≤ 2 per channel, §5); ring 3 px on all four edges; bars 8 dp at master rows; census forbidden colours 0. Tokens pinned by `SurfaceColorsTokenTableTest` and `values-night/colors.xml` | **PASS** (VP9 only — state lasts 0.3 s) |
| **AC-3** no white flash | before a page's first tile no `#FFFFFF`/`#E8E8E8`/`#FEF7FF`/`#CAC4D0`/`#D0CAD1` in the page window | Timelines **[L]**: rec_heavy placeholder f0046–f0063 (18 f), rec_slow1 f0043–f0046 (4 f), `white=0`, `forbidden=0`; paper from f0064 / f0047. Retained frames re-measured over every pixel **[B]**: max channel 82 / 81, forbidden 0. Board's scan of the lane's rec_cold recording (host-local) **[B]**: page rect first appears at f0042 as placeholder (0 light px), f0042–f0044 max channel ≤ 81, paper from f0045. Before the page rect exists: launcher wallpaper and a starting-window splash icon (≈ 87–90 k light px ≈ 4 % of a page, no ring/placeholder samples) — launch chrome, pre-existing, outside AC-3 | **PASS** for cold start; other flows not recorded (G1) |
| **AC-4** paper fidelity | opaque `#FFFFFF`, no tint/alpha/filter/inversion; text/ink unchanged; started page white while tiles stream | Paper exactly `#FFFFFF` over the full column 267–2009 (01/04) and page 2 (03), ink neutral greys; crop census 2,100,417 white / 0 `#2B2930` **[L]**; `pageStarted` switches the whole sheet; bitmap draw path, `tilePaint` and the ink layer are untouched by the diff. Blue-ink reference rows not in this fixture (G2) | **PASS** |
| **AC-5** outline + shadow | `#49454F` 1 dp = 3 px on four edges; `#0B0A0D` 2 dp shadow below; undimmed 1 dp ring on the peep | 264–266, 2010–2012, x 0–2, x 1233–1235 (01/04); 1212–1214 / 1247–1249 (03); shadow 2013–2017 + partial 2018; peep ring 2045–2047 undimmed. Verdict's parenthetical rows (2007–2009 / 2010–2015 / 2031–2033) belong to its s4_01_dark fixture state; the rules hold on this geometry | **PASS** |
| **AC-6** peep | white at 40 % over `#141218` → `#727174` ± 2 | Exactly `#727174` (01/04 rows 2048–2075; 03 rows 1962–2075); placeholder peep `#1B1A1F` vs `#1D1B21` (VP9) | **PASS** |
| **AC-7** light | zero visual change | 05 ≡ 05_before (byte-identical, round trip light → night → light); window `#FEF7FF`, peep `#FEFAFF`, outline `#CAC4D0` with the historical centred hairline — the same light values the design verdict measured pre-C1 (F3); light resource literals unchanged, new light tokens map 1:1 to the old hard-coded values, light draw branch is the historical code; witness tests | **PASS** on token + round-trip evidence; pre-C1 device baseline **not available** (G3) |
| **AC-8** theme resolution | cold night and live day ↔ night both yield AC-1/2/4/5/6 colours | 04 vs 01: 0 differing px below y = 240; 05 ≡ pre-toggle reference; re-resolution at construction, `onAttachedToWindow`, `onConfigurationChanged`, plus the provider for the capture surface (diff) | **PASS** for the loaded state (G1: placeholder-state toggle by unit witness only) |

## 5 Capture provenance — VP9 drift and authority of the console PNGs

- **Console stills (01, 03, 04, 05, 05_before) are authoritative** for the composited emulator frame: exact token values over large
  flat regions (`#FFFFFF` paper, `#141218`, `#49454F`, `#0B0A0D`, `#727174`, `#1D1B20`) with no off-by-one neighbours, no edge
  ringing, alpha 255, and a byte-identical round trip. They were taken after a two-identical-grabs stability poll (log: `STABLE`) **[L]**.
  Limits: emulator with software GPU (`swiftshader_indirect`), status bar is environment, no real device.
- **VP9 frames (02, rec_slow1 f0046)**: flat-area drift ≤ 2 per channel — placeholder `#29272F` vs `#2B2930` (−2/−2/−1), window
  `#131217` vs `#141218` (−1 each), ring/bars `#48444F` vs `#49454F` (−1/0/0), shadow `#0A090E` vs `#0B0A0D`, peep `#1B1A1F` vs
  `#1D1B21` (−2/−1/−2) — plus ringing at hard edges (rows 237–243) **[B]**. The lane's disclosure in `IMPLEMENTATION.md` is accurate.
  Geometry is unaffected (ring and bar rows equal the raw stills'). The codec cannot hide a light flash: luma is full-resolution and
  the maximum channel in the placeholder frames is 82 (`#E8E8E8` would be 232).
- Guest `screencap` aborts on this AVD (`screencap_abort.txt`) **[L]** — not an app property; the console path is the working equivalent.

## 6 Diff review — scope, geometry, chrome

- Production diff: `DocumentSurface.kt` (+254/−…), new `SurfaceColors.kt`, `AppGraph.kt` (override → provider), `values/bools.xml`,
  `values/colors.xml`, `values-night/bools.xml`, `values-night/colors.xml`. Tests: `C1DarkPageWitnessTest.kt` (8),
  `SurfaceColorsTokenTableTest.kt` (5). **No layout XML, composable, pager, `PageLayout`, `FullWidthDimensions` or tile-source file
  is touched** — page rects, gap, peep, dock and chrome are byte-for-byte the pre-C1 code.
- Behavioural changes are exactly: theme-token table; per-page `pageStarted`; night inset ring drawn after the peep dim and under
  the ink; night skeleton bars; pending tiles transparent at night before a page starts; re-resolution on (re)attach; capture-surface
  provider; debug-only fixed-code logging. Light (`outlineInset=false`, `skeletonBars=false`) keeps the historical branches.
- Whole-screen comparison with the masters: composition (top bar 0–80 dp, window strip 80–88 dp, page from 88 dp full-bleed, dock
  rule `#49454F`, pager, slider + readout, "Go to page: N of M", Pen / Text / Sign pills), colour roles, hierarchy and action shapes
  conform. Three-button nav bar and dock position at dp 692: environment, already ruled non-gating by the design verdict. Pen not
  selected in a fresh session: state, not mismatch. The one deliberate master-vs-render difference (white paper once loaded, hence a
  light-grey peep) is the one the design verdict accepted.

## 7 Findings and gaps

| # | Level | Finding | Disposition |
|---|---|---|---|
| N1 | **P3** (evidence text) | `IMPLEMENTATION.md` gives the 03 peep band as y 1998–2075; the board measures 1962–2075 (114 px, uniform across columns). No product impact | Correct the figure at merge/bookkeeping; no re-review |
| N2 | note | Shadow's sixth row (`#131117`, 11 % coverage) is a sub-pixel effect of the fractional A4 page bottom at this fit; imperceptible | No action |
| N3 | note (pre-existing) | Launcher wallpaper and splash icon show light pixels before the page rect exists at cold start | Launch chrome, outside AC-3 |
| G1 | gap | AC-3/AC-8 flows beyond cold start (rotation, document switch, S04–S06 return, toggle while a page is still un-started) not recorded; covered by paint logic and unit witnesses only | Optional follow-up captures |
| G2 | gap | AC-4 blue-ink reference rows absent (fixture has no strokes); ink clause rests on the untouched ink layer | Optional capture with ink in night |
| G3 | gap | Pre-C1 light device baseline not available: not at the known path; a `before_e1_light_cold_p1` shot is logged (19:42:09Z, main 6a5b728) but not committed | Token/round-trip evidence stands |
| G4 | gap | No gutter-bearing (landscape / zoomed-out) state captured | Unit witness + `backgroundPaint` logic |
| G5 | gap | 360 px-width re-display of the eight images not performed (orchestrator stop order); whole screens were displayed at native file size | On request |
| G6 | gap | Board's own full-page interior census and numeric bar x-extents not completed (first pass flawed, re-run halted); AC-4 interior rests on the lane's crop census plus the board's full column/row scans, AC-2 bar inset/widths on code constants and sight | On request |
| G7 | gap | Gate XML read from the worktree's build outputs; their timestamps vs. source mtimes not re-verified | — |

## 8 Gate evidence

XML in `app/build/test-results/…` and `ink/build/test-results/test` **[B]**: `testDebugUnitTest` 369 tests / 56 suites,
`testReleaseUnitTest` 369 / 56, `frHarnessTest` 10 / 3, `frHarnessReleaseTest` 10 / 3, `ink:test` 34 / 5 — failures 0, errors 0,
skipped 0 in all. Logs **[B]**: `BUILD SUCCESSFUL`, `EXIT=0` for each; `_done.txt` `ALL GATES DONE 2026-12-05T20:51:52Z`; ink rerun
21:20–21:21Z after the wrapper-path correction (runner error `EXIT=127`, not a test failure). Other modules green per
`IMPLEMENTATION.md` **[L]**.

## 9 Closure wording (OWED-DARK-PAGE)

```
OWED-DARK-PAGE CLOSED — commit 624d09c9081bca7ec847a00f991baf511dcfb0c3 (branch close-c1-impl, parent 6a5b728a).
Implementation acceptance by the UI/UX board, fresh my/China-GLM5.4, attempt BOARD-C1-DARKPAGE-IMPL-A1
(2026-12-05T21:29:48Z), author ≠ reviewer: verdict ACCEPT — AC-1..AC-8 met; open P0 0 / P1 0 / P2 0 (P3 1: evidence-text
row figure in IMPLEMENTATION.md). Evidence: reports/BOARD_C1_DARK_PAGE_IMPL.md (verdict), reports/BOARD_C1_DARK_PAGE_VERDICT.md
(binding ACs), reports/close_c1/IMPLEMENTATION.md, reports/close_c1/impl/01..05 + 05_light_before_toggle_reference.png +
rec_heavy/rec_slow1 (impl/SHA256SUMS 14/14 OK), reports/close_c1/impl_gates/ (testDebugUnitTest 369/56,
testReleaseUnitTest 369/56, frHarness(Test|Release)Test 10/3 each, ink:test 34/5; 0 failures/errors/skipped;
BUILD SUCCESSFUL, EXIT=0). Pixels (console stills, board-measured): window #141218; placeholder #2B2930 + #49454F 3 px ring +
8 dp skeleton bars (VP9 frames, drift <= 2/channel, disclosed); no light pixel in the page window before the first tile
(forbidden colours 0, max channel 82); paper #FFFFFF with neutral ink; shadow #0B0A0D; peep #727174; light round trip
byte-identical; live light->night equals cold night below the status bar (0 differing px). Non-blocking gaps: AC-3 flows beyond
cold start, AC-4 ink reference and landscape/gutters not captured; pre-C1 light device baseline not available; real-device
validation remains the client's step after APK handover.
```
