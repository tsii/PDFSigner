# FR0 — L0 REPRODUCTION-HARNESS report (attempt 2)

- **Base:** `702651c` (branch `lane/fr0-harness`, worktree `wt/l0`; attempt 1 aborted
  before writing anything — this attempt started from a clean tree at the same commit).
- **Deliverable:** `app/src/test/java/de/ii/pdfsigner/Fr78910HarnessTest.kt` — fail-before
  REPRODUCTION tests for the four client defects FR-7..FR-10, mirroring the FR-1..FR-6
  harness patterns (real-UI `dispatchTouchEvent` witnesses from `FrPlaceEditWitnessTest`;
  production-source pins from `FRAppWiringWitnessTest` for composition-level contracts —
  `:app` unit tests run Robolectric with app resources OFF, so Compose compositions
  cannot be driven there; the source pin is the established pattern for those seams).
- **Gate:** `./gradlew --offline :app:testDebugUnitTest`
- **Full-suite result on 702651c:** `237 tests completed, 4 failed` — the failures are
  EXACTLY the expected RED set below; all 233 pre-existing tests stay green.

## Expected RED set (all four observed RED on 702651c)

### 1. `FR-7 - the ghost paints only on the document area, never inside the sheet input-field bounds` → pins **FR-7**

Real-UI reproduction: places a free-text item low on the page, then — while the S06 editor
is open — really zooms (real 2-finger pinch, span ≥ 4×`scaledMinimumScalingSpan`, the S06
fall-through regime) and pans the page so the selected item's ghost rect lands inside the
sheet band. The sheet input-field bounds are derived from the masters/`:ui` geometry
(sheet top = screenH − `FreeTextSheetHeight` 276 dp; field = sheet top + 64 dp … +52 dp =
`FieldEditorHeight`). Acceptance pin (source pin on the ghost PAINT site in
`ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/S06FreeText.kt`): the ghost draw site must
clip/bound the ghost to the document area and be ime-aware (the IME-lifted sheet's field
band must stay ghost-free).

Actual result (trimmed):
```
java.lang.AssertionError: FR-7: the ghost must be clipped/bounded to the document area and must
exclude the IME-lifted sheet's input-field bounds [1708.0..1760.0 dp]; reproduced: the ghost rect
(214.41553,2592.2224..274.41553,2681.1804) lands in the sheet band and the paint site draws it
unclipped above the sheet — got:
previewState?.let { p -> Box(Modifier.offset(p.offsetX, p.offsetY).size(p.width, p.height)) { … } }
```
(Green once the ghost paint site is constrained to the document area, excluding the
sheet — including the IME-lifted band. A state-level clamp fix would need the pin amended
together with FR-9's rect fidelity, which requires the ghost rect to stay the final item's
rect — paint-level clipping is the shape that satisfies both.)

### 2. `FR-8 - after resizeSelectedFreeText the next recomposed ghost carries the new size and scaled text` → pins **FR-8**

Real-UI + production-cache model: the production wiring is
`previewState = remember(graph.surfaceFrame) { graph.freeTextPreviewState() }`
(`PdfSignerApp.FreeTextHost`); a free-text size change does NOT bump `surfaceFrame`, so the
remembered ghost stays at the old size/rect. The test captures key + value, performs
`resizeSelectedFreeText(+6)` through the real graph, models the NEXT recomposed
previewState under exactly that remember semantic, and asserts it carries the new sizePt,
the resized frame rect and the proportionally scaled text em (same computed seam as the
final overlay, `freeTextItemTextPx` = fontSizePt × transform.scale).

Actual result (trimmed):
```
java.lang.AssertionError: FR-8: the NEXT recomposed ghost must carry the new sizePt (stale
remember(graph.surfaceFrame) cache: before=11 pt, recomposed=11 pt, item=17 pt) expected:<17> but was:<11>
```
(Green once the recomposition cache covers size changes — e.g. the invalidation key
includes the selected item / a resize bump — so the recomposed ghost is recomputed.)

### 3. `FR-9 - in the activated flow the ghost rect and text style equal the final overlay through the same seam` → pins **FR-9**

Real-UI: places + commits an item, then ACTIVATES it by a real tap (OW-88 free-text-first
hit order) and asserts the rect fidelity half at the pure seam — ghost rect == final item
rect (`freeTextFrameRectFor`), all four edges + text + size (these PASS today, pinning the
activated flow). The text-style half is RED: the ghost renders the master-default 17 sp
`FreeTextItemTextStyle` (the ghost call site passes no style) while the final overlay
scales its style through `freeTextItemTextPx` → sp. Pin (source pin on
`PdfSignerApp.FreeTextHost`): the ghost must be fed the seam-computed text style.

Actual result (trimmed):
```
java.lang.AssertionError: FR-9: the ghost's text style must be derived through the SAME computed seam
as the final overlay's ([AppGraph.freeTextItemTextPx] → sp): today the ghost paints the master-default
17 sp (17.0px) while the final overlay renders 19.957142px at the current zoom — FreeTextHost must feed
the ghost the seam-computed text style (as FreeTextFrameOverlay does for the final item); got:
FreeTextScreen( … no textStyle anywhere … )
```
(Green once the S06 ghost path carries the seam-derived text style — same source the final
item frame renders, so the activated-flow ghost matches the final overlay rect AND text.)

### 4. `FR-10 - a corner-handle drag on a re-activated placement drives beginRescale-rescaleBy` → pins **FR-10** (the REAL defect)

Real-UI: the production resume flow (insert → Done → tap re-activates the S04b edit), then
a REAL drag starting ON the top-right corner handle of the placement frame
(`SignatureGeometry.placedBounds` → screen) dragged outward. The handle pointer input must
drive `SignaturePlacementController.beginRescale` → `rescaleBy` (the placement's scale must
grow). Today the corner handles in `ui/chrome/PlacementFrame.kt`
(`SignaturePlacementFrame`) are visual-only `drawBehind` circles with no pointer input, so
the drag reaches the MOVE path instead.

Actual result (trimmed):
```
java.lang.AssertionError: FR-10: a drag on the corner handle must RESCALE the placement (handle pointer
input → beginRescale/rescaleBy); the handles are visual-only today — the drag moved the draft
(position PdfPoint(x=150.0, y=650.0) → PdfPoint(x=227.1654, y=705.11816)) and the scale stayed 1.0
```
Note: per `reports/FR10_DIAG.md` (prior finding) the resume→pinch rescale path is INTACT
and stays pinned green by `FrPlaceEditWitnessTest` W-EDIT; this test pins the missing
handle path. Green once a corner-handle drag rescales the active placement — i.e. the
handle pointer input reaches `beginRescale`/`rescaleBy` (a view-level handle hit-test in
the S04b input router turns this witness green directly; a Compose-level handle wiring
must produce the same observable effect on the placement state).

## Harness notes

- No production file was touched; no fix was made; nothing merged. The probe used to
  calibrate the harness geometry was removed before the gate run.
- Robolectric density in this sandbox is 1.0, so dp == px in the derived numbers.
