# Fix plan: signature/export page geometry

**Status:** implementation-ready after complex plan review amendments (PASS_WITH_CHANGES, P0/P1=0, P2=5); no product code changed  
**Debugger attempt:** `debug-signature-geometry-20261209T145041Z-18510`  
**Plan review:** `reports/REVIEW_SIGNATURE_GEOMETRY_PLAN.md` (PASS_WITH_CHANGES; amendments folded in)  
**Scope:** intermittent visual displacement/mirroring of placed signatures, pen ink, and free text in exported PDFs.

## 1. Verdict and evidence

**Verdict:** the leading hypothesis is confirmed as a real cross-lane geometry bug. The specific BNZ symptom is overwhelmingly consistent with **`/Rotate 180`** (confidence **95%** for BNZ attribution without its bytes; **99%** for the code-level defect). CropBox offsets are a second confirmed defect and can produce translation/clipping. A 180-degree rotation exactly explains a correct in-app placement becoming mirrored about the page centre after export.

1. `core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxDocument.kt:29-46` deliberately exposes the raw, inherited **MediaBox**, explicitly pre-CropBox and pre-`/Rotate`.
2. `app/src/main/java/de/ii/pdfsigner/ui/document/surface/PageLayout.kt:89-97` converts document space to/from raw MediaBox coordinates using only translation and a y flip. There is no rotation or crop transform.
3. `app/src/main/java/de/ii/pdfsigner/ui/document/real/PdfRendererTileSource.kt:42-44` acknowledges that Android `PdfRenderer` bakes rotation and may use CropBox dimensions. Its guard at **293-302** compares only width and height; 180-degree rotation and equal-sized offset CropBoxes pass. At **308** and **376-385**, it then applies an unrotated MediaBox matrix.
4. Consequently, a tap is interpreted in visual renderer space but saved as if it were unrotated raw user space. The in-app overlay uses the same inverse raw-MediaBox assumption (`PageLayout.kt:95-97`), so it appears at the tapped visual point. The saved coordinates themselves are wrong relative to the page's PDF rotation.
5. Flattened export writes those raw coordinates directly: `core/export/src/main/kotlin/de/ii/pdfsigner/export/PageContentBaker.kt:61-64`, **92-93**, and **104**. Editable export likewise writes raw `/Rect`, `/InkList`, and appearance coordinates in `RawCosAnnotations.kt:70-75`, **89**, **143**, and **184-198**. A conforming viewer applies page rotation to this newly added content, causing the mirrored result.
6. `PdfBoxExporter.kt:92-93` and **108** route both export modes through these paths. `SignatureInkProvider.kt` explicitly supplies already transformed **page-user-space** ink; export must not rotate it a second time.

### Why W-4 is the good control

`pdfinfo -f 1 -l 5 -box app/src/androidTest/assets/fw4.pdf` shows every page has `/Rotate 0`, MediaBox == CropBox == `[0 0 611.98 791.97]`. Raw MediaBox space and visual space therefore coincide, so the defective mapping is an identity and `fw4-signed.pdf` is correct. Existing multipage/form export witnesses likewise assert operator coordinates rather than rotated visual placement, so they cannot catch this bug.

### Other causes, ranked

| Rank | Cause | Assessment |
|---|---|---|
| 1 | `/Rotate 180` | Exact BNZ mirroring mechanism; dimension guard is blind to it. |
| 2 | CropBox offset/size differing from MediaBox | Confirmed translation/clipping risk; equal dimensions evade the guard, different dimensions currently return null tiles. |
| 3 | `/UserUnit` | Rare scale/origin mismatch between raw PDF units and renderer points; handle in the same geometry value rather than patching export. |
| 4 | Malformed original content with unbalanced `q/Q` or residual `cm` | Could make appended flattened content inherit a CTM while annotations remain correct. Lower likelihood for signature-only mirroring. Use PDFBox append-with-reset-context and add a witness. |
| 5 | Non-zero MediaBox origin | Already explicitly handled by `PageLayout.kt:89-97`; regression-test it together with crop/rotation, but it is not the leading cause. |
| 6 | Mixed page sizes | Existing stacking supports raw mixed sizes; rotated visual dimensions and per-page crop/UserUnit must now feed layout instead. It does not explain single-page mirroring alone. |

## 2. Deterministic reproduction

Create test-only variants of `fw4.pdf` page 1 (the page used by the good control), retaining the original bytes as the W-4 regression control. Generate them through the existing fixture lane (`fixtures/src/main/kotlin/dev/pdfsigner/fixtures/GenerateFixtures.kt`) or a test fixture builder; check in deterministic outputs and SHA-256 pins. Do not mutate the authoritative `fw4.pdf` in place.

