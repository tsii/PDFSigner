# D1 / OWED-FR15-SEAM — diagnostic classification

- **Attempt:** `D1-SEAM-CLASS-20261205T185430Z`
- **Branch / HEAD:** `close-d1-classification` / `6a5b728a5e8f667bfe0db087cf6a7ef455d79a97`
- **Capture commit:** `e8a81532d9c4de9bf47386965e1f8e2462331b7a`
- **Scope:** read-only product-code analysis; no fix, build, emulator, commit, or push.
- **Preserved tool attempt ID:** `D1-SEAM-20261204T123941Z` (embedded in the imported tool and retained for byte-reproducibility).

## Verdict

**OWED-FR15-SEAM = `production-visible-fix-owed`.** The settled, real-bitmap captures contain a
one-device-pixel, lighter compositing impulse at the horizontal tile-destination abutments. The rows
coincide with the 256 pt tile pitch, are extreme outliers against every other row on the same page,
and are absent at the corresponding locations of the preserved untiled zoom-4 references. They are
not placeholder rows and are not explained by ordinary text edges.

**Priority recommendation: P3, fix owed at the next FR-15/rendering touch; not release-gating on
this evidence alone.** This must not be closed as cosmetic/harness-only. The defect is visible in
production pixels, but it is faint, one pixel tall, content-gated, and causes no demonstrated
functional or content loss; the evidence does not justify escalation above P3.

## 1. Inputs, custody, and quiescence

All coordinates below are absolute pixels in the preserved 1236x2748 RGBA screenshots.

| Input | Role | Bytes | SHA-256 |
|---|---|---:|---|
| `reports/t14fr1516/e2e/s6_fit_start.png` | fw4 page 1, 100% fit-width, real tiles | 703903 | `edd542474cb78f22a6fecd276825919cc49b8bcb6f0f9d25bdbd668c3f487e52` |
| `reports/t14fr1516/t14r/raw/f15_pre.png` | multipage page 2, pre-pinch fit-width, real tiles | 221108 | `e0ca4a7576eee7c618f333aa88cc4b4cfc37bd511a00a9408341a44a56f8d355` |
| `tools/close_d1_seam_metrics.py` | preserved diagnostic tool | 5604 | `87b06750c6ca615bbb6a345902cccc90671d85f0013e91f09d95910695bfbd5b` |
| `reports/close_d1/reference/fw4_p1_z4.png` | preserved untiled fw4 page-1 zoom-4 reference, 2448x3168 | 976867 | `20ec89cd319aaa226891e0d38fc97fd3dca5cf479f933857d025f29a5feb8b6c` |
| `reports/close_d1/reference/multipage_p2_z4.png` | preserved untiled multipage page-2 zoom-4 reference, 2382x3368 | 136339 | `da6f3e5364a7ac54bac82c4e6644e0e8006ed0269198cf360b33cbce3a9f7ee3` |

Supporting quiescence records:

- `reports/t14fr1516/e2e/logs/s6_freshopen_dtap_window.log`
  (sha256 `eb20e300901bf14ad91a679861b22f063e3e183d48d8c5a98917a54ab7e5b61c`) contains
  `00:42:04.638 FR15TileAudit: gen=668 zoom=4.0 scale=2.02 visible=15 cachedVisible=15 pending=0 healRounds=0`.
  `reports/E2E_FR1516_CANDIDATE.md` §6 identifies this as the fresh-open 100%/fit-width state and
  includes `s6_fit_start.png` among the zero-uniform-block captures.
- `reports/t14fr1516/t14r/logcat/logcat_final.txt`
  (sha256 `f7296f35fb210ff5c07bb7fd544c038ad5ea32ad83c2761b41b0aab3607109ea`) contains
  `01:30:04.068 FR15TileAudit: gen=717 zoom=4.0 scale=2.08 visible=12 cachedVisible=12 pending=0 healRounds=0`.
  The capture log records `f15_pre` at 01:30:32, 28 seconds later; `reports/T14R_FR1516.md` identifies
  the multipage page-2 FR-15 state and its subsequent 125% settle.

