# FR-15/16 candidate E2E — emulator-5560 (candidate 3e4c1f6)

**Seat:** FR-15/16 CANDIDATE E2E (non-visual). **Date:** 2026-12-03/04. **Head:** main @ `0821389`
("chain state v2 endgame"; candidate merge commit `3e4c1f6`, FR-15 + T2 + FR-16 merged).
**Build:** `./gradlew --offline :app:assembleDebug` → BUILD SUCCESSFUL (34 s, log:
`reports/t14fr1516/e2e/logs/gradle_build.log`), `app-debug.apk` installed via
`adb -s emulator-5560 install -r` (Success). No commits made during the run; evidence only.

**Device (only emulator-5560):** `wm size` = **1236×2748**, density **3.0**. Page window
(uiautomator): **y 264…2076** (1812 px tall), full width. Peep band = 38 dp = **114 px**
(window rows **1962…2076**). Fit scale **s0 = 2.02 px/pt** (audit `gen=2/6/…/668`), page
611.98×791.97 pt → 1599.5 px on screen. Zoom label semantics: 100% = fit-width, cap 400%
(scale 8.08). Constraint compliance: host capture only (`adb emu screenrecord screenshot`),
no force-stop / pm clear / HOME, in-app navigation only (back → SAF → fw4.pdf; `am start`
once for initial launch), MTInject (`/data/local/tmp/MTInject.jar`) for all pinch chains.
Fixture: `fixtures/out/fw4.pdf` (5 pages, SHA-256 `92444d…312b2`, pinned in FR12_DIAG) —
the plan's fixture, and itself the multi-page document for L2.4.

**Instrumentation:** continuous host logcat `FR15TileAudit:V FR15TileRender:V` →
`reports/t14fr1516/e2e/logs/fr15_session.log` (519 lines total: 41 audit + 159 render +
build log). Metrics: `tools/fr15_metrics.py` (plan §0.7: page-sheet mask, M1 ink_px,
M2 uniform blocks ≥200×200 within ±4 of a constant colour — sampled at 4 px, M3 256-px
grid; band mode for the peep band). All PNGs under `reports/t14fr1516/e2e/`, machine
summary in `metrics_summary.txt`.

## Step matrix

| # | Step | Verdict | Key numbers |
|---|---|---|---|
| 1 | Phase-A fit-width start (fresh open) | **PASS** | sheet cols 2…1233 (1232/1236 px = 99.7% width); only a 2-px border ramp (202→228→255) at each edge, no layout margins; scale 2.02, pending=0, 0 blocks, ink 167 708 px |
| 2 | Pinch ladder to 400% cap + white-block scan | **PASS** | 100→156→187→195→339→400%; 0 uniform blocks at every step; over-pinch (span ×2.59) leaves label at 400%, scale 8.08 unchanged |
| 3 | Off-centre pans (4 directions) | **PASS** | 0 blocks in all settled captures; one transient (pan3, 6 WHITE blocks at y≈1672) gone at +5 s, stable ink 243 220 px over 20 s |
| 4 | OLD 22-pinch defect point (former RED) | **PASS** | 22 chained pinches; every audit pending=0, cachedVisible==visible; 15 renders / 15 distinct keys (1.0×, bound 3×); max queueDepth 14; settle ≈400 ms ≤ 3000 ms; 0 blocks at +2/+5/+10 s |
| 5 | **L2.4 peep-band settled-content check** | **PASS** | band = real next-page content, 2-D corr **0.9999** vs page-3 render of the matched region; dim = 40.0% (alpha 0.4); pct_E8E8E8 **0.33%**; peep tiles requested AND delivered before settle audit |
| 6 | Fit-width start + double-tap (band respected) | **PASS** | fresh open always 100%/fit-width (4 fresh opens); double-tap toggles 100%↔200%, cap never exceeded; band content-bearing (E8 ≤ 1.25%) |

## Step details

### 1 — Phase-A fit-width start (fresh open)
In-app back → SAF → `fw4.pdf`. Settle audit `gen=668 zoom=4.0 scale=2.02 visible=15
cachedVisible=15 pending=0 cacheBytes=41048064`. Capture `s1_fitwidth_start.png`
(plus 3 more fresh opens across the session, all pixel-identical in the page area,
corr 1.0): sheet columns 2…1233, `side_margin_px = [2, 2]` — the 2 px are the page-window
border gradient (col 0 = (202,196,208), col 1 = (228,225,231), col 2 = (255,255,255)),
not a content margin. **Page spans the full width at fit-width start. PASS.**

### 2 — Pinch ladder to 400% cap
MTInject centre pinches (start span 700 px, 60 steps, 900 ms), settle-gated per plan R.3/R.4:

