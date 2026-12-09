# COMPLEX CODE REVIEW — signature geometry implementation (narrow retry)

**Commit:** `35e94b1` (`fix: map rotated/cropped page geometry through one visual seam`)
**Reviewer seat:** Complex code review (author-independent, fresh retry)
**Scope:** read-only product code + targeted `git show --stat`/`git diff`. No Gradle/emulator/find. External JAR bytecode NOT verified.

## Verdict: PASS_WITH_CHANGES — P0 0 / P1 0 / P2 3 / P3 2

Implementation matches the reviewed plan and its amendments. The shared `PageGeometry`
seam is coherent, the corner formulas are correct, raw coordinates stay raw in state and
both exporters, and the two export-side defects (reset-context, `/AP` BBox) are real
changes pinned by witnesses. Findings below are portability/verification gaps, not
defects in the fixed mapping.

---

## Assessment by area

### 1. Formulas / axis conventions — CORRECT
`PageGeometry.userToVisual`/`visualToUser` match the plan table for all four rotations.
Independently re-derived:
- 0: `X=u−c.left, Y=c.top−v` / `u=c.left+X, v=c.top−Y` ✔
- 90: `X=v−c.bottom, Y=u−c.left` / `u=c.left+Y, v=c.bottom+X` ✔
- 180: `X=c.right−u, Y=v−c.bottom` / `u=c.right−X, v=c.bottom+Y` ✔
- 270: `X=c.top−v, Y=c.right−u` / `u=c.right−Y, v=c.top−X` ✔

90↔270 orientation is the one convention-sensitive pair; correctly mitigated by the
asymmetric-ink orientation oracle (not centroid-only). `visualBox` is normalized y-up
(`left=0,bottom=0,right=visualWidth,top=visualHeight`) with width/height swapped for
90/270 — consistent with `TileGrid` and the renderer matrix.

### 2. Raw-vs-visual mapping — CORRECT
`PageLayout.mediaBoxes` stays RAW (compatibility); `visualBoxes` drives `docRect`/page
sizes. `docToUser` passes `(docX, docY−pageTop)` straight to `visualToUser`;
`userToDoc` takes `userToVisual` directly. `SurfaceTransform` production code is
unchanged and routes through `PageLayout.docRect`/`docToUser`/`userToDoc`, so the single
tap/overlay seam inherits the fix with no direct edit — verified by grep: no remaining
`layout.mediaBoxes`/raw-MediaBox consumers in layout/overlay/tile math.

### 3. CropBox / rotation / UserUnit — CORRECT (with one portability caveat, P2-1)
`effectiveCrop` intersects crop with media (disjoint → mediaBox fallback); rotation
normalizes to quadrants (non-quadrant → 0); UserUnit validated `>0` and retained as
metadata only. The UserUnit fallback (visual geometry uses raw crop units) is justified
by the emulator-5560 probe and self-consistent: export keeps raw coords, conforming
viewers scale annotations with the page. Documented honestly.

### 4. Renderer guard / matrix — CORRECT, guard is probe-pinned (P2-1 below)
`tileMatrixValues` maps the normalized y-up visual tile into renderer top-left/y-down
space with a single y-flip; hand-checked the top-left→(0,0) and bottom-right→(w,h)
invariants — correct. Guard compares `page.widthPt/heightPt` against
`visualWidth/visualHeight` (crop-rotated raw) with 1 pt tolerance, covering the
probe-measured int-truncation of the renderer dims.

### 5. Signature auto-anchor / raw clamp — CORRECT
`autoPlacementPoint(geometry)` keeps the identity fast-path (bit-identical to pre-fix),
otherwise computes the visual bottom-third centre (`visualHeight·5/6`) and round-trips to
raw. `clampInsidePage` clamps raw `placedBounds` against the raw MediaBox — correct for
export; auto-anchor is inside crop by construction. (Cropped-margin drag gap → P3-1.)

### 6. Reset-context 5-arg change — REAL, witness-pinned
`PageContentBaker` now uses `PDPageContentStream(doc, page, APPEND, true, true)`; the
4-arg `true` was `compress`, not reset-context (correctly identified against the port
source). The witness asserts the saved `q` stream + appended stream's leading `Q`, and no
`cm` leak. Not bytecode-verified here, but pinned by the green JVM witness. Low residual
risk.

### 7. `/AP` BBox `[0,0,w,h]` change — CORRECT
Operators are relative to the `/Rect` lower-left; BBox origin was previously the same raw
lower-left (double translation → clipped appearance). Now `setBBox(PDRectangle(0,0,w,h))`
with raw `/Rect`/`/InkList`/operators unchanged. Both ink and free-text paths consistent;
editable E2E wraps the real exported `/AP` with the BBox→Rect matrix and renders it.

### 8. Session / legacy behavior — CORRECT
No migration; raw rotated-page values load byte/value-identically and display mirrored
(matching their already-wrong export). Witness documents the shift and required
re-placement. Identity sessions unaffected. Matches plan amendment #1.

