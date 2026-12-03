# FR-15 — tile-pipeline fix (L1 implementation lane)

**Branch:** `fr15-zoomfix` (base `46b385f`), commits `143ee8e..d8d6453` (one commit per fix item,
explicit paths, no `git add -A`).
**Authority:** `reports/FR15_DIAG_COMPARISON.md` (binding consolidated plan §4/§5), background
`reports/FR15_DIAG.md`, `reports/FR15_DIAG_DSPRO.md`, `reports/CLIENT_FR15_EVIDENCE.md`; log-line
contract `reports/FR15_E2E_PLAN.md` (`/home/dev/PDFSigner/reports/FR15_E2E_PLAN.md`).
**Scope kept:** tile pipeline only — `DocumentSurface.kt` (tile request/deliver/retry/self-heal),
`real/PdfRendererTileSource.kt`, `surface/TileGrid.kt`, `surface/TileCache.kt`, `surface/Fr15TileLog.kt`
(new) + their tests. No UI chrome, no AppGraph wiring, no zoom ceilings (untouched:
`SurfaceTransform.MAX_SCALE = 24`, ladder still `1/2/4/8` — L2 owns ceilings).

---

## POST-MERGE ADDENDUM — root cause of the E2E pre-merge RED + three fixes
(ruling exec-b2c3c456, commits `0559ce7`, `85b9643`, `c3ce954`)

The E2E pre-merge run was RED although every unit gate was green. The client-ordered Kimi
expert ruling (booked in `docs/ADVISORY_LOG.md`, main checkout) + the DeepSeek review established
the root cause — a **pre-existing viewport bug that the FR-15 segmentation exposed**:

> `DocumentSurface.kt:607-608` and `1075-1076` compute `vTop = dr.bottom - visBottom` — this
> misuses a PDF-user-space bottom as a top-relative offset, producing a wrong `userVis` on BOTH
> the request and draw path (that is why `cachedVisible == visible` with valid bitmaps while the
> screen shows the wrong region white).

Because request and draw shared the SAME wrong `userVis`, every key-equality witness stayed
green while the screen showed the wrong region: for a page only PARTIALLY visible
(scrolled/pinched) the tiles covered the wrong user-space band, and the on-screen band no tile
enumerated showed the white page sheet (or placeholder) — with a fully healthy audit line.

- **Fix 1 (root cause):** corrected in BOTH places — `vTop = (visTop - dr.top).coerceIn(0f, dr.h)`,
  `vBottom = (visBottom - dr.top).coerceIn(0f, dr.h)`, keeping `bottom = mb.top - vBottom`,
  `top = mb.top - vTop` — and extracted into ONE shared `internal visibleUserRect(t, page)`
  helper (`DocumentSurface.kt:1091`) so request and draw can never diverge again. TileGrid,
  matrix math and blank handling untouched, per the ruling.
