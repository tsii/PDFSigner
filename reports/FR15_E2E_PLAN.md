# FR-15 end-to-end emulator test plan (client-ordered final deliverable)

**Target:** verify on **emulator-5560** that the consolidated FR-15 fix (6 fixes of
`reports/FR15_DIAG_COMPARISON.md` §4) works for all four mechanisms, and — first — that the
client's defect band is reproducible in the emulator at all. Read-only plan; no code, no commit.

**Environment constraints (binding, orchestrator-known):**
- Guest screencap SIGABRTs → **host-only** capture: `adb emu screenrecord screenshot <host.png>`.
- **No** force-stop / pm clear / HOME. In-app navigation only; activity relaunch via `am start`.
- MTInject pinch chains: `CLASSPATH=/data/local/tmp/MTInject.jar app_process / MTInject pinch
  <x1> <y1> <x2> <y2> <x3> <y3> <x4> <y4> <steps> <dur>` (two pointers, start → end).
- IME quirk irrelevant here (no text entry in any scenario).
- Fixture: `fixtures/out/fw4.pdf` page 1 (MediaBox 611.98×791.97 pt, dense "Step 1/Step 2" text
  blocks — content in every mid-page 256-pt cell, SHA-256 pinned in FR12_DIAG).

**Two builds:** **A = pre-fix** (current candidate lineage of `53ce895`) for Phase R;
**B = fix candidate** (incl. `FR15TileRender` / `FR15TileAudit` log lines) for Phase V.
Identical protocols on A and B give the A/B evidence pair.

---

## Phase 0 — calibration (build B, once)

0.1 `adb shell wm size` → note (W,H). Worked example below assumes 1080×2400; **substitute the
measured values in every formula** — never assume.
0.2 Continuous host-side log capture for the whole session:
`adb logcat -s FR15TileAudit:V FR15TileRender:V | tee fr15_<phase>.log` (timestamps on).
0.3 Launch app, open fw4.pdf, wait for fit-view settle (audit line with `pending=0`).
0.4 Read the **fit scale** `s0` from the audit line (`scale=…`). For 1080-wide: s0 ≈ 1080/612 ≈ 1.76.
0.5 **Band calibration (do not trust arithmetic alone):** the defect band on THIS emulator is
where the density-8 visible set exceeds the cache. Compute target pinch factor per candidate scale
`st`: `factor = st / s0`. Binary-search: pinch (Phase R protocol) to `st ∈ {4.5, 5, 6, 8}`; at each,
read the audit line's `visible` (tile count at zoom 8). **Defect scale `st*` = the scale with the
maximum `visible`; require `visible × 16 MiB > 64 MiB` i.e. `visible ≥ 5`** (1080×2400 typically
lands at st* ≈ 4.5–6 with visible 4–6). If `visible ≤ 4` at every scale (small screen), the
emulator cannot host the eviction-defect repro → record it, skip Phase R's eviction assertion and
rely on the JVM demand sweep T1 for that mechanism (state this in the report, do not fake it).
0.6 Baseline ink reference: at fit view (s0), host-capture `base_fit.png`; also at `st*` on build B
after a clean settle: `base_star.png` (used as the post-fix ink reference).
0.7 Measurement script (host, PIL — spec, implement once in `tools/fr15_metrics.py`):
- **Page-sheet mask:** columns whose median RGB ≥ (250,250,250) across ≥ 60% of rows and whose
  median is not the workspace background; the page sheet is the maximal white run between
  non-white rows. Workspace/background reference = corner pixel sample (known ~0xFFEEEEEE).
- **Metric M1 `ink_px`:** pixels inside the page sheet with `max(R,G,B) < 128`.
- **Metric M2 `uniform_blocks`:** connected components of pixels each within ±4 of one constant
  colour, area ≥ 200×200 px, fully inside the page-sheet mask; each block classified as
  `WHITE` (centre ≈ 255,255,255), `PLACEHOLDER` (≈ 232,232,232 = E8E8E8), `OTHER`.
- **Metric M3 `per_cell_ink`:** divide the page sheet into a 256-screen-px grid; `ink_px` per cell.

## Phase R — deterministic defect reproduction (build A, PRE-FIX expectation: FAIL = defect present)

R.1 Open fw4.pdf, settle at fit (audit `pending=0`).
R.2 **Single calm pinch into the band:** centre (cx=W/2, cy=H/2); start pointers
(cx, cy−350) and (cx, cy+350); end pointers (cx, cy−350×f) and (cx, cy+350×f) with
`f = st*/s0` (Phase 0.5); `steps 60, dur 900` (slow → per-event generation bumps, no storm).
R.3 Immediately read the post-settle audit line; **gate:** `zoom=8.0` and `scale ∈ [st*−0.3,
st*+0.3]`. If outside, adjust `f` by the ratio and repeat once from fit view (re-open document
in-app, no force-stop).
R.4 **Capture cadence:** host-captures at settle+5s, +10s, +20s → `repro_5s.png, _10s, _20s`.
"Settle" = first audit line with `pending=0` after the pinch.
R.5 **PASS-defect-reproduced (all must hold):**
- M2: ≥1 `PLACEHOLDER` block ≥ 200×200 px present in **all three** captures (persistence — this
  is what distinguishes the defect from transient loading), AND