Thus both analysed frames are post-delivery/quiescent real-bitmap states, not frames with pending or
missing tiles. The preserved tool rerun also reproduced `seam_metrics.json` and both nearest-neighbour
crops byte-for-byte (hashes in §7).

## 2. Commands

```bash
# First action: append attempt + UTC to docs/SESSION_LOG.md.

git checkout close-d1-seam -- reports/close_d1 tools/close_d1_seam_metrics.py
ls -l reports/t14fr1516/e2e/s6_fit_start.png reports/t14fr1516/t14r/raw/f15_pre.png
sha256sum reports/t14fr1516/e2e/s6_fit_start.png reports/t14fr1516/t14r/raw/f15_pre.png
python3 tools/close_d1_seam_metrics.py > /tmp/close_d1_seam_run.json

git diff --no-ext-diff --unified=3 e8a8153..HEAD -- \
  app/src/main/java/de/ii/pdfsigner/ui/document/real/PdfRendererTileSource.kt
git diff --no-ext-diff --exit-code e8a8153..HEAD -- \
  app/src/main/java/de/ii/pdfsigner/ui/document/DocumentSurface.kt \
  app/src/main/java/de/ii/pdfsigner/ui/document/surface/TileGrid.kt
```

Supplemental read-only Pillow/NumPy scans used the same green-channel residual definition to rank
all page rows and compare the mapped untiled references. Their complete results are
`row_scan_metrics.json`, `reference_metrics.json`, and `reference_samples.json` in this directory.
No product source was edited and no Gradle/Android command was run.

## 3. Source-comparison evidence

### 3.1 Requested `PdfRendererTileSource.kt` comparison

The requested diff is **logging-only: 4 insertions, 8 deletions**. Exact diff:

```diff
@@ -2,7 +2,7 @@
 import android.graphics.Bitmap
 import android.graphics.Matrix
-import android.util.Log
+import de.ii.pdfsigner.applog.AppLog
@@ -227,7 +227,7 @@
-            Log.w(TAG, "tile render failed for $request: ${t.message}")
+            AppLog.w(TAG, "tile_render_failed", t)
@@ -293,11 +293,7 @@
-                Log.w(
-                    TAG,
-                    "page ${request.page}: renderer space ${page.widthPt}x${page.heightPt} != " +
-                        "MediaBox ${mb.width}x${mb.height} (rotate/crop not in T3 scope) — tile skipped",
-                )
+                AppLog.d(TAG) { "renderer_space_mismatch page=${request.page} rendererPt=${page.widthPt}x${page.heightPt} mediaBoxPt=${mb.width}x${mb.height}" }
@@ -335,7 +331,7 @@
-        Log.w(TAG, "render task failed for $request: ${t.message}")
+        AppLog.w(TAG, "render_task_failed", t)
```

There is no bitmap creation, render-matrix, `getPixels`, tile-dimension, or destination-rectangle
change in that file. The condition for continuing is therefore met; no fresh capture is required.

### 3.2 Actual compositing path is also unchanged

The additional compositor check returned **exit 0 with empty diff** for both
`DocumentSurface.kt` and `TileGrid.kt`. In the current source:

- `TileGrid.kt:21` sets `TILE_PT = 256f`; `userRect` (`:53-60`) defines the abutting user-space tiles.
- `DocumentSurface.kt:694` computes `dst = docRectOf(page, layout, userRect)`; `:702` executes
  `canvas.drawBitmap(cached.bitmap, null, dst, tilePaint)`; `tilePaint` has `isFilterBitmap=true`
  (`:270`). Placeholder drawing is the separate `cached == null` branch (`:695-700`).
- `DocumentSurface.kt:761-767` computes destination edges directly from user-space rectangle edges.

The observed rows are quantitatively the expected abutments:

