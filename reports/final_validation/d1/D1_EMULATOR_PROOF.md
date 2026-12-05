# D1 final emulator proof — merged main, emulator-5560

- **Attempt:** `D1-FINAL-PROOF-20261205T224407Z`
- **Window:** start `2026-12-05T22:44:07Z`; evidence complete `2026-12-05T23:08:29Z`.
- **Tree:** merged `main` HEAD `ff60ca74812563f2f32f41d8e1785537442383dd`; contains D1 `47a7b44`, C1 `23a5a32`, C2 `19598aa`.
- **Device:** **only `emulator-5560`** (`acc3_a37`, 1236x2748, density 480, API 37). No other emulator was addressed.
- **APK:** `app/build/outputs/apk/debug/app-debug.apk`, sha256 `2f1c683ed7adfabf246077ab8995bca3be7e4e8784e5ae08ceace71db77ca943`; installed with `adb -s emulator-5560 install -r`.
- **Fixtures:** `fw4.pdf` sha256 `92444d8856ce55d9e25dca8b6d1420634fc68b11e1ab1f760916ea29ddd312b2`; `multipage.pdf` sha256 `fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3`. Both pushed to `/data/local/tmp/`, mode 644.
- **Scope:** capture/measurement only. No product-code edit, merge, push, or guest `screencap`.

## Verdicts

| Case | Seam removal (two-sided) | Literal acceptance in the brief | Reason |
|---|---|---|---|
| fw4 page 1, 100% fit | **PASS** | **FAIL** | Rows 81/62 -> 3/0; columns 19/17 -> 0/0; no pitch replacement peak; samples black and impulse-free. But non-pitch natural row max is **10** (row 1624; row 341 = 5), above the required <=3. |
| multipage page 2, 100% fit | **PASS** | **FAIL** | Row 99 -> 0; column 6 -> 0; no pitch replacement peak; samples near-black and impulse-free. But non-pitch natural column max is **4** (column 567), above the required <=3. |

**Overall: the real-bitmap seam is gone on both axes in both states, but the literal <=3 natural-max acceptance is not met in either case.** The two failures are source-content rows/columns, not tile-pitch peaks (details below). They are reported as failures, not waived.

## Commands and timestamps

```bash
export PATH=/home/dev/android-sdk/platform-tools:$PATH
adb -s emulator-5560 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5560 push fixtures/out/fw4.pdf /data/local/tmp/fw4.pdf
adb -s emulator-5560 push fixtures/out/multipage.pdf /data/local/tmp/multipage.pdf
adb -s emulator-5560 shell chmod 644 /data/local/tmp/fw4.pdf /data/local/tmp/multipage.pdf

# fw4 page 1 (22:52:52Z launch)
adb -s emulator-5560 shell am start -W -a android.intent.action.VIEW \
  -t application/pdf -d file:///data/local/tmp/fw4.pdf -n de.ii.pdfsigner/.MainActivity
adb -s emulator-5560 shell uiautomator dump /data/local/tmp/fw4_p1_fit.xml
adb -s emulator-5560 emu screenrecord screenshot \
  /home/dev/PDFSigner/reports/final_validation/d1/raw/fw4_p1_fit.png

# multipage page 2 (22:58:47Z launch; Next page tap 22:58:55Z)
adb -s emulator-5560 shell am start -W -a android.intent.action.VIEW \
  -t application/pdf -d file:///data/local/tmp/multipage.pdf -n de.ii.pdfsigner/.MainActivity
adb -s emulator-5560 shell input tap 264 2172
# Bounded geometry tuning only: two controlled 33/32 px swipe pairs; final 23:02:48Z.
# No adjustment after the final capture.
adb -s emulator-5560 emu screenrecord screenshot \
  /home/dev/PDFSigner/reports/final_validation/d1/raw/multipage_p2_fit.png
adb -s emulator-5560 shell uiautomator dump /data/local/tmp/multipage_p2_fit.xml

# Evidence logs (filtered and full)
adb -s emulator-5560 logcat -d -v threadtime 'FR15TileAudit:V' 'FR15TileRender:V' '*:S'
adb -s emulator-5560 logcat -d -v threadtime
python3 reports/final_validation/d1/verify_seams.py
```

