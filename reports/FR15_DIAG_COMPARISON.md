# FR-15 comparison — first opinion (FR15_DIAG) vs. second opinion (FR15_DIAG_DSPRO), consolidated plan

**Seat:** FR-15 diagnostic research seat (first opinion), client-ordered comparison step, 2026-12-03.
**Read-only.** Both input reports re-verified against the current worktree (commit context of APK
`de2b4342…` = `53ce895`); every load-bearing claim below was re-checked in the code, not taken
from either report on trust.

**Inputs:** `reports/FR15_DIAG.md` (this seat), `reports/FR15_DIAG_DSPRO.md` (DSPRO second opinion),
`reports/CLIENT_FR15_EVIDENCE.md`, code files of the tile pipeline.

---

## 1. Agreement (verified in both reports, re-confirmed here)

- **Refuted identically in both:** tile bitmap dimension limits (max tile = 256 pt × 8 = 2048² px
  = 16 MiB, far below any Pixel-class limit; `TileGrid.kt:21,28,32`, `tilePx :45-52`) and
  request/draw zoom-snap key mismatch (request `DocumentSurface.kt:996` and draw `:531` both call
  `TileGrid.snapZoom(t.scale)` on the same transform; ladder floats make `TileRequest` data-class
  equality exact; staleness check uses the same snap at `:1037`). Both reports refute on the same
  evidence; both stand.
- **Shared geometry:** density ladder caps at 8 while the pinch ceiling is 24
  (`SurfaceTransform.kt:189`) → deep zoom draws 3×-upscaled density-8 tiles (blurry, never white).