| Case | Logged fit scale | 256 pt pitch on screen | Page top | Predicted abutment rows | Observed |
|---|---:|---:|---:|---|---|
| fw4 page 1 | 2.02 px/pt | 517.12 px | 264 | 781.12, 1298.24 | **781, 1298** |
| multipage page 2 | 2.08 px/pt | 532.48 px | 296 | 828.48 | **828** |

## 4. Pixel metrics

### 4.1 Definitions and per-case rows

The preserved tool measures the exact green byte over `x=2..1233` (1232 samples):

- `residual[y] = green[y] - max(green[y-1], green[y+1])`;
- `equal` means `green[y-1] == green[y+1]` — a one-row bright impulse, unlike a monotonic text edge;
- `>10` counts residual greater than 10 levels; `positive_sum` sums positive residuals;
- `eq+13..17` and `eq+55..70` count equal-neighbour pixels in the two observed impulse bands.

| Case | Row | Role | Mean G | Positive sum | >10 | Equal & >10 | Eq +13..17 | Eq +55..70 | Max residual |
|---|---:|---|---:|---:|---:|---:|---:|---:|---:|
| fw4 p1 | 780 | adjacent/natural control | 197.895 | 6036 | 70 | 1 | 0 | 0 | 219 |
| fw4 p1 | **781** | **tile abutment** | **194.043** | **4094** | **133** | **81** | **64** | **1** | **132** |
| fw4 p1 | 782 | adjacent control | 174.090 | 0 | 0 | 0 | 0 | 0 | 0 |
| fw4 p1 | 1297 | adjacent control | 202.691 | 129 | 4 | 0 | 0 | 0 | 25 |
| fw4 p1 | **1298** | **tile abutment** | **212.535** | **2251** | **98** | **62** | **50** | **0** | **76** |
| fw4 p1 | 1299 | adjacent/natural control | 214.601 | 1358 | 28 | 0 | 0 | 0 | 90 |
| fw4 p1 | 1815 | blank-page control | 255.000 | 0 | 0 | 0 | 0 | 0 | 0 |
| multipage p2 | 826 | natural control | 200.539 | 230 | 5 | 0 | 0 | 0 | 17 |
| multipage p2 | 827 | adjacent control | 211.252 | 137 | 4 | 0 | 0 | 0 | 31 |
| multipage p2 | **828** | **tile abutment** | **225.819** | **9759** | **195** | **99** | **5** | **60** | **80** |
| multipage p2 | 829 | adjacent control | 210.584 | 349 | 9 | 0 | 0 | 0 | 78 |
| multipage p2 | 830 | natural control | 204.092 | 161 | 2 | 1 | 0 | 0 | 123 |
| multipage p2 | 1359 | blank-page control | 255.000 | 0 | 0 | 0 | 0 | 0 | 0 |
| multipage p2 | 1890 | blank-page control | 255.000 | 0 | 0 | 0 | 0 | 0 | 0 |
| multipage p2 | 1891 | blank-page control | 255.000 | 0 | 0 | 0 | 0 | 0 | 0 |

The full per-row values are in `seam_metrics.json`.

### 4.2 All-page ranking and spatial character

A separate scan of every page row confirms that the equal-neighbour test is not merely selecting
bright text. **The maximum for any non-abutment row in either page is 3 pixels.**

- fw4: row 781 ranks **1/1596** (81), row 1298 ranks **2/1596** (62). The next rows are ordinary
  content rows 663 and 375 with only 3 each. Row 663 has 88 pixels `>10` and positive sum 7868 but
  only 3 equal-neighbour pixels; this is natural edge structure, not the seam signature.
- multipage p2: row 828 ranks **1/1746** (99); every non-abutment row has at most 3.
- On seam rows, respectively 80/81, 62/62, and 82/99 equal-neighbour signals have both neighbours
  below green 128; 44, 30, and 48 have both neighbours at or below green 10. Median equal-neighbour
  residuals are 15, 14, and 60 levels. Thus the impulse is predominantly in dark content, where a
  light one-pixel interruption is meaningful.