Variants:

- `fw4-r180.pdf`: page 1 `/Rotate 180`, unchanged MediaBox/CropBox.
- `fw4-r90.pdf`, `fw4-r270.pdf`: same, for swapped visual dimensions.
- `fw4-crop.pdf`: MediaBox unchanged, CropBox `[36 48 575.976 719.968]` at rotation 0.
- `fw4-offset-r180.pdf`: non-zero MediaBox origin plus offset CropBox and rotation 180.
- `fw4-mixed-geometry.pdf`: pages with 0/90/180/270, different boxes and sizes, to prove per-page routing.
- `fw4-userunit.pdf`: `/UserUnit 1.5`, if supported by the platform renderer; otherwise retain a pure-geometry JVM witness and document the platform limitation.
- Optional malformed-content witness: original stream with residual `cm` and unbalanced `q`, to verify appended graphics-state isolation.

For the zero-origin 180 fixture with `W=611.976`, `H=791.968`, choose visual renderer point `(X,Y)=(200,300)` measured from the displayed page's top-left. Correct raw PDF placement is:

```
u = W - X = 411.976
v = Y     = 300       // inverse formula below uses v = crop.bottom + Y
```

More explicitly, with crop bottom 0, raw `(u,v)=(411.976,300)`. The current layout returns `(200,H-300)=(200,491.968)`. When a viewer applies 180-degree page rotation, that old point appears at `(411.976,491.968)`, not `(200,300)`: both axes are mirrored.

### Oracle

1. Place the same asymmetric blue signature at the same visual point in the app and both export modes.
2. Render original and exported pages at identical size with Android `PdfRenderer` on emulator-5560. Subtract the original pixels and threshold the new blue ink; compare its centroid, bounds, and asymmetric orientation against the expected visual mask. A centroid-only test is insufficient because centred symmetric ink can hide a 180-degree error.
3. Assert editable and flattened masks agree within rasterization tolerance and that their centroid is within 1 rendered pixel (bounds within 2 pixels) of the app placement projection.
4. Before the fix, `fw4-r180.pdf` must fail at the mirrored location and the original `fw4.pdf` must pass. After the fix, all variants and W-4 must pass.

JVM export witnesses should additionally parse the last appended content stream and annotation `/Rect`/`/InkList`, asserting the exact expected **raw** coordinates. This distinguishes a geometry error from a renderer-only issue without requiring AWT.

## 3. Minimal correct design

### Decision: retain raw PDF user space in state and export; normalize only the shared visual mapping

Do **not** rotate/rewrite source pages and do **not** add a second export-only transform. Existing `DocState`, ink, free text, and signature placements already use raw page user space. The correct fix is to make tap/display conversion use the inverse page transform; then existing raw-coordinate content and annotation export is standards-correct in both modes. Normalizing every source page to `/Rotate 0` would be invasive, risks forms/content/resources, and invalidates saved coordinates.

Introduce one immutable pure-Kotlin `PageGeometry` value in `core/core` containing:

- raw inherited MediaBox;
- effective inherited CropBox (intersected with MediaBox per PDF rules);
- normalized inherited `/Rotate` (0/90/180/270);
- `/UserUnit` (default 1);
- visual display width/height in physical points (swap for 90/270, apply UserUnit);
- forward `userToVisual` and inverse `visualToUser` transforms;
- a normalized display box consumed by layout/tile math.

For CropBox `c`, raw user point `(u,v)`, and visual point `(X,Y)` from the visible page top-left, in raw user units:

| Rotate | user -> visual | visual -> user |
|---|---|---|
| 0 | `X=u-c.left; Y=c.top-v` | `u=c.left+X; v=c.top-Y` |
| 90 | `X=v-c.bottom; Y=u-c.left` | `u=c.left+Y; v=c.bottom+X` |
| 180 | `X=c.right-u; Y=v-c.bottom` | `u=c.right-X; v=c.bottom+Y` |
| 270 | `X=c.top-v; Y=c.right-u` | `u=c.right-Y; v=c.top-X` |

Multiply visual coordinates by UserUnit at the renderer/document-space boundary; divide before these formulas on input. Keep raw PDF coordinates and ink widths in raw units so export needs no UserUnit branch.

### One seam through all consumers

