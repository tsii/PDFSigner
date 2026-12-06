# BOARD C1 — FINAL MERGED-RELEASE ACCEPTANCE (main `8fccc8b`)

- Seat: **final C1 merged-release acceptance board**, fresh `my/China-GLM5.4`, UI/UX acceptance authority, author ≠ reviewer
  (not the author of the code, the captures, the Muse proposal, the masters or the design verdict). Product code read-only;
  no Gradle, no emulator. Start line `C1-FINAL-MERGED-BOARD-20261206T000727Z` in `docs/SESSION_LOG.md`; this report is the
  only other file written (uncommitted).
- Subject: final merged-release captures `reports/final_validation/c1/` (attempt `C1R3-20261205T231254Z-1819909`, APK
  `app-release-final.apk`, SHA-256 `2da81c85…971631b`), compared with the frozen masters
  (`reports/close_c1/work/S02_fullwidth_dark@3x.png`, `S02_document_surface_dark@3x.png`) and the accepted C1 set
  (`reports/close_c1/impl/`).
- Binding criteria: AC-1 … AC-8 as defined in `reports/BOARD_C1_DARK_PAGE_VERDICT.md` and applied in
  `reports/BOARD_C1_DARK_PAGE_IMPL.md`.
- Inputs read first: `reports/final_validation/c1/CAPTURE.md`, `comparison.json`, `rec_slow1.txt`, `capture_log.txt`, and the
  production diff `624d09c..8fccc8b` (D1 `snapTileAbutmentsToDevicePixels`, C2 readout rule) to know what "intended" means.
- Method: sight check of whole screens, then the board's **own** pixel measurement of the committed PNGs (Pillow/numpy, exact
  values). **[B]** = board-measured, **[L]** = lane figure.

## VERDICT: ACCEPT — AC-1 … AC-8 re-confirmed on the merged release; **C1 STAYS CLOSED**

**Open counts: P0 0 · P1 0 · P2 0 · P3 0 · notes 2 · evidence gaps 6 (non-blocking, §6).**
No composition or colour-role regression from the merged D1 / C2 changes. All differences from the accepted C1 set are
(a) status-bar clock/battery glyphs (environment), (b) sub-pixel re-rasterisation of the fixture text, (c) one partial
shadow row at a different drag-end scroll phase, (d) VP9 codec drift in the placeholder frame. Nothing else differs.

## 1 Sight check (whole screens, displayed at native file size 1236 × 2748; harness shows 900 × 2000)

Seen and described (the board can see):

- **01 night cold, page 1** beside **S02 fullwidth dark master**: dark status bar (11:21, 5G, charging battery); dark top app
  bar with back arrow, "multipage.pdf", "Page 1 of 6", share and overflow icons; thin darker window strip; a true-white page
  with bold "PDF Signer Fixture - Multipage", small "Total pages: 6", large bold "Page 1", "This is body text on page 1."
  and five black Lorem-ipsum lines, crisp, same weight as the accepted capture; hairline grey ring on all four sides; below
  the page a dark gap, a light-grey peep band, the grey dock rule; dock with ‹ › pager, slider (lavender thumb, left end),
  "100 %", "Go to page: 1 of 6", Pen / Text / Sign pills; three-button nav bar. **No seam, patch, halo or tint visible.**
  Same composition, colour roles, hierarchy and action shapes as the master; master differences are state only (file name,
  page count, 75 % zoom, Pen selected, signature fields) plus the design-verdict-accepted white-paper deviation.
- **02 placeholder**: "c1_slow.pdf", "Page 1 of 3"; charcoal full-bleed page rect with grey hairline ring; three groups of
  three rounded grey skeleton bars (long / short / medium) near the top and again near the bottom, exactly the master's
  placeholder page; thin dark peep strip with hairline ring; dock unchanged. **No light bar, line or flash pixel.**
- **03 page boundary**: blank bottom of white page 1 with its ring, narrow dark gap, outlined white page 2 ("Page 2" plus
  body text), wide light-grey peep of page 3 above the dock rule; readout "Page 1 of 6". Clean edges on all three pages.
- **04 live light → night**: indistinguishable from 01 (same clock) and byte-identical to it (§2).
- **05 / 05_before (light)**: pale-lavender chrome, white page with black text, thin light outline with hairline edges,
  pale peep, lavender-tinted dock with dark slider thumb, grey nav buttons. The two are indistinguishable and byte-identical.
