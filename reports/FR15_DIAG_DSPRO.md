# FR-15 second diagnostic — independent second opinion (DSPRO seat)

**Seat:** FR-15 diagnostic seat #2 (client-ordered independent second opinion, 2026-12-03).
**Scope:** read-only root-cause ranking + fix plan; no code changes made. Parallel first-opinion
seat owns `reports/FR15_DIAG.md`; this file is my independent deliverable.
**Fixture/device:** APK `de2b4342` (commit `53ce895`, incl. round-3 self-heal), GrapheneOS on
Pixel 10 Pro XL, page `fw4.pdf` MediaBox 611.98×791.97 pt (FR12_DIAG).

---

## 0. Geometry the hypotheses must satisfy (all numbers code-derived)

- Tile grid cell = **256 pt** (`TileGrid.kt:21`).
- Request-density ladder = **[1, 2, 4, 8]** px/pt; `snapZoom` returns the first ladder step ≥ scale
  or **the last (8) when scale > 8** (`TileGrid.kt:28,30-33`).
- Surface zoom ceiling = **24 px/pt** (`SurfaceTransform.kt:189`); min 0.5 (`:188`).
- Therefore the **tile render density never exceeds 8** regardless of the 24× pinch ceiling.
- Max tile bitmap = 256 pt × 8 = **2048 × 2048 px = 16 MiB ARGB_8888** (`TileGrid.kt:45-49`).
- At scale 24 the tiles are drawn upscaled **3×** (24/8) by the canvas matrix
  (`DocumentSurface.kt:471-473` `docToScreen.setScale(t.scale, t.scale)`).
- The native render matrix scale is the full zoom (8), so `page.render` is asked to map a
  **4896 × 6336 px page** (612×8, 792×8) into a 2048² bitmap (`PdfRendererTileSource.kt:139`).

These numbers refute the "bitmap too large" hypothesis outright and constrain everything below.

---

## 1. Ranked hypotheses

### H5 — **blank-but-successful native render cached as a white tile (STRONGEST)**

**Mechanism.** `render()` primes the tile bitmap white, calls the native renderer, and — if the
call *returns without throwing but rasterizes nothing* — copies the still-white pixels and ships
them as a **non-null `RenderedTile`**:

- `PdfRendererTileSource.kt:134` `Bitmap.createBitmap(w, h, ARGB_8888)`
- `:138` `bitmap.eraseColor(android.graphics.Color.WHITE)`
- `:139` `page.render(bitmap, Matrix{...})` — **no check that anything was drawn**
- `:141` `bitmap.getPixels(argb, ...)` → all-white array
- `:143` `return RenderedTile(request, w, h, argb)` → delivered as success

Downstream, a non-null tile is cached and **permanently considered satisfied**:

- `DocumentSurface.kt:1038-1042` `if (tile != null && !stale)` → `tileCache.put(...)`,
  `retryCounts.remove(request)`.

From then on every "missing?" check sees `tileCache.get(request) != null` and **no heal, retry or
watchdog can ever fire**: `visibleTiles.any { tileCache.get(it) == null }` is false
(`DocumentSurface.kt:143`, `:1073`). The tile is drawn as-is → **uniform pure white** exactly where
the page sheet was painted white (`DocumentSurface.kt:465` `pagePaint` WHITE; tile drawn over it at
`:495`).

**Why this matches the client evidence better than null-delivery:**
- A *null* delivery draws the **light-gray placeholder** `0xFFE8E8E8` (`DocumentSurface.kt:488-492`,
  `placeholderPaint` `:183`), not white. The vision pass **distinguished** the gray workspace band
  (`0xFFEEEEEE`) from the page area and called the page area **"blank white"**, i.e. genuine
  `0xFFFFFFFF` → the tile is *present* and *white*, not missing/placeholder.
- Overlays (Compose annotations/chrome) keep rendering — consistent with the surface drawing a
  cached white bitmap while ink/Compose draw on top (`DocumentSurface.kt:497-520` ink after tiles).
- The emulator (gfxstream) renders correctly at every zoom → no blank tile → no repro. The blank
  render is a **native/pdfium/Skia failure mode specific to the real device at high zoom** (glyph
  atlas / texture / driver), which returns success but no content.
- Round-3 hardening is **all null- and stuck-pending-oriented** (`:1043-1067` null retries,
  `:147-156` stuck-pending heal) and is structurally blind to a non-null white tile.

