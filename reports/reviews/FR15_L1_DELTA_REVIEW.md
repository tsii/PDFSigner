# FR-15 L1 DELTA review — round-2 fixes on `fr15-zoomfix` (base 46e9e1b)

**Seat:** L1 complex-code review (author ≠ reviewer, read-only except this file).
**Delta under review:** `46e9e1b..fr15-zoomfix` = `0559ce7` (fix 1), `85b9643` (fix 2),
`c3ce954` (fix 3), `afd321c` (report addendum). 4 files, +384/−66.
**Authority:** escalation ruling `exec-b2c3c456` (docs/ADVISORY_LOG.md, main checkout),
prior L1 review `reports/reviews/FR15_L1_REVIEW.md`, `reports/FR15_FIX.md` addendum.
**Verification done here:** full diff read; targeted source read (`DocumentSurface`,
`TileGrid`, `PageLayout`, `SurfaceTransform`); the two FR-15 JVM classes re-run in the
worktree (`:app:testDebugUnitTest --offline --tests Fr15SurfaceWitnessTest --tests
Fr15DemandSweepTest`) → **11 + 3 tests, 0 failures**; independent ink probe of the T9
fixture (`pdftoppm -r 72` + dark-pixel count per canary cell). The E2E result (build C,
APK `d45d6c22`, ladder/off-centre/22-pinch) is taken as verified per the brief and not
re-litigated.

**Verdict: PASS_WITH_CHANGES** — no P0/P1. The three ruling-mandated fixes are
implemented exactly and the two ruling witnesses are real (RED on the pre-fix formula).
Two P2s remain: the prior review's P2 was *silently dropped* (neither resolved nor
deferred in the addendum), and the new `cropToOriginalRect` geometry has no witness that
can detect a crop error. Both are cheap, non-architectural; they must land with (or as
the documented immediate follow-up to) the merge.

---

## 1. Fix 1 — `visibleUserRect` (root cause) — CORRECT, matches the ruling byte-for-byte

`DocumentSurface.kt:1091-1107`, single shared helper, called from the draw path
(`:606`) and the request path (`:1065`); the two old 10-line blocks are deleted, no
duplicate conversion remains (`grep` over `app/src`: only `visibleUserRect` at 606/1065,
only `docRectOf` at 609 and its definition at 625).

Formula vs ruling, line by line:

| ruling | code |
|---|---|
| `vTop = (visTop - dr.top).coerceIn(0f, dr.h)` | `:1101` identical |
| `vBottom = (visBottom - dr.top).coerceIn(0f, dr.h)` | `:1102` identical |
| `bottom = mb.top - vBottom`, `top = mb.top - vTop` | `:1105-1106` identical |
| one shared helper, request and draw cannot diverge | `:1091` `internal fun visibleUserRect(t, page)`, both call sites |
| no TileGrid / matrix / blank-handling change | `git diff --numstat`: TileGrid.kt, SurfaceTransform.kt, PageLayout.kt, TileCache.kt, PdfRendererTileSource.kt untouched in the delta |

Y-axis semantics check against `PageLayout` (doc space y-down, `dr.top = pageTop`): the
old `dr.bottom - visBottom` was a doc-space bottom distance used as a top offset; the new
pair is a true distance from the page's top edge, then y-flipped by `mb.top - v`. Correct
for partial visibility, negative scrollX centring (coerce lower bound) and MediaBox
origins ≠ 0 (all offsets are relative to `dr`/`mb`). Only visibility of `docRectOf` was
widened `private → internal` (`:625`) for the witness seam — no behaviour change.

## 2. Fix 2 — density-4 fallback renders the ORIGINAL rect — P1 CLOSED

