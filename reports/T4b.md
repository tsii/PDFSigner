# T4b — AndroidView ink integration (lane/t4b-ink-view)

**Task:** T4b — de-risk AndroidView ink integration · **Coder:** NV (`my/work-zai-org-glm-5.3-verda`) · **Review:** RV-C booked after this commit
**Duties (ledger, quoted):** **D-F3-pen** ("Velocity-sensitive freehand pen (finger), stroke width follows speed"), **D-F3-styles** ("Pen colour and base thickness selectable" — API now, controls arrive with T13), **D-N1-latency** ("Responsiveness: immediate-feeling interactions; frame drops/input lag are defects") on-device side.
**Worktree:** `/home/dev/PDFSigner/wt/inkb`, branch `lane/t4b-ink-view` (base: main with T1 scaffold + T4a stroke math `0e23743`).

## Step log

| Time (UTC) | Attempt | Step |
|---|---|---|
| 22:11 | T4b-a1 | Step-log line written; background read: `ink/` (all pipeline sources), `reports/T4a.md`, `DocumentSurface.kt` (T1 placeholder), core contract (`InkStroke.kt`, `SurfaceLayer.kt`), `docs/DUTY_LEDGER.md`, `docs/PROJECT_DESCRIPTION.md` §F3/N1 + UI-stack decision. |
| 22:12 | T4b-a1 | RV-C verdict on T4a received: PASS_WITH_CHANGES, OW-8 (ms→ns at input boundary) + OW-9 (surface owns the one view→user-space transform; carry baseWidth+page) booked to this task — both land inside T4b's integration boundary. Plan: composite builds (`includeBuild` core+ink), `DocumentSurface` ink path, AVD + instrumented draw test + Choreographer frame witness. |
| 22:13 | T4b-a2 | Environment: installed `system-images;android-37.0;default;x86_64` rev 6 (first API-37 image; app minSdk 37), created AVD `t4b_ink_a37` (pixel_7, later 4096 MB RAM). Logged in `docs/SESSION_LOG.md`. |
| 22:14 | T4b-a2 | ink/ toolchain: bumped Kotlin 2.0.21→2.3.21 in `ink/build.gradle.kts` (composite-build metadata compatibility; no ink source change). Added ONE ink accessor: `StrokeBuilder.centreline()` (behaviour-identical; `build()` now delegates to it) — the contract's per-point widths come from the smoothed centreline; alternatives were re-deriving velocities in the surface (duplicate math, forbidden) or reverse-engineering the polygon layout (fragile). Additive only; flagged for RV-C. Re-ran ink suite: **23/23 green** under 2.3.21 (Gradle 8.10.2 standalone still works). |
| 22:15 | T4b-a3 | Implementation: `DocumentSurface.kt` rewritten (ink path + pen API + `SurfaceLayer.activatePen`), new `InkSurfaceTransform.kt` (OW-9: single view→user-space mapping), root `settings.gradle.kts` `includeBuild("core")`/`includeBuild("ink")`, app deps + instrumentation runner. |
| 22:19 | T4b-a3 | Tests written: `InkSurfaceInstrumentedTest` (draw+pixel+contract test, Choreographer frame-pacing test), host `InkTestActivity` + debug-variant manifest. |
| 22:25 | T4b-a4 | Heavy build 1 `./gradlew connectedDebugAndroidTest`: compile fix (`activatePen()`), then environment fights: (a) my first emulator died mid-run, (b) Gradle attached to ANOTHER lane's AVD (`t13a_ui_a37`, shared adb) — no tests executed there; recovered by pinning `ANDROID_SERIAL=emulator-5624`. All device evidence below is from my AVD only. |
| 22:48–23:13 | T4b-a5 | Test iterations on my AVD: (1) activity-in-test-PKG → moved host to `app/src/debug` (app process); (2) first-touch JIT warmup 42 ms → 3 warmup strokes, steady-state asserted (JIT warmup logged separately); (3) smart-cast compile fix; (4) pixel-threshold calibrated (antialias eats a fixed core on both zones; measured 1.96 px-ratio for 2.49 width-ratio, threshold 1.5×); (5) system_server crashes at activity-close transitions (`TaskSnapshotPer` → `GoldfishMapper::readFromHost`) — tried FLAG_SECURE (ineffective), 4 GB RAM (no fix), method ordering (mitigation). **Each test passed** in connected runs; also verified solo via `am instrument`: both "OK (1 test)". |
| 23:14 | T4b-a5 | **T13a warning received** (same API-37 image): PixelCopy/screencap broken (goldfish readback), RegionSamplingThread crashes on visible edge-to-edge windows. Complied: pixel verification switched to in-process software capture (`View.draw(Canvas)` — same onDraw path, no window readback); test host theme `Theme.T4bInkTest` opts out of enforced edge-to-edge (API 35+ attr) with **opaque** system bars. |
| 23:18 | T4b-a6 | **VERIFY — `./gradlew connectedDebugAndroidTest` BUILD SUCCESSFUL: 2/2 tests green, 0 failures, 0 errors, no system crash** (XML timestamp 23:18:51). Warm boot 70–72 s (inside R15 gate). Emulator shut down when idle (R15). DONE. |