**Certainty:** the code path is fully determined; only the device-side *reason* the render is blank
is not observable without the device (hence the diagnostic log in §3).

### H1 — native render exception → null → 6-retry budget exhaustion → permanent white (strong, but produces near-white placeholder, not pure white)

**Mechanism.** `renderOrNull` catches any `Exception` from `render()` and returns null
(`PdfRendererTileSource.kt:100-108`; `Log.w` at `:106`). The surface retries null deliveries with
6-step backoff (`DocumentSurface.kt:1043-1067`, delay `150ms << count`, cap `MAX_TILE_RETRIES = 6`
at `:1093`). After the 6th null the tile is permanently dropped from the request loop because
`requestVisibleTiles` skips it when `retryCounts >= MAX_TILE_RETRIES` (`:1018`).

**Critical self-heal gap (round-3 defect):** the delivery-independent watchdog only re-requests when
`pending` is **non-empty and stuck**:

- `DocumentSurface.kt:149` `val stuck = pending.isNotEmpty() && uptimeMillis - lastDeliveryAt > STUCK_PENDING_MS`

But a null delivery **removes** the request from `pending` (`:1035` `pending.remove(request)`) before
the watchdog runs. So for null-delivered tiles `pending.isEmpty()` → `stuck == false` → **the heal
never fires**. The only remaining path, `recheckSettledTiles()`, is a one-shot latch
(`:1072-1075`, gated by `pending.isNotEmpty() || settledRecheckDone`) and its re-request also comes
back null (same zoom, same native failure), after which the latch stays set. Net effect: **null
failures become permanent white (E8E8E8 placeholder) until the user pans/zooms** — matching the
"fixed only by a gesture" behaviour observed in earlier rounds (FR12_ORCH_FINDING).

**Ranking note:** H1 explains persistence but predicts the light-gray placeholder; the evidence says
*pure white*. H1 is therefore the second-best explanation — unless the render *throws* intermittently
and the page sheet white shows through in the screenshot, which cannot be ruled out. H1 and H5 share
the same upstream trigger (native render failure at high zoom) and both must be fixed.

### H3 — memory pressure: 3×16 MiB per in-flight tile + 96 MiB of caches (contributing, feeds H1)

- One zoom-8 tile transiently holds **~48 MiB**: render bitmap 16 MiB (`PdfRendererTileSource.kt:134`)
  + contract `IntArray` 16 MiB (`:140`) + surface `Bitmap.createBitmap` 16 MiB (`DocumentSurface.kt:1039`).
- Sustained: provider LRU 32 MiB (`PdfRendererTileSource.kt:61`) + surface LRU 64 MiB
  (`TileCache.kt:71`) = **96 MiB** held, plus ~4 visible 2048² tiles × transient 32 MiB in flight.
- `TileCache.put` refuses a single item > maxBytes (`TileCache.kt:44-46`), so a *single* tile never
  thrashes — but cumulative allocation pressure on the device can trigger `OutOfMemoryError`/native
  alloc failure inside `page.render` → caught → null → H1. This does **not** explain pure white
  (OOM → null → placeholder), so it ranks below H5/H1.

### H2 — tile bitmap dimensions exceeding a device limit: **REFUTED**

Request density caps at 8 (`TileGrid.kt:28,32`), so the maximum tile is 2048×2048 px = 16 MiB —
well below any Pixel-class GL/bitmap limit (4096/8192/16384). The 24× pinch ceiling
(`SurfaceTransform.kt:189`) never translates into >2048 px tiles; it only upscales the draw 3×.
No code path produces a >2048² tile bitmap.

### H4 — zoom-snap mismatch between request and draw: **REFUTED**

Both the request side and the draw side derive the key from the **same** `TileGrid.snapZoom(t.scale)`
(`DocumentSurface.kt:790` request, `:459` draw) and the delivery staleness check uses the same
snap (`:1037`). The ladder values 1f/2f/4f/8f are exactly representable, so `Float ==` key equality
holds end-to-end. There is no independent second zoom source that could diverge.

---

## 2. Root-cause summary

The white areas are **tiles that were delivered as "success" but contain no content** (H5), and/or
**tiles whose native render threw and whose null delivery permanently exhausted the retry budget
because the round-3 self-heal is blind to null-delivered (pending-empty) tiles** (H1). Both share one
upstream cause — **the native `PdfRenderer` fails at high zoom on the real device** — and the current
pipeline cannot distinguish "rendered blank" from "rendered correctly", nor can it *fall back to a
lower density* instead of re-failing at the same density. The emulator cannot reproduce because its
renderer never fails/blank at zoom 8.