- `coveringFallbackRequest` (`:1177-1182`): `tileX = floor((originalRect.left - mb.left) / 256)`,
  `tileY = floor((mb.top - originalRect.top) / 256)` — the 256-pt cell that *covers* a
  128-pt cell always exists and contains it (both grids share the MediaBox origin; a 128
  cell `[i·128,(i+1)·128]` lies inside the 256 cell `floor(i/2)`), including MediaBox-clipped
  edge cells. `originalRect` is key-derived (`TileGrid.userRect(request, mediaBox)` at
  `:1154`), so it is stable across later scrolls; it equals the rect the draw path uses
  (`visibleTiles` returns the same `userRect`), so the crop destination is consistent.
- `deliverFallback` (`:1189-1212`): the covering tile is cropped to `originalRect`
  (`cropToOriginalRect`, `:1231-1253`) **before** `tileCache.put(CachedTile(original, …))`
  — i.e. the pixels cached under the zoom-8 key are the original rect at density 4, drawn
  into the 128-pt cell's `dst` at the unchanged ≤2× upscale. No key reuse of 128-pt
  indices anywhere (the index-reusing constructor is gone), no new cache-key collision:
  the delivery is still stored under the *requested* key, and the fallback key is only a
  `pending` slot. I checked the pending-slot collision: within one generation the zoom is
  fixed, so the only zoom-4 key in `pending` is the fallback; a viewport change clears
  `pending` (`:1053-1056`) and `deliverFallback` keeps the `generation` guard (`:1202`).
  No stale-crop risk (crop is computed from the key, not from the live transform).
- Witness added: `Fr15SurfaceWitnessTest.kt:277` (page 500×120 pt, viewport 2400×800,
  fit 4.8 → density 8, full width visible). Failed cell `(0,3,0,8)` covers x∈[384,500];
  the test asserts exactly one request for `(0,1,0,4)` and **none** for the index-reused
  `(0,3,0,4)`, then draws and checks the served colour inside the failed cell's screen band.

**Residual (new, P2-b):** the crop *mapping* is unwitnessed. `RecordingSource` serves a
uniform `0xFF404040` 4×4 tile (`:65`), so any transposition/offset/scale error in
`cropToOriginalRect` would still satisfy the pixel assertion. The E2E cannot prove it
either (the fallback only fires on a failed density-8 delivery). This is ~25 lines of
new y-flip/fraction math in the recovery path; it needs a direct JVM unit test (paint a
1024² bitmap by quadrant/inverted rows and assert the cropped `srcX/srcY/srcW/srcH`
mapping and orientation, plus the page-edge case where the 256-pt cell is clipped by the
MediaBox and `cell.width < 256`). I hand-traced the test case (fx0=0.5246, fx1=1.0,
srcX=512, srcW=464 of 976 px) and the two clipped-edge cases; the math is right, but it is
unpinned.

## 3. Fix 3 — T9 canary — CORRECT (with one evidence caveat)

`Fr15NativeCanaryInstrumentedTest`: per-page MediaBoxes from the production engine
(`PdfBoxDocumentSource` + `document.mediaBox(it)`, same pattern as the working
`RealTileSourceInstrumentedTest:55`), `pageCount == 5` asserted, three mid-page cells
`(1,1)/(2,2)/(3,3)` per page at density 8 with per-cell geometry asserts. The old
single-MediaBox/one-cell version is gone. Independent probe of `fixtures/out/fw4.pdf`
(poppler, 72 dpi, dark px < 128) shows the canary's `dark > 50` / `white > 100` bounds are
safe on **all** pages: (1,1) 1633-2520, (2,2) 1464-2671, (3,3) 689-3064 dark px —
min 689 vs a 50 threshold.

Caveat (P3): the ruling asked to *correct* the canary; the addendum only proves
`:app:assembleDebugAndroidTest` green — the class was **compiled, not executed** (no
emulator run recorded, and by design it is not in the offline gates). Given the 10×
margin above, the risk is small, but the report should state "compiled, not executed"
rather than implying a green canary. The honest scope note (gfxstream cannot reproduce
the device blank) is preserved.

## 4. Ruling witnesses A and B — REAL assertions, RED on the pre-fix formula