Capture times: fw4 `2026-12-05T22:53:09Z` (a repeat 3 s later differed only in the status-bar clock, 264 px); multipage final `2026-12-05T23:02:55Z`. UI dumps identify `Page 1 of 5` / `Page 2 of 6`, both at `100%`.

## Geometry and quiescence

| Case | Page rect used (x0,y0,x1,y1) | Measured white start (x=600) | Scale | Tile pitch | Actual pitch rows / cols | Historical same-state geometry |
|---|---|---|---|---|---|---|
| fw4 p1 | `[0,264,1236,1862]` | 266 (historical 266) | audit **2.02**; MediaBox-derived 2.019687 | 517.0399 px | rows **781, 1298**; cols **517, 1034** | **MATCH.** Best old/new content alignment dy=0 (MAD 1.744); border/white origin unchanged. |
| multipage p2 | `[0,296,1236,2044]` | 299 (historical 299) | audit **2.08**; MediaBox-derived 2.076348 | 531.5450 px | row **828**; col **531** | **MATCH.** Best old/new content alignment dy=0 (MAD 1.207), white origin identical. Border-band antialias colours differ under C1, but its rows and the page content do not move. |

For multipage, the predicted abutments from the band-centre page edge 296.5 are row `296.5+531.545=828.05` and column `531.545` (historical observed column 531). The final capture is the bounded-tuning endpoint; no further adjustment was made.

Quiescent debug audits (full evidence in `logcat/`):

```text
fw4:        12-05 22:52:52.711  3874  3874 I FR15TileAudit: gen=2 zoom=4.0 scale=2.02 visible=15 cachedVisible=15 pending=0 healRounds=0 cacheBytes=41048064
multipage:  12-05 23:02:49.166  3874  3874 I FR15TileAudit: gen=54 zoom=4.0 scale=2.08 visible=15 cachedVisible=15 pending=0 healRounds=0 cacheBytes=73906240
```

Both have `pending=0` and `cachedVisible==visible`. Blank controls remain pure white with zero residual: fw4 row 1815; multipage rows 1359/1890/1891.

## Two-sided pixel metrics

Definitions are exactly the D1 green-channel residual: row target minus max(above, below), column target minus max(left, right); `equal` means the two neighbours are equal. Row scan is x=2..1233; column scan uses the historical page-y range and x=2..1233. Non-pitch maxima exclude pitch +/-2. Full rankings, per-row/column fields, placeholder checks and hashes are in `d1_emulator_metrics.json`; the old/new join is `before_after.json`.

### fw4 page 1

| Axis / location | Historical equal&>10 | Merged equal&>10 | Other merged fields | Natural max (non-pitch) |
|---|---:|---:|---|---:|
| row 781 | 81 | **3** | >10 = 29; positive sum 2154; max residual 137 | **10** at row 1624 (row 341 = 5, row 828 = 4) |
| row 1298 | 62 | **0** | >10 = 21; positive sum 630; max residual 97 | same scan |
| col 517 | 19 | **0** | >10 = 15; positive sum 1418; max residual 181 | **3** (cols 108/132/290/306/324/991) |
| col 1034 | 17 | **0** | >10 = 25; positive sum 1936; max residual 195 | same scan |

Top merged rows: 1624=10, 341=5, 828=4, 375=3, **781=3**, then 2. Neither pitch row is a replacement peak. Top merged columns are all 3; both pitch columns are 0. Historical natural maxima were 3 (rows) and 7 (cols), so the row distribution changed while the column distribution improved.

### multipage page 2

| Axis / location | Historical equal&>10 | Merged equal&>10 | Other merged fields | Natural max (non-pitch) |
|---|---:|---:|---|---:|
| row 828 | 99 | **0** | >10 = 36; positive sum 2674; max residual 152 | **2** at row 659 |
| col 531 | 6 | **0** | >10 = 0; positive sum 0; max residual 0 | **4** at col 567 (cols 379/443 = 3) |

Top merged rows: 659=2, 395=1, 763=1, 565=1, 760=1, 441=1, 501=1, 731=1; pitch row 828 is not a peak. Top merged columns: 567=4, 379=3, 443=3, 205=2, 584=2; pitch col 531 is zero.