1. `PdfBoxDocument` exposes `pageGeometry(pageIndex)` using PDFBox-resolved inherited values. Keep `mediaBox` as a delegating compatibility API if needed.
2. `RealDocumentSession` carries `List<PageGeometry>` instead of only MediaBoxes.
3. `DocumentSurface.attach` and `PageLayout` consume that list. Document-space page rects use visual dimensions; `docToUser` and `userToDoc` call the shared transforms. Pen strokes, free-text taps, signature placement, overlays, hit-testing, and page jumps then inherit the same mapping.
4. `TileGrid` may remain generic, but it must operate on each geometry's normalized **visual box in y-up PDF-style coordinates** (origin at the visible page's bottom-left; width/height swapped for 90/270), not the raw MediaBox and not `PageLayout`'s y-down document space. `PageLayout` remains the only y-down document-space owner. Cache keys keep their existing `(page,tileX,tileY,zoom)` form; tile indices are computed against the visual box. `PdfRendererTileSource` compares renderer dimensions to the visual page dimensions, and its tile matrix maps the normalized y-up visual box directly to the renderer's y-down display space. This removes both the 180-degree blind spot and the crop offset error. **Before rewriting the dimension guard, an emulator-5560 probe must establish whether Android `PdfRenderer` reports CropBox- or MediaBox-derived dimensions for the crop fixtures; the guard and fixture expectations follow that measured behaviour.**
5. Signature auto-placement and bounds clamping use visible CropBox/visual bounds and convert through `PageGeometry`; do not clamp a visual placement against an unrelated raw MediaBox. Existing placement scale/rotation math remains in raw user space.
6. `PageContentBaker` and `RawCosAnnotations` continue consuming raw coordinates unchanged. The flattened path already uses `PDPageContentStream(document, page, AppendMode.APPEND, true)` (reset context); this is **not** a production change. Keep a malformed `q/Q`/residual-`cm` witness only if the port's parser supports it; do not add rotation to either exporter.
7. Keep a compatibility `PageLayout(List<PdfRect>)` factory that constructs identity geometries for existing fake/unit callers if that minimizes churn; production must use full geometry.

This gives display, placement, pen, free text, signature, editable export, and flattened export one reversible coordinate contract, with no export-only correction that could double-rotate ink.

## 4. Exact implementation/test touch list

### Production

- **Add** `core/core/src/main/kotlin/de/ii/pdfsigner/core/PageGeometry.kt` — boxes, rotation, UserUnit, reversible formulas, visual dimensions.
- `core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxDocument.kt` — extract inherited page geometry.
- `app/src/main/java/de/ii/pdfsigner/ui/document/real/DocumentEngine.kt` — load/carry geometry (currently raw boxes at lines 142-143 and session declaration around 194-197).
- `app/src/main/java/de/ii/pdfsigner/ui/document/DocumentSurface.kt` — attach full geometry (current construction at line 545); update every direct `layout.mediaBoxes`/`docRect` site (including the overlay rect mapping at 974-978) to the normalized visual geometry.
- `app/src/main/java/de/ii/pdfsigner/ui/document/surface/SurfaceTransform.kt` — the single tap/overlay conversion seam; route through `PageGeometry` and add rotated/cropped round-trip witnesses.
- `app/src/main/java/de/ii/pdfsigner/ui/document/fake/FakeTileSource.kt` — consume normalized visual boxes while preserving identity-geometry cache keys.
- `core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxTextRuns.kt` — use the same visual page geometry for text-run extraction.
- `app/src/main/java/de/ii/pdfsigner/ui/document/surface/PageLayout.kt` — visual document space plus shared forward/inverse transforms.
- `app/src/main/java/de/ii/pdfsigner/ui/document/surface/TileGrid.kt` — rename/generalize MediaBox assumptions to normalized display geometry without changing cache semantics.
- `app/src/main/java/de/ii/pdfsigner/ui/document/real/PdfRendererTileSource.kt` — visual dimension guard and matrix.
- `app/src/main/java/de/ii/pdfsigner/ui/document/signature/SignaturePlacementController.kt` and, only if required by its current helper signature, `SignatureGeometry.kt` — crop/visual clamp and auto-placement.
- `core/export/src/main/kotlin/de/ii/pdfsigner/export/PageContentBaker.kt` — no production change (reset-context is already `true`); malformed-content witness only if supported.
- `RawCosAnnotations.kt`, `PdfBoxExporter.kt`, `SignatureInkProvider.kt`: **no coordinate change**; add comments/tests pinning raw-user-space semantics.

### JVM tests

