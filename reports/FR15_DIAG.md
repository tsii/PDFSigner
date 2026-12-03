# FR-15 diagnosis — white page areas at pinch zoom on the real device (2026-12-03)

**Scope:** read-only root-cause analysis of the client's real-device defect (GrapheneOS, Pixel 10 Pro XL,
window ≈ 1236×2748 px @ density 3.0, APK `de2b4342…` = commit `53ce895`, incl. FR-12 round-3 self-heal).
No code edited, nothing merged. Code evidence is `file:line @ byte-offset` of the current worktree.

**Inputs:** `reports/CLIENT_FR15_EVIDENCE.md`, `reports/FR12_DIAG.md`, `reports/FR12_FIX.md`,
full read of `DocumentSurface.kt`, `real/PdfRendererTileSource.kt`, `surface/{TileGrid,SurfaceTransform,TileCache,PageLayout}.kt`,
`core/core/src/main/kotlin/de/ii/pdfsigner/core/TileSource.kt`.

**Fixture geometry (FR-12):** W-4 page 611.98×791.97 pt; `docWidth` = 612 pt (`PageLayout.kt:47-49`).
Fit scale on the device = 1236/612 ≈ **2.02 px/pt**; the zoom band of interest is everything above.

---

## 1. The controlling arithmetic (deterministic, pure math)

Tile geometry is fixed: `TILE_PT = 256` pt (`surface/TileGrid.kt:21 @0x2d5`), ladder `1,2,4,8`
(`TileGrid.kt:28`), `snapZoom` = smallest step ≥ scale, else **8** (`TileGrid.kt:30-32 @0x467`).
So every scale > 4 requests density-8 tiles, each a **256 pt × 8 = 2048×2048 px ARGB_8888 bitmap
= 16,777,216 bytes (16 MiB)**. The surface cache bound is **64 MiB** (`surface/TileCache.kt`
`DEFAULT_MAX_BYTES`), and eviction is byte-based LRU (`TileCache.kt:36-38 @0x5bb/0x5df`).

Visible-tile demand on the client's screen (worst-case alignment, `TileGrid.visibleTiles`
straddle: `floorIndex`/`ceilIndex`, `TileGrid.kt:63-64`):

| scale (px/pt) | snapZoom | visible doc (pt) | tiles (≤) | demand | vs 64 MiB cache |
|---|---|---|---|---|---|
| 2.0 (≈fit/2) | 2 | 618×1374 | 4×7=28 | 28 MiB | fits |
| 2.5 | 4 | 494×1099 | 3×6=18 | 72 MiB | **over** |
| 4.0 | 4 | 309×687 | 3×4=12 | 48 MiB | fits |
| **4.1** | **8** | 301×670 | 3×4=12 | **192 MiB** | **3× over** |
| 5 | 8 | 247×550 | 2×4=8 | 128 MiB | **2× over** |
| 6–10 | 8 | 206×275 … 123×274 | 2×3=6 | 96 MiB | **over** |
| ≥12 | 8 | ≤103×229 | 2×2=4 | 64 MiB (exactly 4×16,777,216) | fits exactly (`evictToBound` evicts only `>` bound) |

The client's "from a certain zoom level" is the **scale ≈ 4–10 band** (≈2–5× pinch past fit):
the visible set alone needs 96–192 MiB against a 64 MiB cache. **No retry ladder, backoff or
self-heal can fix this — every re-delivered tile evicts another visible tile.** The steady state
always has 2–8 visible tiles uncached; the draw path paints them with the `0xFFE8E8E8`
placeholder (`DocumentSurface.kt:185 @0x20ca`, drawn at `:556-560 @0x603a`) over the white
page sheet — which reads as "uniform white" in a screenshot. A single missing density-8 tile at
scale 5 covers 1280×1280 screen px — matching image 2's "upper part of the viewport is a uniform
white area".

At ≥12 px/pt demand is exactly 4 tiles = exactly 64 MiB, so **deep zoom alone fits** — the
instrumented emulator run (deep zoom, `missing=false pending=0`) sampled the one band where the
cache is exactly sufficient, which is why it "could not reproduce".

---

## 2. Ranked hypotheses

### H-A (rank 1, CONFIRMED by arithmetic): visible-set demand > 64 MiB cache in the scale 4–10 band → deterministic eviction → permanently missing tiles

- Every density-8 tile costs 16 MiB in the surface cache (`Bitmap.byteCount` cost model,
  `DocumentSurface.kt:69-73`; `TileCache.put` → `evictToBound`, `TileCache.kt:36-44`).