- **Shared structural insight:** the round-3 hardening (retries, stuck-pending heal) is entirely
  **null-delivery-oriented** and therefore blind to two things — a *non-null white tile* (DSPRO H5)
  and an *invariant that no delivery can satisfy* (this seat's H-A). Both reports independently
  conclude "that is why three rounds were insufficient".
- **Shared fix families:** a quotable diagnostic log line for the client's next report, tile
  segmentation/clamping at high density (~1024² px), and Robolectric/JVM witness tests using
  `FakeTileSource` + the settled-viewport machinery.
- **Both treat memory pressure as real but derivative**, not the primary defect.

## 2. Contradictions

### 2.1 Rank-1 mechanism: cache-demand invariant (H-A) vs. blank-but-successful render (DSPRO H5)

- **H-A (this seat):** visible density-8 demand on the client screen is 96–192 MiB (full-screen
  worst case) against a 64 MiB surface cache in the scale 4–10 band → eviction is an invariant →
  permanently missing tiles → painted as the **0xFFE8E8E8 placeholder** (`:185`, drawn `:556-560`).
- **DSPRO H5:** the native render returns *success with all-white pixels* (`eraseColor(WHITE)` at
  `real/PdfRendererTileSource.kt:138`, `page.render :139`, no content check, `getPixels :141`) →
  cached as satisfied (`deliver` `:1038-1042`) → **pure 0xFFFFFFFF**, invisible to every heal
  (`missing` check `:143` is false).
- **Who does the evidence favour?** Concession from this seat: for the *photographed* areas, DSPRO.
  The vision pass distinguished the light-gray workspace band (`0xFFEEEEEE`) from the page area and
  called the page area **blank white** — a missing tile would show E8E8E8, visually nearly identical
  to the band it did distinguish. A cached white tile predicts pure FFFFFF. Caveat kept on record:
  E8E8E8 vs FFFFFF through a vision bridge + JPEG is within noise, so this is *leaning*, not proof.
- **Image 3 discriminates against pure H-A and for DSPRO's family:** at deep zoom (≥12 px/pt) the
  visible set is exactly 4 tiles × 16,777,216 B = exactly 64 MiB — `evictToBound` evicts only `>`
  bound, so deep zoom *fits*; H-A predicts no white there, yet image 3 is the whitest. This seat
  previously explained image 3 via the render backlog (H-B); DSPRO's H5 explains it more directly
  (the single visible tile rendered blank → cached → heal-blind → permanently white). H-B remains
  real but is a latency mechanism, not a stable-white mechanism.
- **Unresolved tension inside H-A, disclosed honestly:** at exact fit (scale 1236/612 = 2.02 →
  density 4) the full-screen demand is ≈84 MiB > 64 MiB, yet client image 1 (fit) is fully rendered.
  Resolution candidates: the DocumentSurface viewport is chrome-reduced (~2000 px tall → ≈60 MiB,
  fits) and/or image 1 was taken slightly below scale 2 (density 2). The demand *arithmetic* is
  code-derived and not wrong; its inputs (exact surface height, screenshot zoom) are not known
  device-side. The invariant violation in the 4–10 band survives every viewport-height assumption
  (64–96 MiB worst case at ~2000 px, still ≥ the bound at 4.1–8).

### 2.2 This seat's "fallback density ladder not recommended" vs. DSPRO fix #2 — withdrawn

`FR15_DIAG.md` §3 argued a per-tile fallback density "would mask the invariant". That verdict was
conditional on the eviction invariant being the whole story. With a genuinely failing/blank native
renderer (DSPRO H5/H1), a density fallback is the only in-app recovery. **Withdrawn**; a simplified
one-step fallback is adopted (§4, fix 3).

### 2.3 Error in DSPRO's report (flagged, material)

DSPRO H3 states OOM inside `page.render` is "caught → null". **Wrong:** `renderOrNull` guards with
`catch (e: Exception)` (`PdfRendererTileSource.kt:104-108`) — `OutOfMemoryError` is an `Error`, it
escapes, kills the single render thread (`:61-63`), and a `newSingleThreadExecutor` whose worker
died silently accepts every later task forever → **permanent, unlogged pipeline death** (this
seat's H-C). DSPRO's fix plan does not cover it; it must stay in the consolidated plan.

### 2.4 Gap in DSPRO's report (flagged, material)

DSPRO never analyses the **visible-set demand vs. cache bound** (its H3 sums cache sizes but never
compares visible demand to the 64 MiB bound) and never notices that **`TileSource.cancel` has no
caller** — every pinch event re-enqueues the full visible set (up to 12 × 16-Mpx renders) onto the
serial thread with no cancellation (`:989` clears `pending` without cancelling provider work;
`requestTile` enqueues unconditionally `PdfRendererTileSource.kt:82-86`), and the round-3 heal
**amplifies** that backlog because stale deliveries never update `lastDeliveryAt` (`:1036` is
behind the generation guard `:1034`). Both are this seat's H-B and stay in the plan.

### 2.5 DSPRO's H1 self-heal gap — verified correct, adopted

Verified in code: the stuck-pending heal requires `pending.isNotEmpty()` (`:149`); a null delivery
removes `pending` (`:1035`); the exhausted tile is skipped in the normal request path
(`:1018` `retryCounts >= MAX_TILE_RETRIES`) and `recheckSettledTiles` is a one-shot latch
(`:1071-1075`). So a tile that nulls out its 6 retries goes permanently gray until a gesture —
this seat's H-A analysis covered the pending-stuck case but missed this one. **Adopted** (fix 6).

### 2.6 Citation hygiene

DSPRO's pipeline citations (`:1035-1042, :1043-1067, :149, :1018, :1072-1075`) match the current
file; its draw-path citations (`:465, :488-492, :495, :459, :790, :183`, `docToScreen :471-473`)
are from an older revision (actual: `pagePaint :181`, `placeholderPaint :185`, placeholder draw
`:556-560`, draw zoom `:531`, request zoom `:996`, `docToScreen :491`). Substance unaffected;
future readers should use the current numbers.

## 3. Can the two rank-1 mechanisms coexist? Yes — different layers, different zoom regimes

| Client screenshot | Best explanation | Why |
|---|---|---|
| Image 1 (fit, fine) | none triggered | density ≤ 4 renders fine; demand fits (chrome-reduced viewport) |
| Image 2 (mid zoom, upper white band, content below) | **H5 primary**, H-A/H-B contributing | large contiguous loss at the 256-pt tile granularity; pure-white reading favours a cached blank tile; H-A victims are also top-rows (LRU draw order) but predict E8E8E8 |
| Image 3 (deep zoom, whole page white, stable) | **H5 or H1-exhaustion / H-C thread death** | demand at ≥12 px/pt fits the cache exactly → H-A cannot explain it; a heal-blind white tile or a dead render thread explains stability |

The two rank-1s are **complementary, not exclusive**: DSPRO H5 is a *device-native failure mode*
(pdfium/Skia returning success without content at zoom 8) that the pipeline cannot detect; H-A is
a *surface-layer budget invariant* that no delivery can satisfy. Fixing H5 alone would leave H-A
producing gray placeholders in the 4–10 band; fixing H-A alone leaves H5 producing white tiles at
every zoom. Both must ship. H-B (backlog, latency) and H-C (thread death, permanence) are
additional device-layer mechanisms that explain the *persistence and the timing* the client
described. The arithmetic of both reports was re-verified; no numeric claim in either is wrong
(H-A's fit-view tension is an input unknown, not an error, §2.1).

## 4. Consolidated fix plan (minimal, ordered)

1. **FR15 diagnostics (both reports merged).** Provider, per render: `FR15TileRender:
   req px=%dx%d outcome={ok|blank|exception:<class>|dims} ms=%d queueDepth=%d`; surface, on settle /
   watchdog with missing tiles: `FR15TileAudit: gen zoom scale visible cachedVisible pending
   healRounds cacheBytes`. Ships with the fixes; the client's next logcat discriminates the
   residual device question (`outcome=blank` ⇒ H5; `cachedVisible < visible` with deliveries ok ⇒
   H-A; `queueDepth` large ⇒ H-B; render lines stop appearing ⇒ H-C) in one shot.
2. **Per-render resilience (this seat F3 + DSPRO #1).** Wrap the executor *task body* in
   `catch (t: Throwable)`: log class + deliver null. Blank detection must be **content-verified**,
   not naive all-white ⇒ null (a 256-pt cell fully inside a margin is legitimately white): on a
   suspected blank at density 8, render the same rect once at density 4 — content there ⇒ the
   density-8 render failed (use the density-4 result); still blank ⇒ genuinely blank, cache and
   stop retrying. This closes H5, H-C and the Exception path of H1.
3. **Per-tile one-step density fallback 8→4 on failure/blank (DSPRO #2, simplified).** Cache under
   the requested key with the rendered density recorded; the draw path already upscales ≤2× by
   design. One step, then stop — no 8→4→2→1 chain (minimal per client guidance); with fix 4 the
   fallback tile is 1024² not 2048², which is also the likelier render to succeed.
4. **Segment density-8 into 128-pt cells (≤1024², 4 MiB) + surface cache bound 64→96 MiB**
   (this seat F1 + DSPRO #3, merged). Removes the H-A invariant violation at every zoom for every
   plausible viewport height and cuts per-render transient memory ~48 → ~12 MiB (starves H-C/H1).
   Redundant afterwards, dropped: raising the provider LRU (32 MiB now holds 8 tiles) and any
   further cache-bound debate.
5. **Cancel superseded requests + in-flight dedupe (this seat F2; absent from DSPRO).** Surface
   calls `source.cancel` on every generation bump before `pending.clear()`; provider attaches
   duplicate in-flight requests to the existing render instead of enqueuing; move the
   `lastDeliveryAt` stamp so stale deliveries cannot starve the stuck heuristic. Kills H-B and the
   heal's backlog amplification.
6. **Close the null-exhausted self-heal gap (DSPRO #4, one condition).** Watchdog also heals when
   `pending` is empty but a visible tile is missing with `retryCounts >= MAX` — bounded by
   `MAX_HEAL_ROUNDS` as today.

Order = ship-worthiness: 1–2 are tiny and make every later report decisive; 3–4 are the
user-visible defect fix; 5–6 are hardening the same pipeline. All six are small, none requires
device access, and none touches UI/UX surfaces.

## 5. Consolidated witness tests

| # | Test (all emulator/JVM-runnable now) | Pins |
|---|---|---|
| T1 | JVM `TileGrid` demand sweep, scales 0.5→24 × viewports {1236×2748, 1236×2000, 1080×2340}: `Σ costBytes(visibleTiles) ≤ cache bound` — fails pre-fix-4 in the 4.1–10 band | 4 |
| T2 | Robolectric settle-at-scale-5 eviction-recovery: all tiles delivered → no missing visible tile at quiescence — fails pre-fix-4 (deterministic in-emulator repro of the client band) | 4 |
| T3 | Error-injection: stub render throwing `OutOfMemoryError` → first request delivers null, **second request still delivers** — fails pre-fix-2 (thread death) | 2 |
| T4 | Blank-classification: all-white at density 8 + content at density 4 → classified failure, density-4 tile drawn upscaled; all-white at both → cached as genuinely blank, no infinite retry | 2, 3 |
| T5 | Fallback ladder: fake source failing zoom 8 → surface re-requests zoom 4 once, draws it, no same-zoom loop | 3 |
| T6 | Pinch-storm backpressure: ~120 `onScale` events with recording fake source → per-request in-flight ≤ 1, `cancel` invoked on supersede, settled batch bounded | 5 |
| T7 | Self-heal gap: null-delivered visible tile with exhausted `retryCounts` → exactly one bounded heal round fires | 6 |
| T8 | Audit-log witness: settled density-8 viewport with one missing tile emits the `FR15TileAudit` line with the agreed fields; provider line emitted per render with outcome | 1 |
| T9 | DSPRO native canary (kept): `frHarnessTest` renders `fw4.pdf` p1 at zoom 8, asserts a non-white pixel — regression canary, documents the emulator/device divergence | — |

Offline gate after implementation: `./gradlew --offline :app:testDebugUnitTest :app:frHarnessTest :app:assembleDebug`.

## 6. Verdict

Both reports independently reached the same refutations and the same structural blindness argument;
their rank-1 mechanisms are **complementary layers of one defect stack** (native render content →
surface budget → queue hygiene → thread liveness → heal reach). The photographed white areas lean
toward DSPRO's blank-but-successful tile (pure white, heal-blind, deep-zoom-stable), while this
seat's cache-demand invariant is real arithmetic that must be fixed regardless and would surface as
gray placeholders the moment H5 alone were fixed. DSPRO's report contains one material error
(OOM-is-caught) and two gaps (demand bound, cancellation); this seat's report missed the
null-exhausted heal gap and initially undervalued the density fallback. The consolidated plan of
§4 (six small fixes, nine witness tests) covers every mechanism either report established, with the
merged FR15 log lines making the client's *next* report decisive without a device in the loop.