- audit at settle: `cachedVisible < visible`, AND
- M1 at st* < 0.5 × M1 of `base_fit.png` scaled per area, or equivalently: M3 empty cells (ink_px
  = 0 in cells that carry text at fit view) ≥ 1 at all three captures.
R.6 Also capture one deep-zoom state (pinch to scale ≥ 12, factor = 12/s0): expect NO blocks
(visible = 4 tiles = exactly 64 MiB → fits) — this documents why the old instrumented deep-zoom
run could not see the defect. Optional but include in the report.

**Pre-fix expectation:** R.5 PASS (defect reproduced) at st* ≈ 4.5–6; R.6 clean. This is the
regime the earlier instrumented run missed because it sampled ≥12 px/pt.

## Phase V — post-fix verification (build B)

### V1 = mechanism (b): demand invariant in the 4–10 band

V1.1 From fit view, pinch to st* (R.2 protocol). Settle gate as R.4.
V1.2 Captures at settle+3s, +8s, +15s.
V1.3 **PASS:** M2 uniform_blocks = 0 (no WHITE, no PLACEHOLDER ≥ 200×200) in all captures; audit:
`cachedVisible == visible`, `pending=0`, `cacheBytes ≤ 96 MiB` in every post-settle line.
V1.4 **No churn check:** at st*, count `FR15TileRender` lines per tile key over a settled 10s
window → **≤ 1 render per tile key** after the settle audit line (pre-fix A/B evidence: build A
re-renders evicted tiles repeatedly; capture the same 10s window on build A for the comparison
number).
V1.5 Sweep: repeat V1.1–V1.3 at `scale ∈ {4.5, 6, 8, 10}` (adjust f; R.3 gate each).

### V2 = mechanism (a): blank-success tile detected + fallen back

The emulator's native renderer does not produce blank-success tiles naturally (that is the
device-only failure), so this phase verifies the **detection/fallback path** two ways:
V2.1 **Debug-only injection** (if merged; read once per tile-source construction — re-open the
document in-app after `adb shell setprop`):
- `setprop debug.fr15.forceBlankTile "0:<tileX>:<tileY>:8"` for a cell that carries text
  (pick from Phase R.6/fit view which cells have ink; e.g. the "Step 1" cell).
- Expect: `FR15TileRender … outcome=blank` for that tile, then a verification render at density 4
  (`outcome=ok … zoom=4` for the same cell) and the density-4 tile drawn upscaled.
- **PASS:** within 5s of settle: log contains `outcome=blank` then `outcome=ok` (zoom 4) for the
  cell; M3 for that cell's screen region: ink_px > 0; M2 = 0 blocks.
V2.2 **Genuinely-blank control:** `forceBlankTile` on a margin cell (no text at any zoom).
- **PASS:** `outcome=blank`, verification render also blank → classified genuine; the tile is
  cached and **request count for that cell ≤ 2 renders in 10s** (no retry loop), M2 = 0.
V2.3 **If the injection seam is NOT merged:** fall back to the witness tests (T4/T5,
`reports/FR15_DIAG_COMPARISON.md` §5) for detection/fallback correctness, and on-emulator assert
only that every render emits an `FR15TileRender` line with a well-formed `outcome=` field (T8's
log-shape contract). Record which path was taken.

### V3 = mechanism (c): pinch-storm backpressure + cancel

V3.1 From fit view, run **22 chained pinch-ins** (back-to-back, no gaps):
for i in 1..22: MTInject pinch with f_i = (st*/s0)^(1/22) ≈ 1.05–1.15 per step, alternating
centres slightly (cx, cy±80·(i mod 3)), `steps 20, dur 250` each.
V3.2 During the storm, audit lines must show: **`queueDepth ≤ 12`** at every sample (post-fix
in-flight dedupe bounds it to the distinct visible set; pre-fix it grows unbounded — capture the
build-A number for the A/B record).
V3.3 **Render-count bound:** total `FR15TileRender` lines between storm start and last audit
settle line ≤ **3 × distinct visible tile keys** (log-parse: unique keys from audit `visible`
at st*; pre-fix expect ≫).
V3.4 After the chain: settle gate, captures at +2s, +5s, +10s. **PASS:** M2 = 0 blocks in all
captures; time from end of pinch #22 to the first `pending=0` audit line ≤ **3000 ms**;
`cachedVisible == visible` thereafter.

### V4 = mechanism (d): render-thread survives an injected Error

V4.1 If the debug seam is merged: `setprop debug.fr15.throwInRender "java.lang.OutOfMemoryError:1"`
(first render after the prop read throws), re-open the document in-app, pinch to st*.
- **PASS:** log shows `FR15TileRender … outcome=exception:java.lang.OutOfMemoryError`; **≥1
  further `FR15TileRender` line within 5s** (thread alive — this is the exact assertion the
  pre-fix build fails, T3); the failing tile recovers via fallback/ladder; final captures (settle
  +5s, +10s): M2 = 0 blocks, `cachedVisible == visible`.