The two natural-max failures are not at the tile pitch. Mapped into the preserved untiled references, the fw4 row-1624 signals coincide with real bright/dark source structure (e.g. reference above/at/below `[23,50,36]`, `[211,237,227]`), and the multipage reference itself has a natural equal-neighbour column count of 4 at column 853. Thus the merged renderer is exposing source structure that the old, slightly different resampling smoothed; this explains the changed natural distribution but does **not** satisfy the brief's literal <=3 bound.

## Sample RGBA and reference control

At the six D1 coordinates, `above/at/below` and `left/at/right` are reported in full in the JSON. Summary:

| Case (x,row) | Merged above / at / below RGBA | Merged left / at / right RGBA | Untiled reference above/at/below | Impulse? |
|---|---|---|---|---|
| fw4 (81,781) | 0 / **0** / 0 | 37 / **0** / 207 | 0 / 0 / 0 | none; at is black |
| fw4 (206,781) | 0 / **0** / 0 | 190 / **0** / 175 | 0 / 0 / 0 | none; at is black |
| fw4 (267,1298) | 0 / **0** / 0 | 208 / **0** / 143 | 0 / 0 / 0 | none; at is black |
| multipage (152,828) | 2 / **2** / 2 | 75 / **2** / 109 | 0 / 0 / 0 | none; constant near-black row |
| multipage (197,828) | 9 / **9** / 9 | 213 / **9** / 38 | 0 / 0 / 0 | none; constant near-black row |
| multipage (500,828) | 9 / **12** / 25 | 247 / **12** / 7 | 0 / 0 / 0 | none; monotonic content edge, not a one-row impulse |

The fw4 samples match the untiled black reference exactly. The multipage samples are impulse-free and near-black but are **not byte-equal** to the reference zeros (2/9/12); this is recorded as a residual fidelity difference, not hidden.

## Softening / clipping checks

- Mean absolute green gradient, old -> merged: fw4 `14.438194 -> 14.429154` (ratio **0.999374**); multipage `1.811430 -> 1.809353` (ratio **0.998854**). Both are within 0.12%, far inside the 0.5% no-material-softening bound; there is no blanket blur.
- Pure-black page pixels increased (fw4 34,984 -> 37,235; multipage 9,588 -> 10,034), and pure-white pixels did not collapse (fw4 1,662,933 -> 1,663,393; multipage 2,102,570 -> 2,103,491). This is consistent with preserved/higher contrast, not clipping or white-gap substitution.
- No pitch row/column is a white band: fw4 row 1298 mean green 210.977 and cols 517/1034 means 225.999/238.628; multipage row 828 mean 216.996 and col 531 mean 244.576. Blank controls are intact.
- Placeholder colours do not form a seam: fw4 longest E8 run 6 px; multipage longest E8 run 2 px; audits are complete.

## Artifacts

Under `reports/final_validation/d1/`:

- `verify_seams.py`, `verify_seams_run.txt` — reproducible two-sided measurement.
- `d1_emulator_metrics.json` — full metrics, rankings, samples, audits, geometry, hashes.
- `before_after.json` — concise old/new join against the preserved D1 metrics.
- `raw/` — final host-console PNGs; `raw/fw4_p1_fit_repeat.png` stability check; `raw/attempts/` bounded multipage tuning history.
- `logcat/` — per-capture tile and full logs; `ui/` — UI hierarchy dumps.
- `crops/`, `comparisons/` — lossless 4x nearest-neighbour before/after crops and whole-screen sheets.
- `old/` — preserved D1 screenshots, classification/review, old tool and old metric JSONs; `reference/` — untiled zoom-4 controls.
- `SHA256SUMS.txt`, `environment.txt` — custody hashes and device/APK/fixture identity.

## Limits

Two fixtures/pages at fit width, light theme, one emulator and one merged build only. No real-device, all-zoom, pan-phase, dark-theme or human-visibility claim. The natural-max <=3 bound came from the old captures' row distribution; the old fw4 all-column natural maximum was already 7, so applying <=3 to columns is stricter than that historical baseline. The merged renderer's natural maxima (10 row / 3 col for fw4; 2 row / 4 col for multipage) are reported exactly as measured. Exact reference-black sample equality holds for fw4, while multipage is near-black but not byte-identical. All files are left uncommitted.