### 9. Test oracle quality — GOOD
`PageGeometryTest` (exhaustive corner table, plan-180 example, crop/nonzero-origin/UserUnit
round trips), `RotatedPageGeometryWitnessTest` (layout/SurfaceTransform/TileGrid/Fake/
auto-anchor/raw-clamp/legacy-180), `PdfRendererTileSourceGeometryTest` (guard, matrices,
UserUnit fallback, media-vs-crop mismatch), `RotatedExportWitnessTest` (raw coords both
modes, geometry survival, BBox/Rect, q/Q isolation, mixed routing), and
`SignatureGeometryE2ETest` (asymmetric blue mask: centroid ≤2.5 px, bounds ≤3 px, IoU ≥0.72,
4×4 orientation ≤0.06; W-4 control; mixed pages; save/reopen; real `/AP` rasterization).
Orientation check makes a 180 flip non-passing — the right call.

### 10. Regression / missed caller scan — NONE FOUND
`DocumentEngine`/`RealDocumentSession`, `DocumentSurface.attach` (3-arg + 2-arg compat),
`AppGraph` (full geometry + raw MediaBox clamp), `FakeTileSource`, `PdfBoxTextRuns`,
`TileGrid` all consume the seam consistently. Identity geometry keeps cache keys
`(page,tileX,tileY,zoom)` and identical pixels. No stale raw-MediaBox caller remains in
layout/overlay/tile math.

---

## Findings

### P2-1 — Crop-dimension guard is pinned to Android 17 / emulator-5560 only
`PdfRendererTileSource.render` returns null (`OUTCOME_DIMS`) whenever the renderer page
dims differ from `visualWidth/visualHeight`. This is correct on the probed Android 17
(CropBox-derived dims, UserUnit ignored), but the plan itself (amendment #5) flagged that
older Android versions may report **MediaBox-derived** dims. On such a device a cropped
(or UserUnit-honoring) page now renders **blank** instead of mis-mapped — a safe-fail but
a visible regression for cropped PDFs. The honest-null is defensible, but unverified
platforms degrade.
**Required change:** add a defensive non-null fallback for the crop case (render with a
MediaBox-space matrix + a warning log) OR gate the null on a verified platform/version and
probe at least one non-17 Android before release. Document the chosen policy in
`RendererDocument` KDoc.

### P2-2 — `PdfBoxTextRuns` rotated/cropped mapping is unpinned by a glyph witness
The change assumes `PDFTextStripper`'s adjusted top-down `y` is measured from the visual
**crop** top-left in raw units, so `visualToUser(left, topDownY)` is exact. No JVM witness
embeds a real glyph at a known raw position on `fw4-r180`/`fw4-crop` and asserts
`runsOn(0)` returns the expected raw rect. If the stripper's origin is MediaBox-based (not
crop-based), text-run rects on cropped pages are offset. Functionally low-stakes
(nearest-run metric), but a newly claimed capability.
**Required change:** add a `PdfBoxTextRuns` witness with a known text on a rotated and a
cropped fixture asserting the extracted raw rect; adjust the mapping if the stripper origin
differs.

### P2-3 — `clampInsidePage` clamps to raw MediaBox, not effective CropBox
For a cropped page the clamp permits ink in the cropped-out MediaBox margin (invisible but
export-legal). This matches the plan-review ruling that raw MediaBox clamp is correct and
must not switch to visual bounds, so it is not a defect — but manual drag can commit a
placement the user cannot see.
**Required change:** either clamp to the effective CropBox for placement (`pageGeometry.
cropBox`) while keeping export raw, or document the cropped-margin gap explicitly in the
`clampInsidePage` KDoc and confirm it is accepted behavior.

### P3-1 — `SignatureGeometry.autoPlacementPoint(mediaBox)` raw overload remains public
It is only a legacy/identity fast-path, but a future caller passing a raw MediaBox on a
rotated page would silently get the wrong (pre-fix) anchor. Consider marking it
`internal`/deprecated or adding a KDoc warning.

### P3-2 — E2E "app" overlay is a re-implementation, not the production overlay
`drawAppSignature` draws the placed strokes with a `Canvas` using `userToVisual` and
averaged widths. It validates export-vs-geometry agreement, not the production overlay's
own rendering path. Acceptable for geometry, but not evidence of the production
overlay/instrumentation; note this in the test KDoc.

---

## Required changes (exact)

1. `PdfRendererTileSource.kt` — replace hard-null crop mismatch with a fallback matrix +
   warning (or version-gate), and document the cross-version policy.
2. Add `PdfBoxTextRuns` rotated/cropped glyph witness; fix mapping if stripper origin
   differs from crop top-left.
3. `SignaturePlacementController.clampInsidePage` — clamp to `pageGeometry.cropBox` (or
   explicitly document MediaBox-margin placement).
4. Annotate `SignatureGeometry.autoPlacementPoint(mediaBox)` as compatibility-only.
5. Note the E2E overlay caveat in its KDoc.

## Not verified (flagged, not failures)
- Port `PDPageContentStream` 5-arg reset-context semantics (witness-pinned, bytecode
  unverified here).
- `PdfRenderer` dim derivation on Android versions other than 17 (P2-1).
