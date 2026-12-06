# C1 final capture — release / merged main

**Attempt:** `C1R3-20261205T231254Z-1819909`  
**Capture window:** 2026-12-05 23:14–23:33 UTC (final still sequence 23:21:09–23:21:49; placeholder recording 23:33:36)  
**Device:** `emulator-5560` only, 1236×2748, density 480. All numbered stills use the host console screenshot path; no guest `screencap`.  
**APK:** `reports/final_validation/app-release-final.apk`, debug-keystore signature, local and installed SHA-256 `2da81c85bc0a43557c4dbda7c82324aab6e15cf3cee697b6a71e654a9097163b`.  
**Fixture:** `fixtures/out/multipage.pdf`, SHA-256 `fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3`; `artifacts/final_validation/c1_slow.pdf`, 1,500,000 segments, SHA-256 `9764439e68358a8e93cc23552628f6b6fa7a5f502b83cd1f4622745cd570bf54`.

**No UI/UX board acceptance is claimed.** This is capture and mechanical pixel-comparison evidence only.

## Delivered files

`01_night_cold_loaded_p1.png`, `02_night_placeholder.png`, `03_night_page_boundary_gap_peep.png`, `04_night_live_toggle.png`, `05_light_regression.png`, `05_light_before_toggle_reference.png`, `rec_slow1.txt`, `rec_slow1_placeholder_f0042.png`, `capture_log.txt`, `make_slow_pdf.txt`, `controlled_drag.py`, `compare_c1.py`, `comparison.json`, and `SHA256SUMS`.

All six delivered PNG states are 1236×2748 RGBA with minimum alpha 255. `02` and the auxiliary slow-recording frame are VP9-derived, as in the accepted package; the other four are raw console PNGs. The final still sequence used the mandated `capture_lib.sh` with `OUT=/tmp/c1-final` and `LOG=/tmp/c1-final/capture_log.txt`, then copied the evidence here.

For `03`, `controlled_drag.py` performed a real 798 px upward touch drag (10 px MOVEs plus final 8 px, one-second pre-UP pause). The resulting page geometry matches the accepted boundary state: page-1 bottom ring y=1212–1214, gap y=1221–1246, page-2 top ring y=1247–1249, peep starts y=1962.

For deterministic placeholder capture with the mandated 1.5M-segment fixture, `cmd package compile --reset de.ii.pdfsigner` preceded the final `record_cold.sh /data/local/tmp/c1_slow.pdf slow1`. This changes only the disposable app's ART compilation state, not the APK or fixture. The stable placeholder frames are f0040–f0042 (`white=0`, `forbidden=0`, identical census); **f0042** is selected as `02_night_placeholder.png`. Paper starts f0043. The speed profile was restored after capture.

## Pixel comparison against `reports/close_c1/impl/`

Exact RGB inequality, mean absolute channel delta (MAD), and regions are in `comparison.json`. No pixel edits or colour correction were made.

| Final state | Accepted SHA prefix | Final SHA prefix | Differing pixels | MAD | Difference location / interpretation |
|---|---:|---:|---:|---:|---|
| `01_night_cold_loaded_p1` | `a8387b5922da` | `14ec83404110` | 37,911 | 0.526021 | 1,480 status-glyph pixels; 36,431 page-content pixels at `[149,350]–[862,771]`; dock/nav 0. Flat AC regions below are unchanged. |
| `02_night_placeholder` | `5e5d877a3e29` | `3ee38ce809a7` | 99,668 | 0.286506 | Different VP9 recording/session: 47,592 status/chrome, 23,491 page-window and 28,585 dock/nav low-amplitude codec differences. Against the accepted **slow1 f0046** frame instead: 37,580 total, only 2,077 page-window pixels, MAD 0.085559. |
| `03_night_page_boundary_gap_peep` | `b72b8c286148` | `b72d49577d03` | 48,576 | 0.793132 | 2,118 status; 46,458 page/edge pixels. Includes the one-row partial-shadow blend at y=1220 (accepted `#0E0C11`, final `#131117`) and page-2 text/tile pixels at y=1333–1788; accepted page rings/gap/peep coordinates and colours remain. Dock/nav 0. |
| `04_night_live_toggle` | `07008fc9f4cf` | `14ec83404110` | 38,528 | 0.544967 | 2,097 status; same 36,431 page-content difference set as `01`; dock/nav 0. |
| `05_light_before_toggle_reference` | `f69dadd7e2d1` | `fd51c585049d` | 38,523 | 0.528524 | 2,092 status; same 36,431 page-content difference set; dock/nav 0. |
| `05_light_regression` | `f69dadd7e2d1` | `fd51c585049d` | 38,523 | 0.528524 | Same as the pre-toggle reference. |