---

## 3. Fix plan (robust WITHOUT device access)

1. **Blank-tile detection at the source (targets H5).** After `page.render` + `getPixels`
   (`PdfRendererTileSource.kt:139-141`), scan `argb` for any non-white pixel. If fully white at
   `zoom >= 4`, do **not** return a success tile — deliver `null` (or a distinct `BLANK` signal) so
   the existing failure machinery engages. Legitimately blank pages are rare; guard by only applying
   the rule at zoom ≥ 4 (fit-zoom blanks are trusted). This single check converts H5 into H1's
   (already handled, then fixed by #2) path.

2. **Per-tile fallback ladder (targets H1/H5 root).** When a tile fails (null or blank) at density
   D, retry at the **next lower ladder density** and draw it upscaled — the draw path already
   accepts ≤2× upscale by design (`TileGrid.snapZoom` doc). Implement as: `requestTile` with an
   effective-zoom fallback (8→4→2→1), cache under the *requested* key but record the rendered
   density so the surface can upscale. This breaks the "re-fail at the same zoom forever" loop that
   defeats both the 6-retry budget and the self-heal.

3. **Tile bitmap clamping/segmentation (defense-in-depth).** Cap the native render density so the
   tile bitmap never exceeds a chosen ceiling (e.g. 1024²): render at `min(zoom, 4)` and upscale the
   draw. Reduces per-tile transient memory from ~48 MiB to ~12 MiB and avoids the 4896×6336 native
   map at zoom 8. Optionally split 256-pt cells into 128-pt cells at zoom 8 for smaller native
   rasterization units.

4. **Close the self-heal gap for null-delivered tiles.** In `settledWatchdog`
   (`DocumentSurface.kt:147-156`), also trigger the heal when `pending.isEmpty()` but a visible tile
   is missing and `retryCounts[it] >= MAX_TILE_RETRIES` (i.e. a null-delivered tile is permanently
   white) — bounded by `MAX_HEAL_ROUNDS`. Without this, #2's fallback can still strand after the
   retry budget.

5. **Diagnostic log line the client's next report can quote** (add to
   `PdfRendererTileSource.render` / `renderOrNull`, TAG `PdfRendererTileSource`):

   ```
   Log.w(TAG, "FR15 tile page=%d cell=(%d,%d) zoom=%.1f px=%dx%d outcome=%s blank=%b", ...)
   ```
   with `outcome ∈ {ok, blank, exception, dims-mismatch}` and `blank` = all-white-pixel result. The
   client captures `adb logcat -s PdfRendererTileSource:*` during a pinch-zoom and pastes the line:
   `outcome=blank` confirms H5; `outcome=exception` + `px=2048x2048` confirms H1; a line that never
   appears while the screen is white proves the request was never issued (zoom-snap/stale bug).

---

## 4. Emulator-observable witness tests that pin each fix

| Fix | Witness (emulator/runnable now) | What it pins |
|---|---|---|
| H2/H4 refutation | `TileGridTest`: `snapZoom(24f)==8f`, `snapZoom(8.1f)==8f`; `tilePx(256pt,8f)==(2048,2048)` | proves tile density is clamped; no >2048² bitmap exists |
| Blank detection (#1) | unit test on `renderOrNull` seam: inject all-white `argb` → classified `BLANK`; mixed `argb` → `ok` | pins H5 classification logic |
| Fallback ladder (#2) | `SurfaceTileRetryTest`: fake `TileSource` returning `null`/blank at zoom 8 → assert surface requests zoom 4 next and draws upscaled; assert no infinite same-zoom loop | pins H1/H5 root fix |
| Self-heal gap (#4) | `SurfaceTileRetryTest`: null-delivered visible tile with `retryCounts==MAX` → watchdog fires one bounded heal round | pins the round-3 defect |
| Native canary | `frHarnessTest`: render `fixtures/out/fw4.pdf` page 1 at zoom 8, assert any non-white pixel (regression canary — will **not** repro the device bug, but fails if the pipeline itself goes blank) | guards against regressions; documents emulator-vs-device divergence |
| Memory clamp (#3) | assert `tilePx` under the chosen clamp never exceeds 1024² for any request; LRU cost test stays ≤ bound | pins segmentation/clamp |

**Offline gate to run after implementing:** `./gradlew --offline :app:testDebugUnitTest :app:frHarnessTest :app:assembleDebug`.