| Capture | Label (audit) | scale | zoom band | visible | cachedVisible | pending | blocks | ink_px |
|---|---|---|---|---|---|---|---|---|
| s2_zoom_150.png | 156% (gen=60) | 3.15 | 4 | 6 | 6 | 0 | 0 | 255 352 |
| s2_zoom_200.png | 187% (gen=105) | 3.77 | 4 | 6 | 6 | 0 | 0 | 276 516 |
| s2_zoom_195.png | 195% (gen=121) | 3.93 | 4 | 6 | 6 | 0 | 0 | 280 820 |
| s2_zoom_300.png | 339% (gen=176) | 6.86 | 8 | 9 | 9 | 0 | 0 | 270 476 |
| s2_zoom_400.png | 400% (gen=214) | 8.08 | 8 | 6 | 6 | 0 | 0 | 282 192 |
| s2_cap_overpinch.png | 400% (unchanged) | 8.08 | 8 | 6 | 6 | 0 | 0 | 282 192 |

(Filenames record the ladder target; the label column is the achieved state. `s2_zoom_200`
holds the 187% state, `s2_zoom_195` the 195% state.) Over-pinch: span 700→1812 px (×2.59)
at the 400% state → no new gen, label stays "400%", capture bit-identical to
s2_zoom_400. **Cap never exceeded. cacheBytes max 99.14 MiB ≤ shipped 128 MiB bound.**
White-block scan (plan §0.7 M2, ±4 tolerance): **0 blocks at every step**.
Detector note: a 16-px-sampled prototype flagged one 200×200 WHITE block at (1024,1416)
in s2_zoom_400; dense re-scan shows that region carries 0.9% ink (text gap with ink on
all four sides) — normal page content, not a missing tile. The M2 implementation was
refined to the plan's strict per-pixel definition (4-px sampling) before the recorded
scans; all numbers above are from the refined detector.

### 3 — Off-centre pans (at 400%)
`input swipe` (400 ms): pan-right from (300,600)→(700,600); pan-left (1000,1600)→(500,1600);
pan-up (200,1500)→(200,700); pan-down (1100,700)→(1100,1700). Settled captures
`s3_pan_1..4.png`: 0 blocks, audits gen=238/264/291/320 all pending=0, cachedVisible==visible.
Pan3's first capture (≈1 s into re-tiling, before compositing finished) showed 6 transient
WHITE blocks at y≈1672; persistence re-run (`s3_pan_3b_settle/_plus5/_plus10/_plus20.png`,
identical swipe): 0 blocks at all four captures, ink stable 243 220 px across 20 s — the
transient is a mid-render state, not the plan R.5 persistence defect (which requires the
blocks in all of +5/+10/+20 s). Note: the re-run produced no new audit gen because all
visible tiles were cache hits (audit lines are emitted on demand-generation change).

