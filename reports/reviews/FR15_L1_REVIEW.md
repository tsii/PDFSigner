# FR-15 L1 lane review — tile-pipeline fix (fr15-zoomfix, base 46b385f)

**Seat:** L1 complex-code review (author ≠ reviewer, read-only). **Verdict: CHANGES_REQUIRED.**
One P1 (fix 3 renders the wrong user-space rect), one P2 (T1 witness sampling gap + unit
labelling in the 128 MiB justification), minor P3s. Everything else in the six-item plan is
implemented faithfully and the core mechanisms (blank detection, epoch dedupe, heal bound, log
contract, scope) check out.

---

## P1 — Fix 3 (surface density fallback) renders the WRONG user-space rect

The fallback request reuses the dense-grid cell indices with the fallback zoom, but the
provider re-derives the rect from the **zoom-4 grid**, which is 256 pt, not 128 pt.

- `DocumentSurface.kt:1133-1135` builds `TileRequest(request.page, request.tileX, request.tileY,
  FALLBACK_TILE_ZOOM /* 4f */)` — `tileX/tileY` are the **128-pt** dense-grid indices of the
  failed zoom-8 tile.
- `PdfRendererTileSource.kt:220` computes `val rect = TileGrid.userRect(request, mb)`, and
  `TileGrid.kt:54` uses `tilePt(r.zoom)` = **256** for zoom 4. So the fallback renders the
  **256-pt cell (tileX, tileY)** — a region 2× further out than the intended 128-pt cell —
  at 1024² px, caches it under the zoom-8 key, and `deliverFallback`
  (`DocumentSurface.kt:1173-1175`) draws it into the 128-pt cell's rect (2× downscale of wrong
  content).

Concrete: zoom-8 dense cell (tileX=1) = user x∈[128,256]; the fallback (zoom 4) renders
user x∈[256,512]. The user sees columns 2–3 content squeezed into column 1.

This is the *primary* recovery path for H1/H-C (native exceptions at density 8 deliver null →
fallback). Fix 2's provider-side verification does it correctly only because it passes the
original `rect` explicitly (`PdfRendererTileSource.kt:267-291`); fix 3 goes through the generic
`requestTile` path, which cannot carry a rect and re-derives it from the wrong grid.

**Why the witness misses it:** `Fr15SurfaceWitnessTest` T5 uses a **single 100×100 pt page**
(`:143`) so both grids collapse to one cell, and `RecordingSource` returns a fixed 4×4 tile
ignoring geometry (`:63`) — the centre-pixel assertion (`:154`) passes regardless of which rect
was rendered. T5 must render through `FakeTileSource`/`PdfRendererTileSource` on a **multi-cell**
page and assert the *correct* cell's content.

---

## P2 — 128 MiB deviation is SOUND, but the justification mixes units and T1 never pins the true worst

Re-derived the demand arithmetic from `TileGrid` geometry (independent sweep, below). The true
worst is **≈99 MiB (= 103.8 decimal MB)** at scale just above 4.0 on the 1236×2748 viewport:
24 full 128-pt cells (96 MiB) + a 7th row clipped to ~24 pt (4 × ~0.75 MiB ≈ 3 MiB). The 7th row
is real (viewport height 2748/scale > 663.97 pt at scale < 4.14 → rows 0..6), so **96 MiB is
genuinely insufficient** and the deviation to 128 MiB is arithmetic-justified. The plan's E2E
V1.3 "cacheBytes ≤ 96 MiB" does need re-scoping (or an updated bound) — the flag is warranted.

Two defects in how it is presented/pinned:
1. **Unit error:** `TileCache.kt` KDoc and `FR15_FIX.md` write "24×4.19 MiB + clipped row ≈
   **103.8 MiB**". A 128-pt cell at density 8 is **4.00 MiB** (4.19 is decimal MB); 103.8 is
   decimal MB = **99 MiB**. The conclusion (">96") survives, but the label "MiB" is wrong and
   "4.19 MiB" is 4.19 MB.
2. **T1 sampling gap:** `Fr15DemandSweepTest` steps `scale += 0.25` from 0.5, and the band
   assertion samples `(17..40)/4` = 4.25…10.0. Both **skip (4.0, 4.25)**, where the 7-row sliver
   (99 MiB) occurs. The test's measured worst is 96.0 MiB at 4.25, and its would-be failure
   against a 96 MiB bound comes from the 48-byte/tile overhead (1152 B), not the 3 MiB sliver.
   Recommend sampling just above ladder boundaries (e.g. 4.01, 8.01) and fixing the MB/MiB text.