## Summary (≤25 lines)

- `DocumentSurface` is now the low-latency ink path on the single custom View (UI-stack decision, OW-4 kept): `onTouchEvent` reads **all historical samples** of every event (x/y, pressure, event time), converts ms→ns **exactly once at the input boundary** (OW-8), feeds the batch **synchronously** into `StrokeBuilder` (no worker, no intermediate bitmap — the hardware-accelerated View canvas is the only render target, no double buffering), and invalidates only the dirty region (previous ∪ current stroke bbox, +2 px antialias margin).
- Pen API for the T13 sheet: `setPen(baseWidthPx, colorArgb)` + `activatePen()`/`deactivatePen()` (`SurfaceLayer` implemented, T5 can wire the sig-field tap); per-stroke diagnostics (`StrokeInputStats`: sample count incl. history, pressure range, rebuild cost, commit cost) exposed as D-N1 evidence.
- Commit (OW-9): `InkSurfaceTransform` is the **one** view-px→PDF-user-space mapping (uniform scale + offset, identity until T3's page fit); committed `InkStroke` carries user-space points+widths, `baseWidth` (user space), `page` (0 until T3), ARGB colour. Committed view-space geometries are kept for redraw — drawing never re-transforms.
- Composite builds consume `core` + `ink` without layout changes (hoist note for Lane F / OW-3 untouched); ink Kotlin bumped to project-wide 2.3.21 (metadata compat; 23/23 tests green); one additive accessor `StrokeBuilder.centreline()` (behaviour-identical; contract-shaped per-point widths) — no ink math redesigned.
- **Emulator draw test green (2/2, one invocation, 23:18 UTC)**: synthetic stroke (slow ~400 px/s + fast ~8300 px/s) dispatched through the real `View.dispatchTouchEvent` path; committed contract data verified (endpoints = viewToUser(touch-down/lift-off) under transform scale 0.5 / offset (10,20); width ratio slow/fast 2.49 in user units; colour/baseWidth/page carried; 44 samples incl. all MOVEs consumed); rendered pixels verified by in-process software capture (slow zone 4020 pen-colour px > fast zone 1914, control zone 0).
- **Frame pacing (D-N1, on-device counterpart of the T4a JVM benchmark): 240 vsync-driven frames, mean 16.67 ms, p50=p90=p95=p99=16.67 ms, max 16.67 ms, 0 frames >16.9 ms, 0 >33 ms** — full 60 Hz lock with the ink path active on the same view.
- Environment findings (not app defects, evidence in logcat/SESSION_LOG): API-37 emulator goldfish gralloc readback crashes `system_server` at TaskSnapshot persist; T13a's opaque-bars + software-capture guidance eliminated it (final run clean). Another lane's AVD shares this host's adb — always pin `ANDROID_SERIAL`.

## Numbers (green run 2026-11-29 23:18 UTC, AVD t4b_ink_a37, API 37.0, x86_64, 4 GB, swiftshader)

| metric | value | witness |
|---|---|---|
| Frame pacing, 240 frames | mean 16.67 ms; p50/p90/p95/p99/max 16.67 ms; 0 >16.9 ms; 0 >33 ms | Choreographer `frameTimeNanos`, `aFramePacing_synthetic60HzSequence` (also mirrored to app files dir) |
| Steady-state pipeline rebuild (42 MOVE events, synchronous) | mean 190.5 µs; max 406.6 µs; commit pass 252.6 µs | `StrokeInputStats` (JVM benchmark comparison: 23 µs/100-sample burst — emulator overhead ≈ 8×, still 2.4 % of a 16.7 ms frame) |
| First-touch JIT warmup (excluded from steady state, logged) | first stroke rebuild max 2.4–13.3 ms incl. class-load/JIT; settles after 1–3 strokes | `warmupStroke` logcat |
| Velocity sensitivity on device | slow mean 9.756 vs fast 3.917 user-space width (base 8.00), ratio 2.49 | committed `InkStroke.points` widths |
| Rendered pixels (software capture) | slow zone 4020 px vs fast 1914 px (1.96× for 2.49× widths — antialias core loss), control zone 0 | `bDrawSyntheticStroke_...` |
| Boot (R15) | warm boot 70–72 s (gate 120 s); first-ever cold boot 168 s (data-partition creation, gate exceeded, logged); 2 GB boot under host contention 297 s | boot timestamps in step log |
| Guest RAM | 4006 MB total, ≥1.9 GB free during tests | `/proc/meminfo` |

## Test/verification record

- `./gradlew connectedDebugAndroidTest` (single heavy build in this tree, first full compile 3m30s): **BUILD SUCCESSFUL, 2/2 PASSED** — `aFramePacing_synthetic60HzSequence` 5.06 s, `bDrawSyntheticStroke_rendersPixels_andCommitsContractStroke` 1.20 s; XML `app/build/outputs/androidTest-results/connected/debug/` (23:18:51), no `system-err`.
- ink core re-verified after the additive accessor + toolchain pin: `gradle test` in `ink/` → **23/23 PASSED** (1m53s, Gradle 8.10.2, Kotlin 2.3.21).
- Earlier environment-defect runs (documented, superseded by the clean 23:18 run): draw test also passed in connected XML at 23:11/23:12 and solo `am instrument` "OK (1 test)" 23:13; frame test passed solo "OK (1 test)" 23:11 and in connected XML 23:13.
- No INTERNET permission added; merged manifest unchanged in permissions (no new manifest entries in the app variant — the test host activity lives in the debug variant only).

## Notes for RV-C

1. `ink/StrokeBuilder.centreline()` is an **additive, behaviour-identical** accessor (extracts the existing sanitize→filter→profile→smooth phase; `build()` delegates to it; 23/23 tests unchanged-green). Rationale: the contract's `StrokePoint.width` is per-point; the only alternatives were duplicating the derivation in the surface (second pipeline — worse) or parsing the polygon layout (undocumented coupling — worse). If RV-C rules it out of scope, the fallback is polygon reconstruction in the surface; no ink math was redesigned either way.
2. `ink/build.gradle.kts` Kotlin pin 2.0.21→2.3.21: forced by Kotlin metadata compatibility in the composite build (app compiler 2.3.21 cannot read 2.0.21-produced metadata). Toolchain change only; standalone `gradle test`/`run` in `ink/` still work (verified).
3. Single-point (stationary tap) strokes commit a 1-point `InkStroke` (contract KDoc says "at least two for a visible stroke" — a rendered dot is visible; flagging the wording for the next contract touch).
4. Emulator environment defects (goldfish gralloc / RegionSampling) are documented with crash traces; final suite run is clean; per T13a's warning the test host avoids window readback and edge-to-edge.