- **Fix 2 (review P1, fix-3 fallback):** the density-4 fallback reused the 128-pt `tileX/tileY`
  indices in the 256-pt zoom-4 grid → wrong (or degenerate) cell. The fallback request is now the
  density-4 cell that COVERS the original rect (`coveringFallbackRequest`), and the delivered
  covering cell is CROPPED to the original rect (`cropToOriginalRect` — the request-based-contract
  equivalent of fix 2's explicit-rect render inside the provider) before caching under the
  requested key.
- **Fix 3 (T9 canary):** the first cut constructed ONE MediaBox for the FIVE-page fw4 renderer
  (the source constructor rejects that) and sampled one cell — corrected to per-page MediaBoxes
  from the production PdfBox engine and three mid-page cells sampled per page.

**Ruling witnesses (key-equality alone is insufficient):**
- **A (coverage/geometry):** non-centred, non-zero scroll with pages 0 AND 1 partially visible
  (two 600×400 pt pages, 300×400 px viewport, real 2× pinch + pan): `visibleUserRect` must equal
  `PageLayout.docToUser` of the actual viewport∩page bounds, per page.
- **B (coverage):** every sampled point of the TRUE visible intersection (including the exact
  bottom/right edges) belongs to an enumerated tile whose `docRectOf` destination contains it.
- **B (pixel):** the scrolled, partially visible pages are fully painted by served tiles — no
  white sheet, no placeholder anywhere in the visible page intersection (the E2E RED mode,
  pixel-level).
- **Fix-2 witness:** the failed cell (0,3,0,8f) (user x ∈ [384,500]) falls back to the COVERING
  cell (0,1,0,4f), never the index-reused (0,3,0,4f) (empty rect), and the cropped tile is drawn
  as content in the failed cell's screen band.

All existing witnesses stayed green without conscious updates for fix 1; the fix-2/fix-3 changes
are additive. Gates re-run offline, one at a time, all green: `:app:testDebugUnitTest`,
`:app:frHarnessTest` (forced rerun), `:ui:testDebugUnitTest` (35 tests), `:forms:test` (64),
`:export:test` (22), `:session:test` (43), `:app:assembleDebug`; `:app:assembleDebugAndroidTest`
green for the corrected canary (compiled, not executed — the emulator run is the E2E
step, see Honest limitations). The orchestrator re-runs the identical A/B E2E protocol on this
branch.

### P2 repair (delta review `reports/reviews/FR15_L1_DELTA_REVIEW.md`, commits `a369e93`, `1f96c5e`)

The L1 delta review (PASS_WITH_CHANGES) set two merge conditions; both are implemented:

- **P2-a (honest units + sweep samples):** the "103.8 MiB" figure was 103.8 decimal MB =
  **99.0 MiB** (and "4.19 MiB" was 4.19 MB = 4.00 MiB per tile) — `TileCache` KDoc, this report's
  fix-4 paragraph and the sweep-test KDoc now state binary MiB. The T1 sweep's 0.25 steps landed
  exactly ON the ladder snap boundaries (4.0 → zoom 4, 4.25 → zoom 8) and so never sampled the
  open band (4.0, 4.25), whose 7th sliver row is the TRUE worst case; the sweep now samples
  4.01/8.01 and **measures the corrected worst-case figure: 99.0 MiB** (asserted ≥ 99 MiB),
  against 96.0 MiB measured by the on-boundary steps alone. The 128 MiB bound conclusion is
  unchanged.
- **P2-b (crop witness):** `cropToOriginalRect`'s new y-flip/fraction math is now pinned by two
  JVM witnesses in `Fr15SurfaceWitnessTest` (a position-encoded 64-pt pattern makes a
  flipped/shifted crop distinguishable): a unit witness (exact 512² src rect + orientation of
  the cropped bitmap) and an end-to-end witness (failed density-8 cell → covering 256-pt cell
  requested once, the failed cell's screen band carries the ORIGINAL rect's pattern colours).
  Mutation-checked: a classic y-flip in `fy0` turns both RED.
- **P3s riding along (a, b, c, d):** witness-A guard tightened to `scrollY != 0` (the defect's
  own axis), the canary gate wording states "compiled, not executed", T5's KDoc notes it cannot
  see fallback-RECT errors (the multi-cell/P2b witnesses own that), and
  `coveringFallbackRequest` derives its grid edge from `TileGrid.tilePt(FALLBACK_TILE_ZOOM)`
  instead of a hard-coded 256. P3-e/f/g (roundToInt in the crop, explicit MediaBox parameter,
  checked-counters in witness B) remain open as optional follow-ups.

---

## Fix 1 — `FR15TileRender` / `FR15TileAudit` diagnostic log lines (E2E contract)

- **Where:** new `app/src/main/java/de/ii/pdfsigner/ui/document/surface/Fr15TileLog.kt` (pure
  formatters + `Log.i` emitters, both tags defined once); surface wiring in
  `DocumentSurface.kt:205-224` (`emitTileAudit`, called from `recheckSettledTiles` at settle and from
  the watchdog on every tick with missing tiles, deduplicated per identical snapshot,
  `DocumentSurface.kt:152`); provider wiring in `PdfRendererTileSource.kt:217-260` (one line per
  actual render, never per LRU hit).
- **Format (binding, T8-pinned):**
  - `FR15TileRender: tile=<page>:<tileX>:<tileY> zoom=<zoom> px=<w>x<h>
    outcome={ok|blank|exception:<class>|dims} ms=<renderMs> queueDepth=<n>` — the executor is now a
    raw `ThreadPoolExecutor` so `queueDepth` is observable (`PdfRendererTileSource.kt:74-80`).
  - `FR15TileAudit: gen=<g> zoom=<z> scale=<s> visible=<n> cachedVisible=<n> pending=<n>
    healRounds=<r> cacheBytes=<b>`.
- **Why these fields:** E2E Phase 0/R/V parse exactly these (settle detection via `pending=0`,
  band calibration via `visible`, defect discrimination `cachedVisible < visible`,
  `healRounds`, `cacheBytes`, per-tile-key render counting, `outcome=blank` → H5,
  `outcome=exception:<class>` → H1/H-C, `queueDepth` → H-B, render lines stopping → H-C).
- **Tests:** `Fr15TileLogTest` (field order/vocabulary), `Fr15ProviderWitnessTest` T8 trio
  (ok line per render, LRU silence, dims), `Fr15SurfaceWitnessTest` T8 pair (missing-tile watchdog
  snapshots; healthy settle with `pending=0`).

## Fix 2 — Throwable-safe render task + content-verified blank detection (H-C, H5)

- **Where:** `PdfRendererTileSource.kt` — whole task body wrapped in `catch (Throwable)`
  (`renderSlot`, lines 138-199: log `outcome=exception:<class>`, deliver null, thread survives);
  blank detection `renderOrNull` lines 233-254 + `verifyBlankAtFallbackDensity` lines 262-291;
  constants `BLANK_DETECT_MIN_ZOOM = 8`, `FALLBACK_RENDER_ZOOM = 4` (companion).
- **Mechanics:** an all-white density-8 render (bitmap primed `0xFFFFFFFF`, untouched = H5's
  blank-success) is suspected blank ONLY at density ≥ 8; the SAME user-space rect is rendered once
  at density 4. Content there ⇒ the density-8 render failed ⇒ the density-4 tile is delivered and
  cached under the REQUESTED key (draw path upscales ≤2×); still blank ⇒ genuinely blank ⇒ cached
  and delivered as a normal tile — no retry loop, and legitimately white margin tiles are preserved
  (the comparison report's exact recommendation — naive all-white⇒null would have broken them).
- **Tests:** T3 (injected `OutOfMemoryError`: null delivered, exception class logged, thread still
  renders afterwards), T4 (both classification branches + the log contract
  `blank@8 → ok@4` / `blank@8 → blank@4`).

## Fix 3 — one-step density fallback 8→4 on failed top-ladder delivery (surface)

- **Where:** `DocumentSurface.kt:112-113` (`fallbackAttempted`, cleared on every generation bump),
  deliver null-branch lines 1120-1144 (fallback replaces the immediate same-zoom retry),
  `deliverFallback` lines 1155-1194 (served fallback cached under the REQUESTED zoom-8 key;
  failed fallback drops into the standard bounded retry), shared `scheduleTileRetry` lines 1205-1231.
- **Mechanics:** a null delivery for a visible density-8 tile re-requests the same cell ONCE per
  viewport generation at density 4 (`FALLBACK_TILE_ZOOM = 4f`) and caches the result under the
  zoom-8 key (upscaled redraw via the unchanged draw path). One step, then stop — no 8→4→2→1 chain,
  no same-zoom loop. Blank deliveries are NOT re-requested: fix 2 already resolves them provider-side
  (the surface cannot legitimately content-check a white tile).
- **Tests:** T5 pair (fallback exactly once, drawn upscaled — pixel-verified; fallback-fails-too
  stays inside the bounded zoom-8 budget and goes quiet).

## Fix 4 — 128-pt cells at density 8 + surface cache bound (H-A)

- **Where:** `TileGrid.kt:22-38` (`DENSE_TILE_PT = 128`, `DENSE_TILE_ZOOM = 8`, `tilePt(zoom)` —
  the SINGLE geometry owner; `userRect`/`visibleTiles` derive everything from it, so request keys,
  draw keys and provider renders can never disagree), `TileCache.kt:80-92`
  (`DEFAULT_MAX_BYTES = 128 MiB`).
- **Sizes:** density-8 cell = 128 pt × 8 = **1024² px = 4 MiB** (was 2048² px = 16.0 MiB, 16.78 MB decimal); per-render
  transient ≈ 12 MiB instead of ≈ 48 MiB (starves H-C/H1). Provider LRU unchanged at 32 MiB (now
  8 tiles — the comparison report explicitly drops raising it as redundant).
- **⚠ Deviation from the instructed 96 MiB (documented, machine-checked):** the consolidated
  plan's stated 96 MiB bound is refuted by its own T1 sweep arithmetic. A tile costs its FULL
  page-clipped size even when only a sliver is visible (the H-A overhang): the worst-case visible
  demand of the largest E2E viewport (1236×2748, scale in the open (4.0, 4.25) snap band, fw4 page)
  is 4 full 128-pt columns × 7 rows ≈ **99.0 MiB > 96** (the earlier "103.8 MiB" figure was
  103.8 decimal MB = 99.0 MiB) — at 96 MiB the demand invariant would still be violated in the band
  and the defect would persist. **128 MiB** is the smallest round bound satisfying
  `Σ costBytes(visible) ≤ bound` for all three E2E viewports at every scale (worst 99.0 MiB — the
  sweep now samples just above the 4.0/8.0 snap boundaries and measures exactly that; its
  on-boundary 0.25 steps saw only 96.0 MiB). The `TileCache.DEFAULT_MAX_BYTES` KDoc carries this
  arithmetic; the E2E plan's V1.3 "cacheBytes ≤ 96 MiB" criterion must be read as "≤ the shipped
  bound" — **flagged for the E2E owner**, not silently changed in the plan.
- **Tests:** T1 `Fr15DemandSweepTest` (worst-alignment brute-force over scales 0.5→24 × the three
  E2E viewports, single-page TileGrid model), dense-grid geometry pin (≤1024² px, ~4 MiB),
  T2 Robolectric eviction-recovery (below), provider LRU witness updated to the 4.2 MiB cell.

## Fix 5 — cancel superseded requests + provider in-flight dedupe (H-B)

- **Where (surface):** `DocumentSurface.kt:1094-1097` (`cancelPendingRequests`), called on every
  generation bump (`requestVisibleTiles`, line 1055), on the round-3 stuck-heal's batch drop
  (line 176 — a bare `pending.clear()` there left the old requests outstanding at the source, which
  the T6 storm witness caught), and on attach/detach/detach-from-window (lines 408/432/455).
  `lastDeliveryAt` stamping moved BEFORE the generation guard (`deliver`, lines 1107-1111, and
  `deliverFallback`) — any delivery counts as pipeline progress, so superseded deliveries no longer
  starve the stuck heuristic into misfiring on a healthy-but-backlogged batch.
- **Where (provider):** `PdfRendererTileSource.kt:82-199` — `InFlight` slot map: the first request
  for a key enqueues the render; concurrent duplicates ATTACH (queue depth bounded by distinct
  keys). Cancellation is **epoch-based per slot**: `cancel` bumps the epoch; callbacks registered
  before the bump deliver null (the contract's cancelled case), post-bump attachers are NEW logical
  requests and receive the tile (also contract-legal — and necessary so storms don't spuriously
  trigger the fix-3 fallback), and a slot whose every request was cancelled before its render
  starts is dropped from the queue without rendering.
- **Semantics change (documented):** the old `cancelled`-SET poisoned the NEXT request for the same
  key when the cancel landed with nothing in flight. The epoch semantics cancel IN-FLIGHT requests
  only. `PdfRendererTileSourceTest.cancel before render...` was consciously rewritten to pin the
  new semantics with the reason in the test.
- **Tests:** T6 (Robolectric ~120-onScale pinch storm: zero uncancelled duplicate in-flight per key,
  cancel invoked on supersede, quiet cache-backed settle) + provider trio (one render for five
  concurrent requests, mid-render cancel nulls only the cancelled request, fully-cancelled slot
  renders nothing).

## Fix 6 — null-exhausted heal gap (DSPRO H1)

- **Where:** `DocumentSurface.kt:158-171` — ONE condition added to the settled watchdog: it also
  heals when `pending` is EMPTY but a visible tile is missing with `retryCounts >= MAX_TILE_RETRIES`
  (pre-fix: the normal request path skipped it, the settled recheck is a one-shot latch, and null
  deliveries remove it from `pending` — the heal was unreachable; the tile stayed a placeholder
  until an external gesture). Same `MAX_HEAL_ROUNDS` bound, no budget reset (minimal, §4.6).
- **Tests:** T7 (source serving only from request #10 — beyond the pre-fix pipeline's permanent
  silence — is recovered by a heal round, cached, `healRounds ≥ 2` in the audit lines, then quiet).
  `SurfaceTileRetryTest.permanentFailureStopsAtBound` consciously updated (bounded envelope
  10 → 18, reason documented in the test: each heal round costs one heal re-request plus one
  one-shot recheck re-request; the binding property — bounded, then silence — unchanged).

---

## Witness matrix — pre-fix FAIL → post-fix PASS

Pre-fix evidence: throwaway worktree at base `46b385f` (`fr15-prefix-verify`, deleted after the
run) with the FR-15 witness classes copied in (the T1 sweep adapted to the base API — inline cost
model, 256-pt geometry, 64 MiB bound; T2 instrumented). Observed on the base:

| # | Witness (test class) | Pre-fix @ 46b385f | Post-fix (this branch) |
|---|---|---|---|
| T1 | Demand sweep `Fr15DemandSweepTest` | **DEFECT PRESENT**: 240 violating (viewport, scale) samples; worst demand ≈ 118 MiB ≫ 64 MiB in the 4.25–6.5 band | PASS: worst ≈ 96 MiB ≤ 128 MiB at every scale/viewport/alignment |
| T2 | Eviction recovery at the band (`Fr15SurfaceWitnessTest`, pinch 2.02→4.86) | **FAIL**: zoom=8.0, scale 4.86, `cached=0` of visible at quiescence — every visible tile evicted | PASS: 0 placeholder pixels at quiescence, real ink on screen |
| T3 | OOM thread survival (`Fr15ProviderWitnessTest`) | **FAIL**: `delivery must happen` — render thread dead, first request hung forever | PASS: null + `exception:java.lang.OutOfMemoryError` logged, thread renders on |
| T4 | Blank classification (both branches) | **FAIL**: blank tile delivered as ok at 2048² px, no detection, no recovery | PASS: blank@8→ok@4 recovered under requested key (512² px); blank@8→blank@4 cached as genuine, no retry loop |
| T5 | Density fallback 8→4 | **FAIL**: zoom-4 request count 0 — no fallback existed | PASS: zoom-8 requested exactly once, zoom-4 exactly once, drawn upscaled; failing fallback bounded and quiet |
| T6 | Pinch-storm backpressure | **FAIL**: uncancelled duplicate in-flight per key + `cancel` never invoked (no caller existed) | PASS: 0 violations, cancel invoked on supersede, quiet settle |
| T7 | Null-exhausted heal | **FAIL**: source served at #10, pipeline stopped at #9 — heal unreachable with empty `pending` | PASS: served at #10 via a heal round, cached, `healRounds ≥ 2`, then quiet |
| T8 | Log-line contract (surface + provider) | **FAIL**: no `FR15TileAudit` / `FR15TileRender` lines at all | PASS: agreed fields, one render line per render (LRU-silent), settle + watchdog snapshots |
| T9 | Native canary `fw4.pdf` p1 @ zoom 8 | n/a — ART-only (see limitations) | `Fr15NativeCanaryInstrumentedTest` (androidTest): non-white ink at density 8 |

Notes on two provider witnesses that are regression PINS, not red/green witnesses (honest scope):
`fix5 concurrent duplicate requests` passes pre-fix only vacuously (the serial provider LRU served
duplicates from cache and no logging existed to see the queue); `fix5 fully-cancelled slot` also
passes pre-fix (the old cancelled-set dropped cancelled queued work too). Their pre-fix
counter-evidence lives in T6's surface storm (duplicates + no cancels).

Existing round-1..3 witnesses: `SurfaceTileRetryTest` bound consciously updated (above);
`SurfaceSettledWatchdogTest` unchanged and green; `PdfRendererTileSourceTest` cancel-semantics
witness consciously updated (above), LRU witness updated to the 4.2 MiB cell size.

## Gates (all offline, one gradle at a time)

`:app:testDebugUnitTest` ✅ · `:app:frHarnessTest` ✅ · `:ui:testDebugUnitTest` ✅ · `:forms:test` ✅ ·
`:export:test` ✅ · `:session:test` ✅ · `:app:assembleDebug` ✅ ·
(`:app:assembleDebugAndroidTest` also green for the T9 canary; instrumented execution itself is the
client's emulator step.)

## Honest limitations

1. **The device's native failure is not emulatable.** Robolectric has no `PdfRenderer` (native-only),
   and gfxstream does not produce the device's blank-success/throwing renders at density 8. This fix
   proves the detection, fallback, heal, backpressure and thread-survival PATHS work when such a
   failure occurs (T3–T7); it cannot prove the failure occurs or vanishes on the Pixel 10 Pro XL.
   The decision instrument is the client's next logcat via `FR15TileRender`/`FR15TileAudit`
   (E2E plan "Honest boundary").
2. **T9 runs on ART only** (androidTest, outside the offline JVM gates) — Robolectric cannot host
   it; the emulator run is part of the E2E plan, not this lane.
3. **The 96 → 128 MiB bound deviation** (fix 4) is arithmetic-forced by the T1 invariant the plan
   itself demands; flagged for the E2E owner to update the V1.3 criterion. No other instructed
   constant was changed (128-pt cells, 4 MiB tiles, ladder, ceilings all exactly as ordered).
4. **T1 is a single-page model** (TileGrid is per-page; the surface cache is shared across pages).
   A neighbouring page contributes at most one partial row more — inside the bound's headroom
   (worst 99 of 128 MiB).
5. **The pinch-storm/fallback interplay** was tuned so post-cancel attachers receive tiles (epoch
   delivery) instead of nulls — otherwise storms would have spuriously triggered the density-4
   fallback (blurry tiles cached under zoom-8 keys). This is a deliberate design choice inside
   fix 5's "attach to the existing render" wording, not an extra mechanism.
6. **Heal costs 2 requests per round** (heal re-request + one-shot settled recheck) — bounded by
   `MAX_HEAL_ROUNDS`; the retry-bound envelope moved 10 → 18 for a permanently failing source.