Note: with a 128 MiB bound, `cacheBytes` can legitimately exceed 96 MiB after a page turn (a
whole off-screen page retained), so the E2E V1.3 criterion must be updated as flagged — but the
*visible-demand* invariant itself is what fix 4 must guarantee, and 128 MiB satisfies it.

---

## Confirmed OK (evidence-checked)

- **Fix 2 blank detection — no loop, no margin misfire, correct upscale.** Blank@8 → one
  density-4 re-render of the **same rect** (rect passed explicitly, `PdfRendererTileSource.kt:267-291`);
  content ⇒ density-4 tile cached under the zoom-8 key and drawn upscaled ≤2× by the unchanged
  draw path (`DocumentSurface.kt:625`); still blank ⇒ cached genuinely, delivered, never null —
  no retry loop. Margin tiles are preserved. Provider LRU key/cost stays consistent.
- **Fix 5 epoch dedupe — no lost deliveries, no leaked slots.** `requestTile` re-loops on a
  `done` slot; `putIfAbsent` + `done`/`inFlight.remove` are under one `synchronized(slot)`, so a
  finishing slot can never strand an attacher (`PdfRendererTileSource.kt:107-185`). Post-cancel
  attachers receive the tile (contract-legal), fully-cancelled slots drop without rendering, and
  the completed render is cached so a late fresh request is an LRU hit.
- **Fix 6 heal bound.** The new `exhaustedMissing` condition is gated by
  `healRounds < MAX_HEAL_ROUNDS` (`DocumentSurface.kt:158-171`); each round costs 1 heal
  re-request + 1 settled recheck, so ≤ 5 rounds = bounded, then quiet. No storm.
- **Fix 1 log contract — field-for-field.** `Fr15TileLog` audit line carries gen/zoom/scale/
  visible/cachedVisible/pending/healRounds/cacheBytes; render line carries tile/zoom/px/outcome/
  ms/queueDepth with outcome ∈ {ok, blank, exception:<class>, dims}. Matches the E2E plan's parse
  needs (per-key render counting, settle via `pending=0`, `outcome=blank`/`exception:…`,
  `queueDepth`).
- **Scope discipline.** Only `DocumentSurface.kt`, `real/PdfRendererTileSource.kt`,
  `surface/TileGrid.kt`, `surface/TileCache.kt`, `surface/Fr15TileLog.kt` + tests/fixture. No
  chrome, no `SurfaceTransform` (MAX_SCALE=24 untouched), no AppGraph, ladder still 1/2/4/8.
- **Legacy witness updates are justified, not weakening.** `SurfaceTileRetryTest` 10→18 keeps the
  binding property (bounded then silence); `PdfRendererTileSourceTest` cancel rewrite pins the
  epoch semantics and the mid-render-cancel-nulls case still holds.

## P3 (minor)

- Render line uses `tile=<p>:<x>:<y> zoom=… px=…` rather than the comparison §4.1 literal
  `req px=…` — a justified superset (E2E V1.4/V3.3 need per-key attribution), not a violation.
- `FALLBACK_TILE_ZOOM` is mis-indented inside the companion object (`DocumentSurface.kt:1256-1258`)
  — cosmetic only.

---

## Independent demand-sweep re-derivation (evidence for P2)

Brute-forced `TileGrid.visibleTiles` over scales 4.001–24 × the three E2E viewports, all scroll
alignments (stride tilePt/8), `costBytes = 48 + w·h·4`:

| scale | worst demand |
|---|---|
| 4.001–4.2 | **99.001 MiB** (= 103.810 MB) — 24 full + 4 sliver-row cells |
| 4.25–4.5 | 96.001 MiB |
| ≥ 5.0 | ≤ 72.001 MiB |

The 0.25-step sweep samples 4.25/4.5/… and never reaches the 99 MiB row.

---

## Verdict

**CHANGES_REQUIRED.** Fix 3 must render the *same* user-space rect at density 4 (carry the rect
through the provider, as fix 2 does, or map dense indices into the 256-pt grid and slice), and
T5 must be re-pinned on a multi-cell page with a geometry-real source so it can detect the rect
mismatch. Then re-run `:app:testDebugUnitTest`. The 128 MiB deviation itself is upheld; fix its
MiB/MB labels and add a boundary-scale sample to T1.