- 64 MiB holds at most **3** such tiles with headroom for nothing else (4 exactly if the cache is
  otherwise empty) — vs 6–12 visible in the defect band (§1 table).
- The delivery path cannot help: `deliver` puts the tile (`DocumentSurface.kt:1041 @0xb2dc`) and
  each `put` evicts the least-recently-accessed entry. Every frame's draw re-`get`s all visible
  tiles (`:553, :562`), so victims rotate among the earliest-drawn (top) tiles → large contiguous
  white bands mid/upper page — exactly the client's screenshots.
- The round-3 self-heal re-requests the missing tiles (`settledWatchdog`,
  `DocumentSurface.kt:149-159 @0x1b80`), they re-render and re-deliver — and evict their neighbours.
  The 5-round heal cap (`:1102 MAX_HEAL_ROUNDS`) then leaves the viewport in the last oscillation
  state. **"All three hardening rounds insufficient" is fully explained: the failure is an
  invariant (demand > bound), not a delivery failure.**
- Emulator non-repro: gfxstream renders are fast and the tested zoom states sat at ≥12 px/pt
  (demand exactly 64 MiB) or ≤4 (48 MiB) — both fit. A Robolectric test at scale 5–6 reproduces
  deterministically (§4).

### H-B (rank 2, CONFIRMED mechanism, HIGH device impact): pinch-storm render backlog — superseded requests are never cancelled, so the serial render thread drowns in 16-Mpx renders and the settled viewport's tiles sit at the queue tail

- The surface **never calls `TileSource.cancel`** — grep shows no call site outside the
  implementations (`DocumentSurface` clears `pending` on every generation bump at `:989 @0xa99a`
  but does not cancel the provider work; the contract offers cancel precisely for this,
  `core/TileSource.kt:44-46`).
- Every `onScale` → `afterScrollChanged` → `requestVisibleTiles`; a viewport-snapshot change bumps
  `documentGeneration` (`:986-992 @0xa925`), **clears `pending` and re-enqueues the whole visible
  set** (`requestTile` → `source.requestTile` unconditional enqueue,
  `real/PdfRendererTileSource.kt:82-86 @0xf1d`). At 60–120 touch events/s × up to 6–12 tiles,
  a 2-second pinch queues **hundreds to >1000 renders of 2048×2048 px** on the single serial
  thread (`PdfRendererTileSource.kt:61-63 @0xbe6`). On real hardware one such native render costs
  ~50–300 ms → the settled viewport's own tiles are at the queue **tail**, minutes away.
- Stale deliveries early-return without side effects (`:1034 @0xb11b`), so nothing drains `pending`
  faster; and because stale deliveries do NOT update `lastDeliveryAt` (`:1036` is after the
  generation guard), the stuck-pending watchdog misreads "nothing current-gen delivered for
  1300 ms" (`:149-150`), clears `pending` and **re-enqueues another full batch — the round-3 heal
  actively amplifies the backlog** (up to 5 extra batches, `:151-155`).
- This explains image 3 (deep zoom, whole viewport white although demand there fits the cache):
  the state is the not-yet-drained backlog from the preceding pinch, not a cache failure.
- Emulator: fast renders + short scripted pinch → backlog drains in seconds → not observed.

### H-C (rank 3, CONFIRMED escape path, device-trigger plausibility high): `catch (e: Exception)` lets `OutOfMemoryError` kill the single render thread → permanent pipeline death at every zoom

- `renderOrNull` guards rendering with `catch (e: Exception)`
  (`real/PdfRendererTileSource.kt:104-108 @0x1275`). `Bitmap.createBitmap(2048, 2048)`
  (`:134 @0x17e8`) and `IntArray(w*h)` = 16.7 MiB (`:140 @0x19e8`) throw **`OutOfMemoryError`**
  (an `Error`), which escapes the guard, propagates out of the executor runnable and **kills the
  daemon render thread** (`:61-63`). A `newSingleThreadExecutor` whose worker died is not shut
  down: `execute` keeps accepting tasks silently (`RejectedExecutionException` only fires after
  `shutdown()`), so **every later `requestTile` queues forever and its callback never fires**.
- Per density-8 render the transient allocation is ~33 MiB (bitmap + argb), plus the provider LRU
  (32 MiB, holds 1 tile — `:88-93`) and up to 64 MiB of surface-cache bitmaps on the UI thread
  (`DocumentSurface.deliver` also allocates a second 16 MiB bitmap per tile at `:1039-1040`).
  On the device under pinch-storm GC pressure (H-B) an OOM is credible; on the roomy emulator
  it never happens.