- **S02 document-surface dark master** (colour roles only): same dark chrome, page rect, ring and bar roles.
- **Accepted 01 / 02 / 03** displayed as well: beside the finals they look the same at whole-screen size (only the clock
  differs). 

## 2 Evidence integrity **[B]**

- `reports/final_validation/c1/SHA256SUMS` 15/15 OK; `reports/close_c1/impl/SHA256SUMS` 15/15 OK. `comparison.json` prefixes
  reproduced.
- `01_night_cold_loaded_p1` ≡ `04_night_live_toggle`: same SHA-256 `14ec83404110b1b4…`, **0 differing pixels** (whole frame).
- `05_light_regression` ≡ `05_light_before_toggle_reference`: same SHA-256 `fd51c585049d2c53…`, **0 differing pixels**.
- `02_night_placeholder` ≡ `rec_slow1_placeholder_f0042` (same SHA-256 `3ee38ce809a7…`).
- Raw stills RGBA 1236 × 2748, minimum alpha 255; `02` RGB (VP9 frame), as disclosed.

## 3 Board pixel measurements **[B]** (column x = 618 unless stated)

| Rows / cols | 01 cold night | 04 live toggle | 03 boundary | 05 = 05_before light | 02 placeholder (VP9) |
|---|---|---|---|---|---|
| top bar | `#1D1B20` | same | `#1D1B20` | `#F7F2FA` | — |
| 240–263 window strip | `#141218` (one colour over the full width) | same | `#141218` | `#FEF7FF` | `#131217` |
| top ring | 264–266 `#49454F` | same | page 1 continues | 264 `#CAC4D0`, 265 `#E4E1E7` | 264–266 `#48444F` |
| paper | 267–2009 `#FFFFFF` + neutral ink | same | p1 → 1211; p2 1250–1961 | `#FFFFFF` | `#29272F`/`#2A262F` + bars |
| bottom ring | 2010–2012 `#49454F` | same | p1 1212–1214; p2 top ring 1247–1249 | 2011–2012 `#CAC4D0` | 2010–2012 `#47454F` |
| shadow | 2013–2017 `#0B0A0D`; 2018 `#131117` | same | 1215–1219 `#0B0A0D`; 1220 `#131117` (accepted `#0E0C11`) | 2014–2017 `#D0CAD1` | 2013–2017 `#0A090E` |
| gap | 2019–2044 `#141218` | same | 1221–1246 `#141218` | 2019–2042 `#FEF7FF` | 2019–2044 `#131217` |
| peep ring | 2045–2047 `#49454F` | same | ring cols x 0–2 / 1233–1235 along 1962–2075 | blends 2043–2046 | 2045–2047 `#47454D` |
| peep | 2048–2075 `#727174` | same | 1962–2075 `#727174` (x = 100 … 1200) | 2047–2075 `#FEFAFF` | 2048–2075 `#1B1A1F` |
| dock rule / dock | 2076–2078 `#49454F` / `#1D1B20` | same | same | `#CAC4D0` / `#F7F2FA` | 2076–2078 `#48444F` |
| row y = 1000, edges | x 0–2 `#49454F`, white from x 3; white to x 1232, x 1233–1235 `#49454F` | same | same | x 0 `#CAC4D0`, x 1 `#E4E1E7`; x 1234 `#E4E1E7`, x 1235 `#CAC4D0` | x 0–2 / x 1233–1235 `#48444F` |

- **Interior census** x 3–1232 × y 267–2006 (01 / 04 / 05, identical): white **2,100,167** of 2,140,200 px; `#2B2930` ± 3:
  **0**; chromatic pixels (R ≠ G or G ≠ B): **0**; non-white pixels only in the fixture text block rows 350–771 × cols
  149–862; pure white elsewhere (y 267–345, y 780–2000, x 3–148 and x 863–1232 over the text rows). 03: page-1 visible
  interior y 267–1211 has **0** non-white px; page-2 interior y 1250–1961: white 829,394 of 875,760, placeholder 0, chroma 0,
  non-white only rows 1333–1788 × cols 149–862. Ink witness `#010101` at x 618, y 722–723.
- **Placeholder frame 02 / f0042**: rows 240–2075 maximum channel **79**; pixels within ±12 of `#FFFFFF`, `#E8E8E8`,
  `#FEF7FF`, `#CAC4D0`, `#D0CAD1`: **0**. Page rect outside the bar rows max channel 49 (ring level), inside the bar rows 79
  (bar level), 0 px brighter → no light tile seam. Bars 24 px = 8 dp at x = 400 on rows 351–374, 408–431, 468–491,
  1410–1433, 1458–1481, 1506–1529, 1740–1763, 1788–1811, 1836–1859 — **the same rows as the accepted frame**.