- Signals recur across the page width wherever content crosses the abutment (eight x-bin counts for
  row 781: `7,8,10,11,10,14,17,4`; row 828: `3,26,20,18,22,10,0,0`). The longest contiguous binary
  `equal & >10` run is only 2, 2, and 3 pixels respectively. This is a coherent **row/tile-phase**
  artifact, not a solid line painted across blank paper.

The row rankings and x-bin details are preserved in `row_scan_metrics.json`.

### 4.3 Sample RGBA values and untiled-reference control

The following are complete `above / at / below` RGBA samples at the stated `(x,row)`. Every sample
has R=G=B and alpha 255. The mapped untiled-reference control is also given as RGB triplets.

| Case and sample | Real settled capture: above / at / below RGBA | Untiled zoom-4 reference: above / at / below RGB |
|---|---|---|
| fw4 `(81,781)` | `[0,0,0,255]` / **`[15,15,15,255]`** / `[0,0,0,255]` | `[0,0,0]` / `[0,0,0]` / `[0,0,0]` |
| fw4 `(206,781)` | `[0,0,0,255]` / **`[15,15,15,255]`** / `[0,0,0,255]` | `[0,0,0]` / `[0,0,0]` / `[0,0,0]` |
| fw4 `(267,1298)` | `[0,0,0,255]` / **`[15,15,15,255]`** / `[0,0,0,255]` | `[0,0,0]` / `[0,0,0]` / `[0,0,0]` |
| multipage `(152,828)` | `[0,0,0,255]` / **`[63,63,63,255]`** / `[0,0,0,255]` | `[0,0,0]` / `[0,0,0]` / `[0,0,0]` |
| multipage `(197,828)` | `[5,5,5,255]` / **`[65,65,65,255]`** / `[5,5,5,255]` | `[0,0,0]` / `[0,0,0]` / `[0,0,0]` |
| multipage `(500,828)` | `[2,2,2,255]` / **`[65,65,65,255]`** / `[8,8,8,255]` | `[0,0,0]` / `[0,0,0]` / `[0,0,0]` |

The screen-to-reference mapping uses the MediaBox-derived zoom-4 scale. At the corresponding
reference boundary rows (fw4 1024 and 2048; multipage 1025), `equal & >10` is **0** in both
references. The reference therefore has dark content at these samples, but not the composited
screen's one-row light impulse. Complete mappings and reference row metrics are in
`reference_samples.json` and `reference_metrics.json`.

### 4.4 Placeholder exclusion

| Case | E8E8E8 in page | Max E8E8E8 in one row | Longest E8E8E8 x-run | EEEEEE in page | Max EEEEEE in one row | E8/EE pixels on seam row |
|---|---:|---:|---:|---:|---:|---|
| fw4 p1 | 990 | 48 | 15 | 1204 | 18 | row 781: 2/6; row 1298: 5/4 |
| multipage p2 | 167 | 6 | 2 | 270 | 7 | row 828: 1/3 |

There is no full-width or tile-sized E8E8E8/EEEEEE row. The sampled seam RGBA values are dark
neutral values (15 or 63), not E8/EE. Blank controls are pure white (mean green 255, zero residual).
The audit records independently show `pending=0` and `cachedVisible==visible`. Accordingly, neither
the former NoTiles placeholder mechanism nor a pending tile can explain these real-bitmap rows.

## 5. Classification rationale and visibility limits

The evidence supports a real compositing seam, not harness-only placeholder behaviour:

1. **Exact geometry:** all three rows land on successive 256 pt destination abutments at the
   independently logged fit scales.
2. **Coherent one-pixel impulse:** the target row is brighter than two identical neighbours at
   dozens of content pixels, while adjacent/natural rows do not share that signature.