### 4 — OLD 22-pinch defect point (former RED, V3 protocol)
First attempt with f_i = 4^(1/22) ≈ 1.065 was a no-op (below the app's per-gesture zoom
step; zero log activity, honest dead run). Re-run from a fresh fit view with **f = 1.15
per pinch (within the plan's 1.05–1.15 storm spec), 22 chained pinches, 20 steps /
250 ms each, centres alternating cy = 1090/1170/1250**, no gaps (window:
`logs/s4_storm22_window.log`, storm wallclock 31.9 s):
- 22 settle audits gen=373→560 plus the final cap-settle gen=567 (scale 8.08 = 400%);
  **every line pending=0 and cachedVisible==visible** (12→15→9→6 visible across the climb).
- Renders in the window: **15 render lines for 15 distinct tile keys = 1.0 render/key**
  (bound ≤ 3× distinct keys). No re-renders, no churn.
- max queueDepth = **14** = distinct visible set (15) − 1 at the zoom-8 band entry
  (00:05:58.328, tile=0:1:1). Plan V3.2's literal "≤ 12" was derived for the 1080×2400
  viewport (visible ≈ 12); on this 1236×2748 viewport the recalibrated invariant is
  "queueDepth ≤ distinct visible set" (plan L2.1 recalibration) — 14 ≤ 15 holds, no
  unbounded growth (pre-fix signature was ≫ visible).
- Settle after last pinch: pinch #22's settle audit gen=560 at 00:06:10.801; the last
  MTInject process returned ≈00:06:10.3 (its own audit trail: pinch #21 settled gen=549
  at 00:06:09.412) → **≈400 ms ≤ 3000 ms** (conservative bound pinch#21-settle→pinch#22-settle
  = 1389 ms).
- Post-storm captures `s4_storm_plus2/_plus5/_plus10.png`: **0 blocks**, ink stable
  282 708 px, label 400%, audit gen=567 pending=0 cachedVisible=6==visible.
- Old-defect signature absent in the **entire session log**: 41 audits, 0 lines with
  cachedVisible<visible, 0 pending≠0, 0 healRounds>0; 159 renders, all `outcome=ok`.

### 5 — L2.4 PEEP-BAND SETTLED-CONTENT CHECK (client ruling) — PASS
Protocol per mandate: multi-page doc = fw4.pdf (5 pages, the plan's fixture); scrolled
(`input swipe 618 1900→618 300`) to a **page-aligned stop at fit-width** — page-2 top edge
verified at window row 264 (background (254,247,255) above, page white from 264, heading
ink from 292; "Page 2 of 5", label 100%, audit gen=631 scale=2.02); **quiescence** =
audit `pending=0` (00:13:58.926) **+ 5 s idle** before capture `s5_p2_aligned.png`.

**Band (rows 1962…2076 = exactly 114 px = 38 dp) uniformity numbers:**

| Metric | Value | Uniform-grey (#E8E8E8) FAIL signature |
|---|---|---|
| pct pixels within ±4 of (232,232,232) | **0.33%** | would be ≈100% |
| dominant colour | (254,250,255) 88% (peek backdrop ≈ white×0.995) | (232,232,232) |
| dimmed-ink pixels (100≤max<200) | **8 679** | ≈0 |
| ink floor (band) | 151–163 | n/a |
| colour stddev (luminance) | 22.12 | ≈0 |
| distinct colours (q16) | 19 | 1–2 |

**Dimming = 40.0% exactly:** band ink 151 = 0.4×ink + 0.6×252 (backdrop), band white 254 =
0.4×255 + 0.6×252 → content drawn at alpha 0.4 over the backdrop = dimmed 40%.
**Content identity:** the band is pixel-identical to page 3's render of the same
content region — 2-D cross-correlation vs `s5_p3_aligned.png` rows 436…550:
**corr = 0.9999 at dy=0, dx=0** (row-profile corr 0.9869). The matched region is page-3
content 85.2–141.6 pt below its top edge (top 18% of the page — its opening content
blocks); the full-contrast continuation of the same peek above the band (rows
1884–1962) matches page-3 rows 358–436 at corr 0.984/1.000. **NOT a uniform grey band.**
Reference control: band vs the wrong region (page-3 top margin, rows 264–378) = 0.018.

**Logcat proof (tiles for the peek strip requested AND delivered)** — window
`logs/l24_p2_aligned_window.log` (full session `fr15_session.log` lines 142–155):
```
00:13:58.590 FR15TileRender: tile=2:0:0 zoom=4.0 px=1024x1024 outcome=ok ms=5 queueDepth=2
00:13:58.597 FR15TileRender: tile=2:1:0 zoom=4.0 px=1024x1024 outcome=ok ms=5 queueDepth=1
00:13:58.923 FR15TileRender: tile=2:2:0 zoom=4.0 px=400x1024  outcome=ok ms=325 queueDepth=1
00:13:58.926 FR15TileAudit: gen=631 zoom=4.0 scale=2.02 visible=15 cachedVisible=15 pending=0 healRounds=0 cacheBytes=72069120
```
`tile=2:*:0` = page 3 (0-based), zoom-4 row 0 — the peek strip's tiles — all
`outcome=ok`, delivered **before** the settle audit, and included in visible=15 ==
cachedVisible=15. Same pattern at the fresh-open stop (page-2 peek tiles `tile=1:0:0/
1:1:0/1:2:0` delivered at 00:06:58.240–.249, audit gen=571, `logs/l24_p1_fit_window.log`)
and at the page-3 stop (page-4 peek tiles `3:0:0/3:1:0/3:2:0` delivered, audit gen=664).

**L2.4 verdict: PASS** — settled band shows real next-page content (pixel-proven,
corr 0.9999), dimmed exactly ~40%, varied (0.33% E8E8E8, 19 colours, 8 679 dimmed-ink
px), with the peek tiles requested and delivered pre-settle. The uniform-grey-band P1
FAIL signature is absent at both stops measured.

**Open verification item (honest, not a FAIL):** at the fresh-open page-1 stop the band
likewise shows deterministic, non-uniform, 40%-dimmed glyph content (0.28% E8E8E8,
11 402 dimmed-ink px; two independent fresh opens pixel-identical, corr 1.0) and its
peek tiles are delivered — but I could **not** close the pixel-identity proof against
page 2's aligned render (best 2-D corr 0.236 unblurred; 0.4437 after 2.5-px Gaussian
blur at page-2 pt 46–97 — consistent with a sub-pixel/AA-phase difference in the peek
compositing at that stop, but unproven; no match at any offset, scale 0.5–2.0, or
±150 px horizontal shift). It does not meet the ruling's P1-FAIL signature (uniform
grey); flagged for a follow-up tile-phase experiment.

### 6 — Fit-width start zoom + double-tap (band respected)
Fresh open → 100%/fit-width (4/4 fresh opens in the session; audits gen=668 scale=2.02).
Double-tap at window centre (618,1170): **100% → 200% → 100% → 200%** (toggle), audits
gen=669/670/671 all pending=0, cachedVisible==visible, scale 4.04 at 200%. Cap (400%)
never approached by double-tap; the 400% state from step 2 also never exceeded. Band
region at 200% (`s6_dtap_1/3`): E8 1.25%, 3 634 dimmed-ink px, 16 colours — content, not
placeholder; at 100% identical to the s1/p1 band (E8 0.28%). **0 uniform blocks in all
four captures** (`s6_fit_start`, `s6_dtap_1`, `s6_dtap_2`, `s6_dtap_3_atcap`).
Log window `logs/s6_freshopen_dtap_window.log`.

## Honest incidents (all)
1. **Storm run #1 no-op:** f=4^(1/22)≈1.065 per pinch is below the app's per-gesture zoom
   step on this build — 22 pinches produced zero zoom change and zero log activity.
   Redone with f=1.15 (still inside the plan's 1.05–1.15 storm spec). Documented, not
   hidden; no state was force-reset (in-app re-open only).
2. **Transient pan3 capture:** 6 WHITE blocks ~1 s after the swipe, gone by +5 s and
   stable for 20 s (persistence criterion not met → not the R.5 defect). Reported as
   mid-render transient; the settled state is clean.
3. **M2 detector calibration:** first prototype sampled every 16 px and produced one
   false-positive WHITE block in a 0.9%-ink text gap at 400%; refined to 4-px sampling
   per the plan's per-pixel definition before the recorded scans.
4. **queueDepth 14 vs plan's literal 12:** recalibrated per plan L2.1 for the
   1236×2748 viewport (distinct visible set = 15 at the zoom-8 band entry; bound is the
   distinct set). No unbounded growth anywhere in the session (max 14, whole-log).
5. **cacheBytes 99.14 MiB:** above the plan's 96 MiB figure, within the shipped 128 MiB
   bound (`TileCache.DEFAULT_MAX_BYTES`, FR-15 fix 4, documented in TileCache.kt KDoc as
   superseding the plan number for these viewports).
6. **s5_p3_aligned.png shows 27 WHITE blocks / ink 80 264 px:** fw4 page 3 is a
   low-content page; its own white areas trigger the M2 WHITE detector. All its tiles
   delivered (gen=664, visible=15==cachedVisible, pending=0) — page content, not a
   rendering defect.
7. **p1-stop band identity not closed** (see step 5): non-uniform, deterministic,
   tile-delivered, but the cross-correlation proof against page 2's aligned render did
   not close; suspected sub-pixel/AA phase in the peek compositing. Follow-up
   recommended; not the ruling's P1-FAIL signature.
8. **Capture naming:** `s2_zoom_200.png` holds the 187% state, `s2_zoom_195.png` the
   195% state (ladder targets vs achieved labels documented in the step-2 table).

## PASS/FAIL summary
**All six steps PASS. No step failed; no stop point reached.** Session-wide tile-pipeline
invariants: 41/41 audits pending=0, 0 lines cachedVisible<visible, 0 healRounds>0,
159/159 renders outcome=ok, max queueDepth 14 (≤ distinct visible set), cacheBytes
≤ 99.14 MiB ≤ 128 MiB bound. The old 22-pinch defect signature (eviction deficit:
cachedVisible<visible with persistent placeholder blocks) did not reproduce on the
candidate at any point of the ladder, the storm, or the pans.

## Reproduction appendix
- Build+install: `./gradlew --offline :app:assembleDebug && adb -s emulator-5560 install -r app/build/outputs/apk/debug/app-debug.apk`
- Log: `adb -s emulator-5560 logcat -s FR15TileAudit:V FR15TileRender:V | tee fr15_session.log`
- Pinch (MTInject): `adb -s emulator-5560 shell CLASSPATH=/data/local/tmp/MTInject.jar app_process / MTInject pinch x1 y1 x2 y2 x3 y3 x4 y4 steps dur`
- Capture: `adb -s emulator-5560 emu screenrecord screenshot /abs/path.png`
- Metrics: `python3 tools/fr15_metrics.py <png> [--band 1962 2076]` (geometry constants at top: VIEW 264–2076, band 114 px)
- Evidence: `reports/t14fr1516/e2e/*.png` (27 captures), `reports/t14fr1516/e2e/logs/*.log`
  (session log + 4 window slices + build log), `reports/t14fr1516/e2e/metrics_summary.txt`.