- **rec_slow1.txt [L]**: f0040–f0042 placeholder (`white 0`, `forbidden 0`, max channel 79, identical census), paper from
  f0043 — placeholder directly followed by paper, no intermediate frame in this recording.

## 4 AC matrix

| AC | Requirement (binding) | Evidence on the merged-release captures | Result |
|---|---|---|---|
| **AC-1** window | `#141218` around pages, no placeholder colour in the window | Strip 240–263 and gap 2019–2044 (01/04), gap 1221–1246 (03): exactly `#141218`; placeholder px in page interiors 0; in 02 the placeholder colour stays inside the page rect (window `#131217`, VP9) | **PASS** |
| **AC-2** placeholder | page `#2B2930`, `#49454F` 1 dp ring + 8 dp bars, no `#E8E8E8`; peep `#1D1B21` | 02: `#29272F` / `#48444F` / bars / peep `#1B1A1F` (drift ≤ 2 per channel, ≤ ring/bar rows identical to accepted); ring 3 px on four edges; forbidden colours 0 | **PASS** (VP9 only, state lasts 0.3 s) |
| **AC-3** no light pre-tile flash | no light page-window frame before the first tile | f0040–f0042 placeholder with `white 0` / `forbidden 0` **[L]**; delivered f0042 re-measured over every pixel x 0–1235 × y 240–2075: max channel 79, forbidden 0 **[B]**; paper from f0043 | **PASS** for cold start (G2, G3) |
| **AC-4** paper fidelity | opaque `#FFFFFF`, no tint/filter, ink unchanged, no dark patches | Interior census above: white paper, **0** placeholder px, **0** chromatic px in night and light; ink neutral; text vs accepted: identical per-line row extents on page 1 (within 1 px on page 2), ink mass per line −0.6 % … +1.3 % (page 1) / +0.3 % … +1.5 % (page 2), crisp by sight → sub-pixel re-rasterisation only | **PASS** (G4) |
| **AC-5** outline + shadow | `#49454F` 3 px ring on four edges, `#0B0A0D` 2 dp shadow, undimmed ring on the peep | Rows/cols exactly as in the table for 01/04 and 03; peep ring 2045–2047 `#49454F`; only the partial sixth shadow row in 03 differs in coverage (N1) | **PASS** |
| **AC-6** peep | white 40 % over `#141218` → `#727174` | Exactly `#727174` (01/04 rows 2048–2075; 03 rows 1962–2075, uniform across columns); placeholder peep within 2/channel | **PASS** |
| **AC-7** light unchanged | zero visual change | 05 ≡ 05_before (byte-identical); `#FEF7FF` / `#FFFFFF` / `#CAC4D0` + `#E4E1E7` hairline / `#D0CAD1` / `#FEFAFF` = the pre-C1 literals; vs accepted 05 only status bar + text raster differ (title band and dock 0 px) | **PASS** (G1) |
| **AC-8** theme re-resolution | cold night ≡ live light → night; live night → light ≡ pre-toggle | 04 ≡ 01 whole-frame byte-identical; 05 ≡ pre-toggle reference byte-identical | **PASS** for the loaded state (G2) |

## 5 Difference budget against the accepted C1 set **[B]** — D1 / C2 do not break composition or colour roles

| Final state | Differing px | Status bar y 0–53 | Title + readout band y 54–239 | Page window y 240–2075 | Dock + nav y ≥ 2076 |
|---|---:|---|---|---|---|
| 01 | 37,911 | 1,480 — clock only (x 50–145) | **0** | 36,431 — only in the nine fixture text-line rows 350–771, x 149–862; all other page-window rows 0 | **0** |
| 03 | 48,576 | 2,118 — clock + battery glyph (x 1020–1042) | **0** | 45,222 — page-2 text rows 1333–1788; + 1,236 = one full-width row y 1220; all other page-window rows 0 | **0** |
| 04 | 38,528 | 2,097 — clock + battery glyph (x 1006–1042) | **0** | 36,431 — the same set as 01 | **0** |
| 05 | 38,523 | 2,092 — as above | **0** | 36,431 — the same set as 01 | **0** |
| 05_before | 38,523 | as 05 | **0** | 36,431 | **0** |
| 02 (VP9) | 99,668 | — | — | 23,491, 94 % of all differing px with delta ≤ 4 (codec); ring and bar geometry identical | — |