The recurring page-content difference set is confined to the rendered fixture text region `[149,350]–[862,771]` in `01`/`04`/light and to page-2 tile/text/edge pixels in `03`; it is consistent with the permitted merged D1 tile-edge/rasterization drift. The flat colour witnesses below are exact. The one-row y=1220 shadow blend and page-2 text raster differences are reported rather than hidden.

Internal round-trip checks are exact:

- `04_night_live_toggle` ≡ `01_night_cold_loaded_p1`: **0 differing pixels**, including the status bar in this same-minute capture; MAD 0.0.
- `05_light_regression` ≡ `05_light_before_toggle_reference`: **0 differing pixels**, byte-identical SHA-256 `fd51c585049d2c531a8bba49a4198e440e7944b10a7ccc18aea76a6108467af1`; MAD 0.0.

## Per-AC colour measurements on the final files

Coordinates use the accepted package's origin and x=618 centre column. Values are direct final-file RGB samples. “Match” means the accepted nominal/exact colour is reproduced; it is not a board verdict.

| AC | Final measurement | Comparison / capture check |
|---|---|---|
| **AC-1 window** | `01`/`04`: y=240–263 and gap y=2019–2044 `#141218`; `03`: y=240–263 and boundary gap y=1221–1246 `#141218`. `02`: VP9 `#131217` (within 1/channel). | Exact accepted raw-still colour; placeholder colour remains inside page rects, not the window. |
| **AC-2 placeholder** | `02`: page samples `#29272F` at (618,300), (618,600), (200,300), (1100,1600); ring/bars `#48444F`; skeleton x=400 y=351 `#48444D`, y=360 `#48444F`; peep `#1B1A1F`. | VP9 drift from nominal `#2B2930` / `#49454F` / `#1D1B21` is ≤2/channel, matching accepted slow-frame behaviour. Ring remains 3 px; skeleton rows remain 351–374. |
| **AC-3 no white flash** | `rec_slow1.txt`: f0040–f0042 `white=0`, `forbidden=0`; paper from f0043. Full-page census of selected f0042 over every pixel x=0–1235,y=240–2075: **0** pixels within ±12 of `#FFFFFF`, `#E8E8E8`, `#FEF7FF`, `#CAC4D0`, `#D0CAD1`; maximum channel **79**. | Same ordering and forbidden-colour result as accepted slow1; no light page-window frame precedes paper. |
| **AC-4 paper fidelity** | `01`/`03`/`04`: paper `#FFFFFF`; `01`/`04` text witness at x=618,y=722–723 `#010101`. `01` and `04` interior x=3–1232,y=267–2006: **2,100,167** exact-white pixels and **0** `#2B2930` pixels (accepted: 2,100,417 / 0; the 250-pixel white-count difference is within the reported text raster difference set). | White paper and neutral ink are retained. The fixture has no coloured ink stroke; no blue-ink claim is made. |
| **AC-5 outline + shadow** | `01`/`04`: top/bottom rings y=264–266 / 2010–2012 and left/right x=0–2 / 1233–1235 `#49454F`; shadow y=2013–2017 `#0B0A0D`; peep ring y=2045–2047 `#49454F`. `03`: page-1 ring y=1212–1214, page-2 top ring y=1247–1249 `#49454F`. | Exact accepted colours and 3 px geometry. Only the disclosed one-row partial-shadow blend in `03` differs. |
| **AC-6 next-page peep** | `01`/`04`: y=2048–2075 `#727174`; `03`: y=1962–2075 `#727174`; `02`: VP9 `#1B1A1F`. | Exact raw-still peep; placeholder peep within 2/channel of nominal `#1D1B21`. |
| **AC-7 light regression** | `05` and pre-toggle reference: window/gap `#FEF7FF`; paper `#FFFFFF`; bottom ring `#CAC4D0`; shadow `#D0CAD1`; centred top-edge sample (618,265) `#E4E1E7`; peep `#FEFAFF`; dock rule `#CAC4D0`. | Historical light literals retained; the two final files are byte-identical. No pre-C1 device baseline is claimed. |
| **AC-8 theme re-resolution** | Live light→night `04` is pixel-identical to cold-night `01` (0 pixels differ); live night→light `05` is pixel-identical to the pre-toggle light reference. | Loaded-document theme round trip is exact. Placeholder-state toggling and other flows were not recorded. |

## Limits

Emulator-only evidence; no real-device, landscape/gutter, rotation, document-switch or S04–S06-return capture is added. `02` is VP9 with the disclosed codec drift. Differences from the accepted set are quantified above; no claim is made that every content/edge pixel is identical. Board acceptance remains outside this capture seat's authority.