- Add `core/core/src/test/.../PageGeometryTest.kt`: exhaustive 0/90/180/270 corner table, round trips, CropBox offset, non-zero MediaBox origin, UserUnit, mixed dimensions.
- Add/extend `core/pdfbox/src/test/.../PdfBoxDocumentSourceTest.kt`: extraction of inherited/rotated/cropped/UserUnit metadata from fixtures.
- Extend `PdfRendererTileSourceTest.kt`: correct visual dimensions/matrix for every rotation and offset crop; remove the assumption that rotation/crop mismatch is an acceptable permanent null policy.
- Extend `PageLayout`/surface/signature/free-text JVM witnesses: visual taps map to expected raw points and overlays round-trip for all variants.
- Extend `FlattenedExportWitnessTest.kt` and `EditableExportWitnessTest.kt`: raw operator/annotation coordinates for rotated/cropped fixtures, both modes, ink + free text + signature; malformed q/Q/CTM witness if supported by the port.
- Extend `SessionCodecRoundTripTest.kt`: pre-fix payload remains byte/value compatible and positions are not migrated.
- Run all existing W-4 and R3 regression suites; no expected pixel or coordinate changes for identity geometry.

### Emulator E2E on emulator-5560

Add rotated/cropped assets under `app/src/androidTest/assets/` and an E2E that opens each, taps a known asymmetric signature target, exports both modes, renders via `PdfRenderer`, and applies the blue-mask oracle. Include original `fw4.pdf`, mixed pages, app/editable/flattened visual agreement, save/reopen session, and offline sharing. No network or added Android permission is needed.

## 5. Acceptance criteria

- For every rotation, CropBox offset, non-zero MediaBox origin, mixed page size, and supported UserUnit fixture, a visual tap round-trips to raw user space within 0.01 raw units (apart from documented float/render rounding).
- The signature, pen ink, and free text remain at the same visual location and orientation in app, editable export, and flattened export; asymmetric blue-mask checks pass on emulator-5560.
- The BNZ-shaped 180 case no longer mirrors; the original W-4 control and all R3/existing export/session tests remain green.
- No blank tiles occur solely because a page is rotated or cropped; renderer dimensions are checked against visual geometry.
- Flattened appended content cannot inherit a prior graphics-state CTM in the reset-context witness; editable and flattened geometry agree.
- No network dependency, new permission, external signing service, or change to offline/release-signing constraints.

## 6. Sessions, delivered APK, and old exports

- **Session schema stays compatible; legacy rotated-page placements need re-placement.** Saved positions and ink snapshots remain raw PDF user space and load byte/value-identically, with no schema migration. However, on rotated/cropped pages the old app stored the un-rotated visual mirror; after the fix those legacy raw coordinates will display at the mirrored location (matching their already-wrong export). Identity-geometry sessions are unaffected. Add a legacy-180 witness that documents this honestly; do not silently rotate stored coordinates. Users must re-place signatures/ink on affected rotated pages.
- The delivered APK can be replaced by a normal signed update using the existing offline release-signing process; stored sessions/placements survive. Do not rotate saved placements during upgrade.
- Already exported bad PDFs are immutable artefacts. Do not heuristically rewrite them or attempt to identify mirrored signature operators. Reopen the original source/session in the fixed app and export again. If only the bad flattened PDF remains, manual replacement is required; its original placement intent is not reliably recoverable.
- Add a short changeset note: rotated/cropped-page placement fixed; no user action needed for saved sessions, but previously affected exports must be regenerated.

## 7. BNZ metadata request (only if residual behaviour remains)

Extract page 5's effective/inherited `/MediaBox`, `/CropBox`, `/Rotate`, `/UserUnit`, plus page content stream `q/Q` balance and any unbalanced/residual `cm`; also record the page's rendered width/height. With the client's permission, retain only this metadata, not statement personal data. Example inspection: `pdfinfo -f 5 -l 5 -box file.pdf`, followed by a PDF parser dump of page 5 dictionaries and content tokens (not screenshots alone).

The fix and tests should proceed now with the synthetic fixtures above. BNZ bytes are not required to fix the proven transform defect. Request the original only if synthetic 180/crop fixtures pass after the fix but BNZ still fails; then compare its metadata against the matrix and investigate residual CTM or producer-specific malformed content.

## 8. Routing

- **Non-visual implementation:** `sipgate/Amazon-FMR/Ergo` (core geometry, PDFBox extraction, renderer/layout plumbing, export isolation, tests).
- **Complex code/plan review:** `my/China-Deepseek-v4-pro`, author-independent, with the corner formulas and both export modes in scope.
- **UI/visual acceptance:** `my/China-GLM5.4` only if visible pixels/composition change; geometry correctness itself is covered by automated render oracles.
- Preserve offline operation, zero new permissions, deterministic fixtures/custody hashes, and existing release-signing boundaries. No Gradle/emulator run was performed during this read-only diagnosis.