`Fr15SurfaceWitnessTest.kt:455` (A), `:486` (B geometry), `:533` (B pixel); setup
`:438-451` — two 600×400 pt pages, 300×400 px viewport, fit 0.5, real 2× pinch → scale 1,
then `panSurfaceBy(-60,-100)` → `scrollX=60`, `scrollY=100` (max 300/416 → genuinely
off-centre, both pages partial).

- **A** compares `visibleUserRect` against `PageLayout.docToUser` of the *actual*
  viewport∩page bounds (an independent oracle used by the ink/hit-test path), tolerance
  0.01 pt, pages 0 **and** 1, and asserts both were actually checked. Pre-fix values for
  the same state: page 0 `vTop_old = 400 - 500 = -100 → 0` (top = 600) vs correct 500;
  page 1 `vTop_old = 816 - 500 = 316` (top = 284) vs correct 600 → the assertion fails
  pre-fix on both pages. Not a tautology.
- **B (geometry)** samples the true intersection at 5×5 points *including the exact
  bottom/right edges* and requires an enumerated tile whose `docRectOf` destination
  contains the doc-space point. Pre-fix the enumerated band is shifted (page 0: doc y
  [0,300] instead of [100,400]) → the bottom band has no owner → RED. It is a coverage
  witness, not an exactness witness (a *dilated* rect could still pass) — that gap is
  correctly covered by A.
- **B (pixel)** draws the surface and requires every 4-px sample inside either page's true
  intersection to be neither the white sheet (`pagePaint`) nor the placeholder
  (`0xFFE8E8E8`); `sampled > 100` guards against a vacuous loop. Pre-fix the missing band
  is white → RED. This is the E2E RED mode at pixel level, as ruled.

Minor (P3): witness A's precondition is `scrollX != 0 || scrollY != 0`. The defect is
vertical, so a future edit of the pan that lands on `scrollY == 0` would silently make A
blind on the axis under test. Today `scrollY=100` (pan −100 down, max 416), so A is
genuinely RED pre-fix; please tighten to `scrollY != 0` (keep the scrollX check as an
extra).

## 5. Legacy witnesses — the task's premise does not hold; **no** legacy witness was touched

`git diff --numstat` for the test file is `176 0` — pure additions. `reports/FR15_FIX.md:60`
states "All existing witnesses stayed green without conscious updates for fix 1", and that
is accurate: T2/T5/T6/T7/T8 encode boundedness, eviction and log contracts, not viewport
geometry, so the corrected conversion does not invalidate them. I re-ran the class: 11/11
green including the untouched legacy tests. So: nothing to justify, and **no
test-weakening** (no assertion relaxed, no threshold lowered in this delta).

Consequence worth recording (P3): legacy **T5** (`:142`) remains the weak witness my prior
review flagged (100×100 pt page ⇒ both grids collapse to one cell; `RecordingSource`
returns a fixed tile), so it still cannot detect a fallback-rect error — it merely
*passes for the same reason before and after* fix 2. The new multi-cell test covers it;
T5's KDoc should say so, or T5 should be re-pointed, to avoid a future reader trusting T5
for what it cannot see.

## 6. Prior P2 (128 MiB doc/label) — **neither resolved nor consciously deferred**: silently dropped

In the current worktree, unchanged from the base:
- `TileCache.kt:78` and `:82`: "24×4.19 MiB + clipped row ≈ **103.8 MiB > 96**" and
  "(worst 103.8 MiB)". 4.19 is decimal MB (128 pt × 8 px/pt = 1024² px × 4 B = **4.00 MiB**
  exactly); 103.8 decimal MB = **99.0 MiB**. The conclusion (">96") survives, the unit
  label does not.