- If it fires once, **all** tiles stay white at every zoom until re-attach — the most severe
  observed state (image 3) is compatible with this, and it is why the retry ladder (which needs a
  *delivery* to schedule a retry) and the stuck-pending heal (5 rounds) run dry without effect.
- Diagnostic gap: the OOM would currently leave **no log line at all** (the catch never sees it).

### H-D (rank 4, REFUTED): tile bitmap dimensions exceeding a device limit at high zoom

2048×2048 is far below the 4096/8198 max-texture / `Bitmap` limits; `TileGrid.tilePx`
(`:45-52`) bounds tile px to 256 pt × zoom ≤ 8 → 2048. No dimension limit is crossed. The
**memory** version of this hypothesis is H-A, which stands.

### H-E (rank 5, REFUTED): request/draw key mismatch (snap mismatch between request zoom and lookup zoom)

End-to-end key equality verified: both the request path and the draw path derive the zoom with
`TileGrid.snapZoom(t.scale)` from the **same** transform instance (`DocumentSurface.kt:996`
request vs `:531` draw), and `TileRequest` is a `data class` over (page, tileX, tileY, zoom)
(`core/TileSource.kt:19-26`) with ladder floats (`1f/2f/4f/8f`) so equality is exact. Mid-pinch
deliveries for a superseded ladder step are discarded as stale (`:1037`) and re-requested at the
new step by design. In a settled viewport request keys and lookup keys are identical; the client's
persistent-white state is not a key mismatch. (Upscale-from-density-8 at scale 24 is blurry, never
white.)

### H-F (rank 6, subsumed): plain memory pressure

Real but subsumed: the pressure itself is manufactured by H-B (queue of 16-Mpx renders, each
~33 MiB transient) and H-C is its failure mode. Fixing H-B removes the pressure spike at source.

---

## 3. Fix plan (robust without device access)

Ordered by leverage; F1+F2 are the defect fix, F3 removes the kill-mechanism, F4 makes the
next client report decisive.

**F1 — Cap tile bitmap edge at ~1024 px (sub-tiling) and size the cache to the invariant.**
Make the tile edge a function of zoom in the ONE owner (`TileGrid`): `TILE_PT(zoom) =
256 pt` for zoom ≤ 4, `128 pt` for zoom 8 (→ 1024×1024 px = 4 MiB/tile). Request and draw keys
stay automatically consistent because both derive from `TileGrid` (H-E evidence). Demand in the
defect band drops from 96–192 MiB to ≈48–72 MiB worst-case (2× ladder oversampling + straddle);
raise the surface bound to 96–128 MiB (Pixel-class heap: fits easily; the bound is recorded in
`reports/T3R.md` — amend there) so the visible set NEVER exceeds the cache. Also raise
`PROVIDER_CACHE_BYTES` (32 MiB currently holds ONE density-8 tile — thrash) to ≥ surface bound.
Result: the §1 invariant violation is gone at every zoom; no behavioural change in the fit band.

