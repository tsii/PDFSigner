# T3R — Tiled document surface (fake page provider)

**Task:** T3R — tiled surface against a FAKE page provider (wallclock-authorized race vs T3)
**Branch:** `lane/t3r-fake-surface` · **Commit:** "T3R: fake-provider surface"
**Scope:** fake TileSource (≥8 pages, known geometry, deterministic tiles) + real tiled surface (pan/zoom/fling, LRU tile cache, ONE transform matrix, multi-page layout, hit-testing) + page-jump API + witnesses. No PDF engine, no ink integration (T2R/T4b own those).

## Step log

| Attempt | UTC | Step |
|---|---|---|
| T3R-a1 | 2026-11-29T22:41:35Z | Kickoff: write step log, then background reading (core contract, T1 surface, duty ledger D-F1-multipage, OW-4/OW-9). |
| T3R-a2 | 2026-11-29T22:45Z | Background reading done: TileSource (async software-ARGB), Geometry (user space 1/72", bottom-left, y-up), DocState, T1 placeholder View, D-F1-multipage, OW-4 (one view subtree), OW-9 (single transform matrix), OW-13 (non-zero MediaBox). Environment: root build = :app only; core contract merged as standalone harness under core/core; API-37 AVDs exist (busy by other lanes); Robolectric 4.17 to be resolved via Gradle coordinates only (no cache scans — harness rule 14). |
| T3R-a3 | 2026-11-29T22:47Z | Design fixed: (1) wire :core into root build via `include(":core")` + projectDir=core/core (core/ contents untouched — T0b hoist happens at merge; minimizes T2R conflict surface); (2) pure-Kotlin surface math (PageLayout, SurfaceTransform, TileGrid, TileCache, FakeTileSource) — no android.graphics in logic, JVM-unit-testable; (3) DocumentSurface keeps ONE canvas Matrix derived from SurfaceTransform (OW-9: no second conversion path; OW-4: one view subtree); (4) Robolectric UI witness for fling/jump, emulator fallback if resolution fails. |
| T3R-a4 | 2026-11-29T23:05Z | Implementation written: build wiring; PageLayout (vertical contiguous, 16pt gap, doc-space bands); SurfaceTransform (px/pt zoom, zoomAt focus anchoring, scroll clamps, jump targets, hit-testing); TileGrid (256pt grid, zoom ladder 1/2/4/8); TileCache (generic bounded LRU); FakeTileSource (10 pages, non-zero MediaBox origins on pages 8/9, deterministic 5×7-font page glyphs + per-tile markers, async single daemon thread); DocumentSurface (OverScroller fling in doc-pt units, single docToScreen matrix, page-jump API + onPageChanged hook); DocumentRoute page indicator; 5 JVM test classes + Robolectric UI witness. Intended step: Gradle build + tests. |
| T3R-a5 | 2026-11-29T23:12Z | Build iterations: (1) kotlin-jvm plugin "unknown version on classpath" → pinned via root alias(apply false), core/ untouched; (2) `drawBitmap(int[])` has no dst-rect overload → generic `TileCache<T>`; surface caches Bitmaps (pixel bytes counted once), fake provider got its contract-KDoc LRU (32 MiB); (3) **PdfRect ctor order is (left, bottom, top, right)** — fixture literals were transposed → fixed (T2R/T3 heads-up: mediabox literals must follow this order); (4) zoom semantics corrected: px/pt band 0.5–24 (100% ≈ 5.83 px/pt on 420dpi), not 72-based; (5) GestureDetector signs: onScroll reports content distance (negated finger delta), onFling reports finger velocity → both negate when converting to scroll-space (verified by in-sandbox diagnostic); (6) backgroundPaint colour only set on config change → init bug fixed; (7) Robolectric: sdk 36 sandbox needs Java 21 → sdk=34; minSdk-37 manifest unparseable with resources → `isIncludeAndroidResources=false` (View tests need no app resources); (8) **Robolectric native-graphics limitation FOUND: scaled drawBitmap (src=null/dst-rect, matrix, rect-src — 5 variants probed) is a NO-OP in this sandbox**; only 1:1 draws rasterize → tile rasterization witness moved to the emulator, structural draw assertions stay on JVM. RESULT: `:app:assembleDebug :app:testDebugUnitTest` GREEN — **41/41 tests**. |
| T3R-a6 | 2026-11-29T23:13Z | Emulator witness: created own AVD `t3r_surface_a37` (system-images;android-37.0;default;x86_64, 1080×2400@420) — emulator discipline: one AVD, headless, **boot 56s** (<120s cap). Guest `screencap`/`screenrecord` crash with `Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma` (API-37.2 image + emulator 37.2.12; emulator 37.3.10 exists — NOT updated, shared host with two busy AVDs of other lanes) → used host-side `adb emu screenrecord` instead. Installed APK, launched app. |
| T3R-a7 | 2026-11-29T23:18Z | **Fling witness green on device**: uiautomator shows indicator "Page 2 of 10" → fast upward swipe → **"Page 8 of 10"** → downward swipe → **"Page 2 of 10"** (hook fires end-to-end through Compose). Rasterization verified programmatically from recorded frames (Python PNG defilter): frame 1 = **683 distinct sampled colors**, bluish header-band pixels (1248), dark digit pixels (1127), top colours = FakeTileSource palette (paper tint 250/249/244, background 237/237/237, white pages) — tiles really render, per-page distinguishable. Frames + webm pinned: `artifacts/t3r/` (sha256 in SHA256SUMS). Emulator killed, AVD deleted. Evidence recorded; report + commit next. |

## Summary (≤25 lines)

1. Fake provider `FakeTileSource` (app, no engine anywhere): 10 pages, MediaBoxes incl. A4/Letter, portrait/landscape, **non-zero origins on pages 8–9 (OW-13)**; deterministic pure-Kotlin ARGB synthesis — per-page tint + header band, large 5×7-font page-number glyph across tiles (stitching witness), 64pt user-space grid, per-tile corner marker; async via single daemon thread, cancel→null, onReady exactly once; own bounded LRU (contract KDoc).
2. Surface `DocumentSurface` = ONE View subtree (OW-4): pan/zoom/fling (`GestureDetector`/`ScaleGestureDetector`/`OverScroller` in doc-point units), multi-page vertical contiguous layout (16pt gap), hit-testing in page coordinates.
3. **OW-9 honored:** `SurfaceTransform` is the sole owner of user-space↔screen conversion; the View's single `docToScreen` canvas Matrix is derived from its (scale, scrollX, scrollY) — no second coordinate path (ink lane commits via it in T4b).
4. Page-jump API (extends plan-T3): `scrollToPage(n, smooth)` — top-aligns tall pages, **centres short ones** (else the viewport-centre page rule misreports the next page); `onPageChanged(page, count)` consumer hook wired to the Compose "Page x of y" indicator.
5. Tile pipeline: 256pt grid, zoom ladder 1/2/4/8 (cache-effective pinch), placeholders for in-flight tiles, stale-zoom deliveries dropped.
6. Build wiring: `include(":core")` → projectDir `core/core` (core/ untouched; T0b hoist stays a merge step); kotlin-jvm plugin pinned on the root classpath (required for the standalone :core script to join the build unchanged).
7. **All 41 unit/Robolectric tests green** (`:app:assembleDebug :app:testDebugUnitTest`), plus emulator fling/rasterization witness (step T3R-a7).
8. Known sandbox limitations recorded: Robolectric scaled-drawBitmap no-op; guest screencap assertion on API-37.2 image — both worked around, neither affects device behaviour (`drawBitmap` scaled is standard API).
9. Status: done_when met pending RV-C review of the pinned SHA.

## Tile-cache bound (recorded per task)

- **Surface cache: 64 MiB** (`TileCache.DEFAULT_MAX_BYTES`), cost = `Bitmap.byteCount` — one Bitmap per tile, pixel bytes counted once (no duplicate argb copy).
- Rationale: ladder density 2 (512² px = 1 MiB/tile) ⇒ ~64 tiles ≈ 5+ full A4 pages cached for fluid page turning; density 8 (2048² px = 16 MiB/tile) ⇒ a 400%-zoom viewport fits — bounded worst case ≈ one screenful of max-density tiles + surrounding pages.
- **Fake provider internal LRU: 32 MiB** (contract KDoc: "implementations maintain a bounded LRU tile cache" — N2).
- Eviction: LRU on `LinkedHashMap(accessOrder=true)`, byte-exact accounting (`TileCacheTest`), items larger than the whole bound refused.

## Witnesses (what was run)

| Witness | Where | Result |
|---|---|---|
| Transform round-trips user↔screen (fit/pan/zoom/deep-pan states; non-zero MediaBox pages 8/9; gap hit-test→null; zoomAt focus preservation; scroll clamps incl. horizontal centring) | JVM unit `SurfaceTransformTest` (10) | GREEN |
| Page-jump math on the ≥5-page fixture (10 pages): monotonic targets, jump→current-page for all 10, short-page centring, top/bottom clamps, band/gap arithmetic | JVM unit `PageJumpMathTest` (7) | GREEN |
| Tile grid: MediaBox clipping (zero + non-zero origins), 3×4 A4 coverage, partial-viewport intersection, ladder snapping, density→pixels | JVM unit `TileGridTest` (6) | GREEN |
| LRU: eviction order + recency refresh, byte-exact accounting, replace without double count, oversize refusal, clear | JVM unit `TileCacheTest` (5) | GREEN |
| Fake provider: ≥8 pages, determinism (byte-identical re-render), async exactly-once, cancel→null, out-of-range→null, per-page/per-tile distinguishability, grid-math-conform dims | JVM unit `FakeTileSourceTest` (8) | GREEN |
| UI-level fling/jump/pan (Robolectric, sdk=34, resources off): immediate jump lands + hook fires (5,10); pan moves scroll; fast swipe → fling animation travels beyond pan; smooth jump animates to target page 7; tiles arrive into LRU + structural draw | Robolectric `DocumentSurfaceUiTest` (5) | GREEN |
| On-device fling + rasterization (own AVD, boot 56s, killed after): "Page 2" → swipe → "Page 8" → swipe back → "Page 2"; frames show 683 distinct colors, header bands, digits, per-page tints | Emulator + `adb emu screenrecord`, frames in `artifacts/t3r/` | GREEN |

**Pinned evidence (sha256 in `artifacts/t3r/SHA256SUMS`, dir git-ignored):** frame_01/02/03.png, fling_witness.webm.