- `reports/FR15_FIX.md:130-137`: same mislabel, and "worst ≈ 104 MiB" for the same value.
- `Fr15DemandSweepTest.kt:75-87` still steps `scale += 0.25f` from 0.5, and the band test
  (`:99`) samples `(17..40)/4` = 4.25…10.0 — both still skip `(4.0, 4.25)`, the only band
  whose 7th sliver row reaches 99 MiB. The sweep's measured worst is 96.0 MiB, i.e. it
  under-reports the true worst by ~3 MiB and would still pass a 96 MiB bound.
The addendum's §fix-4 text is inherited unchanged and does not mention P2 at all. Impact
on shipped behaviour: none (128 MiB bound upheld; the deviation is arithmetically
justified). Impact on the evidence chain: the project rule "every technical claim needs
evidence" is violated by a 4.6 %-off "MiB" figure in the binding KDoc. Fix inline (three
strings) and add boundary samples `4.01 / 8.01` to the sweep; or log an explicit
`OWED_ITEMS` entry. A silent drop of a prior P2 is not acceptable (P2-a).

## 7. Regression risk for fit/scroll/ink and the L2 lane — none found

- Only the viewport→user intersection changed. `SurfaceTransform`, `PageLayout`,
  `docToScreen`/`onDraw` matrix, `screenToUser`/`screenToUserOnPage`, ink geometry and the
  clip are untouched, so the **G1-G8** ghost/hit-test contracts (same page matrix, view-space
  ink) cannot change. `attach`/`detach`, generation counter, cache/pending lifecycle unchanged.
- Ink/hit-test correctness is actually *improved* in the sense that the tile layer now maps
  the same doc-space band the ink layer maps; no shared conversion was duplicated.