V4.2 If the seam is not merged: the assertion set is the Robolectric witness T3 (thread-survival)
plus on-emulator proof that `outcome=` carries the exception class (V2.3 log-shape check). State
explicitly in the report that device-native OOM itself is not emulatable.

### V5 = mechanism (e): heal fires for null-exhausted tiles

V5.1 If the debug seam is merged: `setprop debug.fr15.forceNullTile "0:<tileX>:<tileY>:8:7"` (null
delivered 7 times > `MAX_TILE_RETRIES = 6`), re-open document, pinch to st*.
- **PASS:** log sequence within one generation: 7× `outcome=exception` (or explicit null) for the
  cell → an `FR15TileAudit` line with `pending=0`, `healRounds ≥ 1` while the tile is still
  visible-missing → after the injector stops (7th null), a final `outcome=ok` for the cell within
  **3s** (5 heal rounds × 400ms cadence + margin) → capture at +5s: M2 = 0 in that cell's region.
V5.2 If not merged: Robolectric witness T7 covers the heal-gap assertion; on-emulator assert the
audit line carries `healRounds=` (log shape).

## Phase L2 — regression sweep after the FR-16 merge (mandatory re-run)

FR-16 (full-width page window) changes fit scale and viewport geometry → the demand math and
the band move. On the L2-merged build B′:
L2.1 Re-run Phase 0 fully: new `wm size` (if the window changed), new `s0` from the audit line,
re-calibrate `st*` via the `visible ≥ 5` rule — **do not reuse the pre-FR-16 factor `f`**.
L2.2 Re-run Phase R on build A′? No — A′ is historical; instead re-run **V1 (full sweep), V3 and
V5** on B′, and re-run the **JVM demand sweep T1** with the measured B′ viewport (from the audit
`visible` counts across scales {2, 4, 6, 8, 12, 24}: assert `visible × costBytes ≤ cache bound` at
every scale).
L2.3 **PASS:** identical machine criteria as V1/V3/V5 with the recalibrated protocol.

## PASS/FAIL summary (machine-checkable only)

| Phase | Criterion (numbers, no adjectives) |
|---|---|
| R | ≥1 PLACEHOLDER block ≥200×200 px in captures at +5s/+10s/+20s; audit `cachedVisible < visible`; ≥1 M3 empty text cell; all 3 captures |
| V1 | 0 uniform blocks ≥200×200 at scales {4.5,6,8,10}; `cachedVisible == visible`, `pending=0`, `cacheBytes ≤ 96 MiB` every post-settle line; ≤1 render per tile key per settled 10s |
| V2 | `outcome=blank` → `outcome=ok` zoom=4 within 5s; cell ink_px > 0; blank-margin cell: ≤2 renders/10s, no loop |
| V3 | 22-pinch storm: `queueDepth ≤ 12` every sample; renders ≤ 3× distinct keys; settle ≤ 3000 ms after last pinch; 0 blocks at +2/+5/+10s |
| V4 | `outcome=exception:java.lang.OutOfMemoryError` logged; ≥1 later render line ≤ 5s; 0 blocks at +5/+10s |
| V5 | 7 nulls → audit `pending=0, healRounds ≥ 1` → `outcome=ok` ≤ 3s → 0 blocks at +5s |
| L2 | T1 sweep green with measured B′ geometry; V1/V3/V5 criteria green with recalibrated `st*` |

## Honest boundary — what the emulator CANNOT prove

- **The device's native renderer behaviour** (pdfium/Skia returning success-without-content, or
  throwing, at zoom 8 on the Pixel 10 Pro XL) is **not reproducible on gfxstream**. The emulator
  proves the *detection, fallback, heal, backpressure and thread-survival paths* work when such a
  failure occurs (V2/V4/V5 with injection, or witness tests when the seam is absent) — it cannot
  prove the failure occurs or vanishes on the client's hardware.
- **The pure-white vs E8E8E8 colour discriminator** of the client screenshots stays unresolved
  until the device log arrives.
- Therefore the **client's next logcat is the decision instrument**: after the fix candidate
  ships, one pinch into the defect band with
  `adb logcat -s FR15TileRender:V FR15TileAudit:V` discriminates in one shot:
  `outcome=blank` → blank-success mechanism (H5) present and now handled;
  `outcome=exception:<class>` → native failure (H1/H-C) present and now handled;
  `cachedVisible < visible` with all-`ok` deliveries → eviction deficit (H-A) still biting;
  `queueDepth` large or render lines stop → backlog (H-B) / thread death (H-C).
  Absence of all four + no white blocks on screen = defect closed on device.

**Offline gate for the accompanying witness tests:** `./gradlew --offline :app:testDebugUnitTest
:app:frHarnessTest :app:assembleDebug`. This plan requires no device access, no UI/UX judgement,
and produces only numeric PASS/FAIL evidence.