3. **Not source-content rasterisation:** mapped untiled zoom-4 references remain black at all six
   sampled triplets and have zero equal-neighbour seam residual at the corresponding boundary rows.
4. **Not placeholder paint:** real-tile audits are quiescent and complete; placeholder colours do
   not form the seam rows.

**What a real user can see:** at fit-width, a user can see a faint, one-device-pixel light
interruption where dark printed content crosses a tile abutment. On the 3.0-density capture surface,
one image pixel is 1/3 dp. The multipage examples (0→63→0 and 5→65→5) are locally substantial;
the fw4 examples (0→15→0) are subtler. It may be noticeable during close reading of dense content,
but it is not a continuous white rule across the page and disappears from measurement on white
paper. No claim is made that every user will notice it, that every document/zoom/theme is affected,
or that content is missing.

Limits: this is pixel evidence from two fixtures/pages on emulator-5560 at fit-width, not a
human-observer study or real-device visibility trial. The result establishes a production-rendered
artifact and its mechanism; it does not quantify noticeability across the device population or
justify severity above P3.

## 6. What an owed fix must prove

A future fix must provide all of the following; this diagnostic deliberately implements none of it:

1. **Same-state real-bitmap before/after evidence** on the same two fixtures at fit-width
   quiescence (`pending=0`, `cachedVisible==visible`), with preserved PNG/audit hashes and matching
   page geometry. Include whole-screen same-state comparisons and lossless nearest-neighbour crops.
2. **Removal of the abutment signature, not a moved/blurred line:** at rows 781/1298 and 828 (and
   any newly examined abutments), `equal & >10` must return to the natural-row distribution. For
   these captures the measured non-abutment maximum is 3, so the fix should eliminate the 81/62/99
   outliers and the 64/50-pixel +13..17 and 60-pixel +55..70 clusters, with no replacement peak at
   the tile pitch in the all-page scan. A blanket smoothing/blur change is not acceptable proof.
3. **Sample/content fidelity:** the six mapped above/at/below triplets must no longer show the
   one-row compositing impulse relative to the untiled reference (or any residual must be explained
   by source content). Text and edges must remain sharp, with no clipping, duplication, overlap,
   white gap, or placeholder substitution.
4. **No new seam direction or state regression:** inspect horizontal and vertical abutments, blank
   rows, pan/zoom/settle behaviour, and tile audits; pending/missing/blank tiles and cache invariants
   must not regress. Claims are limited to states actually captured.
5. **Normal independent validation:** focused regression witnesses plus the project-required
   unit/emulator release gates and independent review. A visual fix must also satisfy the standing
   whole-screen master-comparison rule where applicable.

## 7. Generated artifacts and hashes

| Artifact | SHA-256 |
|---|---|
| `reports/close_d1/seam_metrics.json` | `ad1bed3cd527535daf499820593829599f9197a39b665305779c0f0c9909e897` |
| `reports/close_d1/fw4_fit_p1_row781_crop.png` | `64ce67f13ff97e2a0dca23d3d80f93939395210fc361cd409d5f3cb1820bb457` |
| `reports/close_d1/multipage_p2_row828_crop.png` | `8d6dbe1036376aed56387b99efac1f5159da4bb9adafbf3355d85a5281ec06c1` |
| `reports/close_d1/row_scan_metrics.json` | `eca3fe1d7923c9faf998009abc7ae0db145b6577e6f04e419e4becfe47084920` |
| `reports/close_d1/reference_metrics.json` | `5f6b63012c976209a1934386a1de1896f0695141638f679dcbbebb2ff0b27583` |
| `reports/close_d1/reference_samples.json` | `b1dd1753301f49cc650c90bd6a5dbf38864a00639308207e294266b16ea70ab8` |

The two crops are 4x nearest-neighbour enlargements (no pixel-value enhancement). `summary.json`
contains the machine-readable verdict, per-case data, source checks, limits, required fix proof, and
the hashes of all supplemental artifacts.