**F2 — Cancel superseded provider work; dedupe identical in-flight requests.**
- `DocumentSurface`: on every generation bump (`:988-992`), call `source.cancel(r)` for each
  entry before `pending.clear()` (the contract's `cancel` exists and is currently dead code from
  the surface's side).
- `PdfRendererTileSource`: keep an in-flight map `TileRequest → callbacks`; a second request for
  an in-flight tile attaches to the existing render instead of enqueuing another; on `cancel`
  mark and let `renderOrNull`'s existing pre/post-render checks (`:99, :111`) skip cheaply, then
  fire null to all attached callbacks (contract: "may then fire with null").
- Optionally bound the executor queue (e.g., 32 tasks, discard-oldest) as a hard backstop.
- Result: a pinch enqueues at most one render per distinct tile; the settled viewport's tiles are
  at the head of a ≤ seconds-long queue; the heal can no longer amplify anything. Also move the
  `lastDeliveryAt` update so stale deliveries don't starve the stuck heuristic (minor).

**F3 — Make the render thread unkillable per-tile.**
Wrap the executor task body (not just `render()`) in `catch (t: Throwable)`:
log class+message with the FR-15 tag and deliver null. An OOM in one 16-Mpx tile then costs one
retry (existing ladder, `MAX_TILE_RETRIES = 6`, `:1094`) instead of the whole pipeline. With F1
the per-render allocation drops from 33 MiB to ~8 MiB, making the OOM itself unlikely.

**F4 — One diagnostic log line the client's next report can quote.**
- Surface, in `settledWatchdog` when tiles are missing (and once on settle), tag `FR15TileAudit`:
  `gen, zoom=${snapZoom(scale)} scale=%.2f, visible=${visibleTiles.size},
  cachedVisible=${visibleTiles.count{tileCache.get(it)!=null}}, pending=${pending.size},
  healRounds=$healRounds, cacheBytes=${tileCache.bytes}`.
- Provider, per render: `FR15TileRender: req, ${w}x${h}, ${ms}ms, queueDepth=${executor.queue.size}`
  and on any Throwable: `FR15TileRender: FAILED req, ${t.javaClass.name}: ${t.message}`.
- Reading key: eviction deficit (H-A) ⇒ `cachedVisible < visible`, `pending=0`, deliveries keep
  arriving; backlog (H-B) ⇒ `queueDepth` large, deliveries stale then catching up; thread death
  (H-C) ⇒ `queueDepth` large, zero render completions; native render failure ⇒ repeated
  `FAILED … class` lines. This turns the next client logcat into a one-shot discriminator.

**Not recommended:** raising only the cache bound without F1 (192 MiB worst-case still exceeds any
safe bound and wastes a Pixel-class heap share), and per-tile fallback density ladders (would mask
the invariant instead of fixing it; unnecessary once F1 holds).

---

## 4. Emulator-observable witness tests (JVM/Robolectric where possible)

1. **Demand-invariant test (JVM, pure `TileGrid` math)** — sweep scale 0.5→24 for a 1236×2748
   viewport (and 1080×2340), assert `Σ costBytes(visibleTiles) ≤ TileCache.DEFAULT_MAX_BYTES`
   for every settled scale. FAILS on current code at scale 4.1–10 (pins F1; the §1 table is the
   expected-failure fixture).
2. **Eviction-recovery test (Robolectric `DocumentSurface` + `FakeTileSource`)** — drive to scale 5
   (density 8), deliver everything, run the settled recheck/watchdog to quiescence, assert every
   visible tile has a cache entry and no placeholder rects remain in the drawn output. FAILS
   pre-F1 (deterministic reproduction of the client defect in the emulator), passes post-F1.
3. **Pinch-storm backpressure test (Robolectric)** — a `FakeTileSource` that records
   `requestTile`/`cancel` and can stall; fire ~120 `onScale` events; assert (a) in-flight render
   count per distinct `TileRequest` ≤ 1, (b) `cancel` is invoked for superseded requests,
   (c) after gesture end the settled batch completes within a bounded number of renders.
   FAILS pre-F2 (cancel never called, unbounded duplicate renders). Pins F2.
4. **Render-thread survival test (JVM/Robolectric seam)** — extract the provider's task-body guard
   (F3) so a failing `RendererDocument` stub that throws `OutOfMemoryError` can be injected;
   assert the first request delivers null and a SUBSEQUENT request still delivers (thread alive).
   FAILS pre-F3 (second request never returns). Pins F3.
5. **Audit-log witness (Robolectric)** — settle at density 8 with one missing tile; assert the
   `FR15TileAudit` line is emitted with the fields of F4 (pins the observability contract the
   client's next report will rely on).

---

## 5. Open questions (for the deputy, not blocking the fix plan)

- Exact per-render cost of `PdfRenderer` at 2048² on the device (only affects how visible H-B is
  in the first seconds, not the fix).
- Whether an actual OOM has already fired on the client's device — unanswerable until F4 ships;
  the fix set is identical either way, so this is a diagnostic, not a decision input.

## 6. Answer to the client's hypothesis list

| Client hypothesis | Verdict |
|---|---|
| 1. Native render failure + retry exhaustion | Escape path confirmed (H-C) but it is an **Error**-escape, not an Exception; rank 3 |
| 2. Tile px exceeding a device limit | Dimension limit refuted (H-D); the **memory-budget** version is confirmed as rank 1 (H-A) |
| 3. Memory pressure | Real but manufactured by the backlog (H-F ⊂ H-B/H-C) |
| 4. Zoom-snap upscale/clipped draw | Refuted (H-E); blurry-at-24 at worst, never white |
| 5. Request/draw key mismatch | Refuted with end-to-end key-equality evidence (H-E) |
| 6. Anything else | Yes — two new root causes: cache-demand invariant violation (H-A, rank 1) and the uncancellable pinch-storm backlog with heal amplification (H-B, rank 2) |