- Every differing text pixel is a neutral grey in both sets (the only chromatic differing page pixels are the 1,236 of
  row 1220, i.e. the shadow blend); per-line extents at the anti-alias threshold agree exactly on page 1 and within 1 px on
  page 2 (a faint edge pixel). This is the intended D1 effect: abutting tile edges snapped to whole device pixels re-rasterise tile content by a sub-pixel amount.
  No seam is visible or measurable: white pages have 0 non-white px outside the text block, the dark placeholder has no
  pixel brighter than its bars.
- C2: the title/readout band is pixel-identical to the accepted set in all five raw stills (0 px) and final 03 ≡ final 01
  in that band and in the dock (0 px): "Page 1 of 6" is correct at the boundary state (page 1 spans y 264–1214 and contains
  the viewport centre ≈ 1157; a portrait A4 page at fit-width is not a short page, so the aligned-stop hold cannot fire).
- Composition vs masters: top bar → window strip → full-bleed page → peep → dock rule → slider + percentage → "Go to page"
  → Pen / Text / Sign pills, with the master's colour roles and action shapes. As accepted in the first C1 review.

## 6 Findings and gaps

| # | Level | Finding | Disposition |
|---|---|---|---|
| N1 | note | 03 row 1220 (partial sixth shadow row) is `#131117` in the final and `#0E0C11` in the accepted capture: same sub-pixel row of the page-rect shadow at a different drag-end scroll phase (at scroll 0 both sets show `#131117` on row 2018 of 01). One row, ≤ 5 per channel, uniform over the width | No action (capture geometry, not product) |
| N2 | note | Status-bar differences in 03/04/05 include the battery-charge glyph (x 1006–1042) besides the clock; the accepted set varies internally in the same region (accepted 01 vs 04: 1,572 px) | Environment; no action |
| G1 | gap | Pre-C1 light device baseline still not available; AC-7 rests on literals + byte-identical round trip | Unchanged |
| G2 | gap | AC-3 / AC-8 flows beyond cold start and the loaded state (rotation, document switch, S04–S06 return, toggle while a page is un-started) not recorded | Unchanged; paint logic + unit witnesses |
| G3 | gap | Frames before the page rect exists (f0001–f0039) and the post-paper "splash/transition" frames (f0087–f0917, same classifier tail as the accepted recording) not delivered | Launch chrome / recorder tail, outside the ACs |
| G4 | gap | Fixture has no ink strokes: AC-4 ink clause rests on the untouched ink layer | Unchanged |
| G5 | gap | No landscape / gutter state; emulator only; real-device validation remains the client's step after APK handover | Unchanged |
| G6 | gap | This board was write-restricted to the report (no scratch crops): text-raster equivalence rests on whole-screen sight at 0.73× plus the numeric equality of §3/§5, not on magnified side-by-side crops | On request |

## 7 Closure wording (C1)

```
C1 STAYS CLOSED on the merged release (main 8fccc8b) — final merged-release acceptance by the UI/UX board, fresh
my/China-GLM5.4, attempt C1-FINAL-MERGED-BOARD-20261206T000727Z (2026-12-06T00:07:27Z), author ≠ reviewer: verdict
ACCEPT — AC-1..AC-8 re-confirmed on reports/final_validation/c1/ (attempt C1R3-20261205T231254Z-1819909); open
P0 0 / P1 0 / P2 0 / P3 0. Board-measured (console stills): window #141218; placeholder #2B2930 + #49454F 3 px ring +
8 dp bars (VP9, drift <= 2/channel); no light pixel before the first tile (max channel 79, forbidden colours 0); paper
#FFFFFF with neutral ink and 0 placeholder / 0 chromatic pixels in night and light; shadow #0B0A0D; peep #727174; light
round trip byte-identical; live light->night byte-identical to cold night. Differences from the accepted C1 set are limited
to status-bar glyphs, sub-pixel text re-rasterisation (D1 tile-edge snap), one partial shadow row (drag phase) and VP9
drift; title/readout band and dock are pixel-identical (C2 has no effect in these states). Evidence:
reports/BOARD_C1_FINAL_MERGED.md. Non-blocking gaps unchanged (emulator only, non-cold-start flows, ink strokes,
landscape/gutters, pre-C1 light baseline); real-device validation remains the client's step after APK handover.
```