- API surface for L2: two members widened to `internal` (`docRectOf`, `visibleUserRect`)
  and two new `internal` helpers; Kotlin `internal` is module-local, no public ABI change,
  so the L2 rebase is a mechanical conflict-free rebase unless L2 edits the deleted
  `userVis` blocks (it should take the branch's version).
- Perf: `visibleUserRect` adds two `docRect`/MediaBox lookups per visible page per frame —
  negligible; the crop allocates one extra bitmap **only** on the rare fallback path
  (source 256-pt cell ≤4 MiB at density 4, crop ≤4 MiB; transient ≤8 MiB vs the 48 MiB
  problem this work removed). One pre-existing nit unchanged: if `pending.add(fallbackRequest)`
  fails, `fallbackAttempted` is already stamped, so that tile gets no fallback and no retry
  in the same generation (self-heals on the next viewport generation; fail-safe, not new).

---

## Findings

| # | Sev | Finding | Evidence |
|---|---|---|---|
| P2-a | P2 | Prior P2 silently dropped: "103.8 MiB" is decimal MB (= 99.0 MiB); "4.19 MiB" is 4.19 MB; T1 sweep still skips (4.0, 4.25), so measured worst (96.0) under-reports the true 99 MiB. Not mentioned in the addendum. | `TileCache.kt:78,82`; `reports/FR15_FIX.md:130-137`; `Fr15DemandSweepTest.kt:87,99` |
| P2-b | P2 | `cropToOriginalRect` (new geometry) has no witness able to detect a crop/orientation error: the fake serves a uniform colour and the E2E never needs the fallback. | `DocumentSurface.kt:1231-1253`; `Fr15SurfaceWitnessTest.kt:65,277` |
| P3-a | P3 | Witness A precondition `scrollX != 0 \|\| scrollY != 0` would not catch a future `scrollY == 0` setup, i.e. blindness on the bug's own axis. | `Fr15SurfaceWitnessTest.kt:458` |
| P3-b | P3 | T9 canary **compiled, not executed**; addendum wording suggests otherwise (ink thresholds are safe: min 689 dark px vs 50). | `reports/FR15_FIX.md:64`; independent poppler probe |
| P3-c | P3 | Legacy T5 still cannot detect a fallback-rect error (single-cell page, geometry-ignoring fake); passes identically before/after fix 2 — KDoc should state the new multi-cell test owns this. | `Fr15SurfaceWitnessTest.kt:142-163` |

**What is closed:** ruling fix 1 (exact formula, one shared helper, no TileGrid/matrix/blank
change) — verified; prior **P1** (fix-3 fallback wrong rect) — closed, with the index reuse
gone, explicit rect, no cache-key collision; ruling fix 3 (T9 canary) — corrected;
ruling witnesses A and B — present, independent, and demonstrably RED on the pre-fix
computation.

**Verdict: PASS_WITH_CHANGES.** The delta is sound and the E2E evidence (independently
re-measured) matches the code. Before merge (both are small, no semantics change): add the
`cropToOriginalRect` JVM witness (P2-b) and fix the MiB/MB strings + add the 4.01/8.01
sweep samples (P2-a), or log P2-a explicitly in `OWED_ITEMS` if the lane wants it after
merge. P3s may ride along. Nothing here blocks the L2 rebase mechanically.

---

# ADDENDUM — independent round-2 verification (same seat, fresh instance, 17:5x UTC)

Scope: re-review of the same delta (`afd321c` content, `DocumentSurface.kt`, witnesses, canary,
`reports/FR15_FIX.md` addendum) with **executed** evidence instead of hand tracing. Read-only in
the worktree; the mutation probe ran in an isolated sandbox copy
(`/home/dev/.pi-web/sandboxes/…`, discarded), never in `wt/fr15z`. `git status` in the worktree is
clean apart from this file.

**Verdict: unchanged — PASS_WITH_CHANGES.** No P0/P1. The findings above (P2-a MiB/MB + sweep gap,
P2-b unwitnessed crop, P3-a/b/c) stand; the one correction below is to the *measured* geometry
quoted in §4, and I add three P3s on the fixed helpers plus a direct numeric confirmation of the
crop math.

## 1. Fix 1 — washed correctly, and the witnesses are empirically RED when it regresses

- Unmutated worktree: `:app:testDebugUnitTest --offline --tests Fr15SurfaceWitnessTest` → **11/11
  green** (XML `tests="11" failures="0"`).
- Mutation run (sandbox copy only): the helper body was reverted to the exact pre-fix pair
  `vTop = (dr.bottom - visBottom)`, `vBottom = (dr.bottom - visTop)` — nothing else changed →
  `witnessA`, `witnessB` (coverage) and `witnessB pixel` **all three FAILED**, the other eight
  green. So the ruling witnesses are genuinely load-bearing, not key-equality tautologies, and the
  shared helper is the single point both paths depend on (`:606`, `:1065`; grep finds no residual
  inline copy anywhere in `app/src`).

**Correction to §4 (measured, not assumed).** An instrumented probe of the witness setup
(`scrolledTwoPageSurface()`) gives `scale=0.909091`, `scroll=(201,290)`, `visibleDoc=330×440` —
not the "scale 1, scrollX=60, scrollY=100" stated above.

| page | doc∩viewport (measured) | correct `visibleUserRect` | pre-fix formula |
|---|---|---|---|
| 0 | y ∈ [290, 400] of [0,400] (partial) | `(201, 0, 110, 531)` | `(201, 290, 400, 531)` |
| 1 | y ∈ [416, 730] of [416,816] (partial) | `(201, 86, 400, 531)` | `(201, 0, 314, 531)` |

Both pages are partially visible (so neither is a vacuous case), the old and new rects differ by
100–290 pt on both pages, and P3-a is confirmed for the right reason (`scrollY=290 ≠ 0` today).
`x` bounds agree old/new only because `dr.left = 0` — the bug is vertical, as diagnosed.

## 2. Fix 2 — crop math verified numerically (P2-b is a witness gap, **not** a defect)

Direct probe of the `internal` helpers with a quadrant-coloured 1024² bitmap (RED/GREEN top,
BLUE/YELLOW bottom), page 500×120 pt:

| case | covering cell | crop | result |
|---|---|---|---|
| orig `(0,3,0,8)` = x[384,500] | `(0,1,0,4)` = x[256,500], clipped width **244** (not 256) | **486×1024**, srcX≈537 | top-left **green**, bottom-left **yellow** ⇒ right half, y-flip correct |
| orig `(0,0,2,8)` on an 800-pt page = y-band 2 (256..384 from top) | `(0,0,1,4)` = y[288,544] | **512×512** | top-left **red**, bottom-left **red** ⇒ upper half, no accidental flip |
| orig `(0,0,0,8)` = full 128 cell | `(0,0,0,4)` | 512×1024 | not identical (`same=false`) — correct, only a full 256 cell can be a no-op |

Both MediaBox-clipped (`cell.width = 244 < 256`) and clean cases map correctly, so the P1 fix is
sound. What is *not* sound is the evidence: the new witness's fake serves a uniform `0xFF404040`
4×4 tile, so any non-empty crop — a 1×1, an offset-0, a transposed crop — would still paint a
non-placeholder pixel and pass. P2-b stands: adopt ~25 lines of the probe above (quadrant bitmap +
the three cases) as the JVM witness.

Two further confirmations: the cropped bitmap comes from `Bitmap.createBitmap(src, …)` (new buffer,
no shared pixels), so the `byteCount` cost model (`:97`) stays honest; and nothing in the cache
reads a tile's pixel dimensions — the only consumers are presence checks (`:147`, `:168`, `:208`)
and the single draw (`:608`), so a cropped tile cannot trip a size assumption.

## 3. New P3s (all small, none blocking)

| # | Finding | Evidence |
|---|---|---|
| P3-d | `coveringFallbackRequest` hard-codes `TileGrid.TILE_PT` (256) instead of `TileGrid.tilePt(FALLBACK_TILE_ZOOM)`, contradicting TileGrid's "single geometry owner" KDoc; silent drift if `DENSE_TILE_ZOOM` ever drops to ≤ 4. | `DocumentSurface.kt:1178-1179` |
| P3-e | `cropToOriginalRect` truncates with `.toInt()` on `srcX/srcY/srcW/srcH`; measured 486 px where 487 is exact ⇒ ≤1 px (0.25 pt) shortfall at the far edge, masked by the dst stretch. `roundToInt` would be exact. | `DocumentSurface.kt:1241-1244` |
| P3-f | `coveringFallbackRequest` reads `transform?.layout?.mediaBoxes` while the caller derived `originalRect` from the captured `t.layout`; same `PageLayout` instance today, but the helper should take the box explicitly. | `DocumentSurface.kt:1154`, `:1178` |
| P3-g | `witnessB` (`:486`) and `witnessB pixel` (`:533`) `continue` on a non-visible page without a counter; only witness A asserts `checked == 2` (`:481`). A future gesture-setup drift could leave both B-witnesses verifying nothing. Add the same counter. | `Fr15SurfaceWitnessTest.kt:470-472`, `:494-495`, `:552` |

## 4. Fix 3 / scope — re-checked, no drift

Canary: per-page MediaBoxes via the production engine, `pageCount == 5` asserted, 3 mid cells per
page at density 8, geometry compared against `TileGrid` (no hard-coded 1024) — sane; thresholds are
canary-loose (one of three cells can satisfy `dark > 50`), which is acceptable for a canary, and
P3-b ("compiled, not executed") remains the honest caveat. Delta touches only
`DocumentSurface.kt` (+ `docRectOf`/`visibleUserRect`/`coveringFallbackRequest`/`cropToOriginalRect`
visibilities), the witness class, the canary and `reports/FR15_FIX.md`; `TileGrid.kt`,
`SurfaceTransform.kt`, `PageLayout.kt`, the matrix and the blank handling are untouched, as the
ruling required.

**Merge condition unchanged:** P2-b (crop witness) + P2-a (MiB/MB strings and the 4.01/8.01 sweep
samples) or an explicit `OWED_ITEMS` entry for P2-a. P3-a…P3-g may ride along.
