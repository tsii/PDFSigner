# IMPLEMENTATION — rotated/cropped-page signature geometry

**Attempt:** `geomfix-impl-01`  
**Branch/worktree:** `fix-signature-geometry` in `/home/dev/PDFSigner/wt/fix-signature-geometry`  
**Base:** `48e7ace`  
**Commit:** `09be82e` (follow-up; base implementation `35e94b1`)  
**Status:** complete; production + tests committed; this report is intentionally uncommitted.

## Follow-up review fixes (commit `09be82e`)

`reports/REVIEW_SIGNATURE_GEOMETRY_IMPL.md` returned PASS_WITH_CHANGES (P2×3, P3×2). All were implemented (not documentation-only):

1. **P2-1 renderer portability.** `PdfRendererTileSource` now classifies each renderer page as crop-space, media-space, or neither. Crop-space keeps the Android-17 direct matrix. MediaBox-derived renderers use a `PageGeometry`-derived MediaBox-space fallback matrix (`mediaVisualBox` + `visualToMediaVisual`) and log `renderer_media_space_fallback`; genuinely different dims still safe-null. JVM tests cover both dim hypotheses, the fallback matrix, and the neither case. Policy (including the dimension-only equal-size-offset ambiguity and unsupported UserUnit-scaled dims) is documented in `RendererDocument`/`PdfRendererTileSource` KDoc. A second platform was probed: **API 34** (`reports/signature_geometry_probe_api34.json`) also reports crop-derived raw dims; the media-derived fallback remains JVM-simulated because the available AVDs match the crop hypothesis.
2. **P2-2 real-glyph text witness.** `PdfBoxTextRunsGeometryTest` + `TestPdfs.glyphPage` place a real 20 pt Helvetica glyph at a known raw baseline. The witness proved the port's adjusted `xDirAdj`/`yDirAdj` are CropBox-relative top-left/y-down in the **unrotated** frame; `PdfBoxTextRuns` now maps through a rotation-0 crop frame, so the raw run rect is invariant across 0/90/180/270 and crop offsets. Free-text KDoc updated.
3. **P2-3 raw CropBox clamp.** `SignaturePlacementController.clampInsidePage` now uses `pageGeometry.cropBox` (effective raw crop), with the legacy `pageMediaBox` fallback only when no geometry is wired. Export remains raw. Tests pin crop-edge clamps, cropped-margin taps, and rotated crop clamps.
4. **P3-1/P3-2.** The raw `autoPlacementPoint(mediaBox)` overload is `@Deprecated(WARNING)` and documented identity-only; the E2E class KDoc now states the app overlay is a geometry re-implementation, not production-overlay instrumentation.

## Root cause and design

Raw inherited MediaBox coordinates were used as if they were the renderer's rotated/cropped visual space. `PageLayout`/`SurfaceTransform` therefore stored the unrotated visual mirror, and both exporters wrote that wrong raw point. The fix keeps **raw PDF user space in sessions and both exporters** and changes only the shared visual mapping:

- New immutable `PageGeometry` (`core/core`) with raw MediaBox, effective inherited CropBox (intersected with MediaBox), normalized `/Rotate`, `/UserUnit`, exact plan 0/90/180/270 `userToVisual`/`visualToUser` formulas (visual = visible page **top-left, y-down**) and a normalized **y-up** `visualBox` for tile/renderer math.
- `PdfBoxDocument.pageGeometry()` is the single extraction seam (also used by `PdfBoxTextRuns`); `mediaBox()` keeps raw compatibility semantics.
- `PageLayout` keeps `mediaBoxes` RAW and adds `visualBoxes`. Doc space is y-down: `docToUser` passes `(docX, docY-pageTop)` directly to `visualToUser`; `userToDoc` takes `userToVisual` directly. `docRect`/page sizes use visual boxes.
- `DocumentEngine`/`RealDocumentSession`, `DocumentSurface.attach`, all direct `mediaBoxes`/`docRect` sites, `TileGrid`, `FakeTileSource`, `PdfRendererTileSource` and `PdfBoxTextRuns` consume the normalized visual geometry. Identity cache keys `(page,tileX,tileY,zoom)` and the two-argument fake/unit compatibility constructors are preserved.
- Signature auto-placement is the visible bottom-third centre converted visual→raw. Raw ink-bounds clamping is unchanged and still uses the raw MediaBox. Legacy rotated-page raw values are not migrated (witness documents the mirrored display and required re-placement).
- No export-only rotation was added. `PageContentBaker`/`RawCosAnnotations` still write raw operator/annotation coordinates.

## First emulator probe (before the guard)

`reports/signature_geometry_probe.json` (emulator-5560, Android 17, `GeometryProbeInstrumentedTest`):

| Asset | Rotation / crop / UserUnit | Renderer page size | Interpretation |
|---|---|---|---|
| `fw4.pdf` | 0, crop=media, 1 | 611x791 | raw crop, control |
| `fw4-r90.pdf` | 90 | 791x611 | rotated raw crop |
| `fw4-r180.pdf` | 180 | 611x791 | rotation invisible to dimensions |
| `fw4-r270.pdf` | 270 | 791x611 | rotated raw crop |
| `fw4-crop.pdf` | 0, crop 539.976x671.968 | 539x671 | **CropBox-derived**, not MediaBox |
| `fw4-offset-r180.pdf` | 180, offset crop | 539x695 | crop-rotated raw |
| `fw4-userunit.pdf` | UserUnit 1.5 | 611x791 | **UserUnit ignored** |

Consequences implemented: visual/layout/tile geometry uses `cropRotatedRaw` (never multiplied by UserUnit); the renderer guard compares against the same raw crop-rotated size with the existing 1 pt tolerance. UserUnit is extracted and retained as metadata only; raw export coordinates are unaffected and scale with page content in conforming viewers. The probe test and SHA-pinned fixtures are committed (`app/src/androidTest/assets/sha256sum`, generator `tools/generate_geometry_fixtures.py`).

## Additional export defects found by the new witnesses

1. **Reset context was not actually enabled.** The port's 4-arg `PDPageContentStream(doc, page, AppendMode.APPEND, true)` boolean is `compress`, not reset-context (verified in the 2.0.27.0 source). The plan/review premise was wrong. `PageContentBaker` now uses the 5-arg overload `(APPEND, true, true)`. A malformed original stream with unbalanced `q` and residual `cm` proves the prepended `q` stream and appended stream's leading `Q` isolate our raw operators. This is a real change, not a no-op.
2. **Editable `/AP` BBox was double-translated.** `RawCosAnnotations` wrote appearance operators relative to the `/Rect` lower-left but set the form BBox origin to that same raw lower-left, so a conforming viewer maps the BBox onto the Rect and clips the appearance away. BBox is now `[0,0,width,height]`; raw `/Rect`, `/InkList` and appearance operator coordinates are unchanged. The emulator editable oracle renders the actual exported `/AP` streams (Android `PdfRenderer` itself does not rasterize `/Annots`).

## Files (production)

- `core/core/.../PageGeometry.kt` (new)
- `core/pdfbox/.../PdfBoxDocument.kt`, `PdfBoxTextRuns.kt`
- `app/.../real/DocumentEngine.kt`, `PdfRendererTileSource.kt`, `RendererDocument.kt`
- `app/.../DocumentSurface.kt`, `surface/PageLayout.kt`, `surface/TileGrid.kt`, `surface/SurfaceTransform.kt` (tests; production conversion already flowed through `PageLayout`)
- `app/.../fake/FakeTileSource.kt`
- `app/.../signature/SignatureGeometry.kt`, `SignaturePlacementController.kt`
- `app/.../ui/app/AppGraph.kt`
- `core/export/.../PageContentBaker.kt`, `RawCosAnnotations.kt`
- Fixtures/probe: `app/src/androidTest/assets/fw4-*.pdf`, `sha256sum`, `tools/generate_geometry_fixtures.py`, `reports/signature_geometry_probe.json`

## Tests added

- `core/core`: `PageGeometryTest` — all-rotation corner table, plan 180 example, crop/nonzero-origin/UserUnit round trips, visualBox, rotation normalization.
- `core/pdfbox`: inherited MediaBox/CropBox/Rotate + page-level UserUnit extraction; raw `mediaBox()` compatibility.
- `app` JVM: `RotatedPageGeometryWitnessTest` (layout/doc space, SurfaceTransform, TileGrid/Fake identity+rotated, auto-anchor, raw clamp, legacy-180 shift) and `PdfRendererTileSourceGeometryTest` (crop-rotated guard, UserUnit fallback, matrices).
- `core/export`: `RotatedExportWitnessTest` — both modes raw ink/free-text/signature coordinates, geometry survival, UserUnit metadata, AP BBox/raw Rect, malformed q/Q/residual-cm reset-context witness, mixed-rotation routing.
- `core/session`: legacy raw rotated-page placement round-trips byte/value-identical, no migration.
- `app` androidTest: `GeometryProbeInstrumentedTest`; `SignatureGeometryE2ETest` — asymmetric blue signature at the same visual point, app vs editable real `/AP` vs flattened, W-4 control, all rotated/cropped variants, mixed pages, save/reopen; centroid/bounds/IoU/4x4 orientation oracle.

## Gate results (all EXIT 0)

| Command | Result |
|---|---|
| `./gradlew :core:test` | 11 tests, 0 failures |
| `./gradlew :pdfbox:test` | 56 tests, 0 failures |
| `./gradlew :export:test` | 18 tests, 0 failures |
| `./gradlew :session:test` | 44 tests, 0 failures |
| `./gradlew test` | all module JVM tests green (forms 64, font 65, freetext 36, ui 112, ink composite included) |
| `./gradlew :app:testDebugUnitTest` | 401 tests, 0 failures |
| `./gradlew :app:testReleaseUnitTest` | 401 tests, 0 failures |
| `./gradlew :app:frHarnessTest` | 10 tests, 0 failures |
| `./gradlew :app:frHarnessReleaseTest` | 10 tests, 0 failures |
| `./gradlew :app:connectedDebugAndroidTest` | 13 tests, 0 failures (incl. probe + geometry E2E) |
| `./gradlew :pdfbox:connectedDebugAndroidTest` | 4 tests, 0 failures |
| `./gradlew :app:assembleDebug` | APK `app-debug.apk`, sha256 `a089547c32b712c0bd55aeef28104fc4e5d9986e3b3a6235e294ff0716f7aaf3` |
| `./gradlew :app:assembleRelease` | `app-release-unsigned.apk`, sha256 `de0dc112ba566cf279f0942989b580aabf828129d444e715d62f4aecf1972ae1` |

Final follow-up runs: `test :app:frHarnessTest :app:frHarnessReleaseTest :app:assembleDebug :app:assembleRelease` → `BUILD SUCCESSFUL`; `:app:connectedDebugAndroidTest :pdfbox:connectedDebugAndroidTest` → `BUILD SUCCESSFUL` (13 + 4 tests). One earlier connected run hit the pre-existing `InkSurfaceInstrumentedTest` 1 ms timing flake (4.35 ms); the immediate rerun was green, with no source change.

Logs: `reports/fix_signature_geometry/` (ignored `*.log`).

## Remaining risks / honest notes

- **Legacy rotated sessions:** raw values survive, but the fixed mapping displays old `/Rotate 90/180/270` placements mirrored (matching their previously wrong export). They must be re-placed; no silent migration. Identity sessions are unaffected.
- **UserUnit:** Android 17 and 34 `PdfRenderer` ignore it, so visual/layout/tile geometry uses raw crop units as the safe fallback. UserUnit-scaled renderer dims are treated as an unsupported space (safe null). If a future platform honors UserUnit, the renderer/layout boundary must be revisited; raw exports remain correct.
- **MediaBox-derived renderer fallback:** verified by JVM tests, not by a physical older device (API 34 also reports crop dims). A same-size offset CropBox is dimension-ambiguous; the crop path is used, matching measured Android 17/34 behavior.
- **Editable oracle:** `PdfRenderer` does not rasterize annotation appearances. The E2E wraps the actual exported `/AP` streams into page content with the PDF BBox→Rect matrix before rendering; JVM witnesses additionally pin `/Rect`, `/InkList`, `/AP` BBox and raw operator coordinates.
- **`/Rotate` normalization:** non-multiple-of-90 values fall back to 0 (documented in `PageGeometry`).
- **Already exported bad PDFs:** not modified; regenerate from source/session.
- Release APK is unsigned by design in this environment; signing remains the existing offline release process.

## Visual acceptance

No separate UI/UX design-board acceptance is needed: there is no composition/chrome change, and the visible geometry is covered by the emulator pixel oracle (including asymmetric orientation and W-4 control). A human visual sanity check of a rotated-page export is optional release evidence, not a substitute for the automated oracle.

---

## Follow-up fixes — review P2-1..P2-3 / P3 (commit `09be82e`)

**Attempt:** `geomfix-followup-01` (start 2026-12-09T16:44:18Z)  
**Commit:** `09be82e` (`fix: close signature geometry review gaps (P2-1..3, P3)`)  
**Base:** `35e94b1`. Production + tests committed with explicit paths; this report remains
uncommitted as required.

### P2-1 — renderer portability (crop-derived vs MediaBox-derived dims)

- `PdfRendererTileSource` now classifies the platform renderer per page: crop-rotated
  raw dims keep the probed Android-17 direct visual matrix; MediaBox-rotated raw dims
  use a defensive **MediaBox-space fallback matrix** derived from `PageGeometry`
  (`mediaVisualBox` + `visualToMediaVisual`) and emit the warning event
  `renderer_media_space_fallback`; dims matching neither hypothesis still safe-fail to
  null. Crop match is preferred when both coincide.
- JVM/Robolectric witnesses cover BOTH hypotheses for rotations 0/90/180/270, the
  fallback corner mapping, the neither-dims null case, and `PageGeometryTest` pins the
  crop→media visual translation.
- KDoc in `RendererDocument` and `PdfRendererTileSource` documents the cross-version
  policy. A real API-34 AVD probe (`reports/signature_geometry_probe_api34.json`) was
  also run: it reports CropBox-derived raw dims like Android 17. The MediaBox-derived
  branch is therefore JVM-simulated only — no MediaBox-derived physical/virtual device
  is claimed.

### P2-2 — real-glyph `PdfBoxTextRuns` witness and mapping fix

- New `PdfBoxTextRunsGeometryTest` uses a hand-written real-glyph fixture
  (`TestPdfs.glyphPage`): one 20 pt Helvetica `Tj` at known raw baseline (150, 600).
  It asserts the extracted RAW rect (150, 600)-(217.8, 611.56) on unrotated, cropped,
  and 0/90/180/270 cropped fixtures. PDFTextStripper may split one `Tj` into several
  `writeString` callbacks, so the witness checks concatenated text + union rect.
- The witness exposed a real mapping defect: `xDirAdj`/`yDirAdj` are CropBox-relative
  top-left/y-down in the **UNROTATED** frame (the port subtracts crop lower-left;
  `TextPosition` does not apply page `/Rotate`). `PdfBoxTextRuns` now maps through a
  rotation-0 frame with the same effective crop; using the rotated visual frame moved
  runs on rotated pages. The stale free-text "unrotated only" caveats were updated.

### P2-3 / P3 — crop clamp and annotations

- `SignaturePlacementController.clampInsidePage` now clamps to the effective raw
  `pageGeometry.cropBox` (legacy `pageMediaBox` fallback), so manual drags cannot park
  ink in the cropped-out MediaBox margin. Export remains raw; tests assert flush-to-crop
  on all four edges, cropped-margin tap clamping, and rotated raw-crop clamping.
- `SignatureGeometry.autoPlacementPoint(mediaBox)` is `@Deprecated(WARNING)` and its
  KDoc marks it compatibility-only; the `PageGeometry` overload is the required path.
- `SignatureGeometryE2ETest` KDoc now states that its app overlay is a geometry
  re-implementation, not production-overlay/instrumentation evidence.

### Gate results (all EXIT 0 except the noted flaky first connected run)

| Scope | Result |
|---|---|
| Targeted `:pdfbox:testDebugUnitTest --tests '*PdfBoxTextRunsGeometryTest*'` | 4 tests, 0 failures |
| App JVM `:app:testDebugUnitTest` / `:app:testReleaseUnitTest` | 401 / 401 tests, 0 failures |
| `:app:frHarnessTest` / `:app:frHarnessReleaseTest` | 10 / 10 tests, 0 failures |
| Full `./gradlew test` (all modules, both variants) | BUILD SUCCESSFUL (`followup_jvm_assemble.log`) |
| `:app:connectedDebugAndroidTest` + `:pdfbox:connectedDebugAndroidTest` | First `followup_gates2.log` run: 13 app + 4 pdfbox, with one unrelated `InkSurfaceInstrumentedTest` performance-budget flake (4.35 ms > 1 ms). Clean rerun `followup_connected2.log`: 13 app + 4 pdfbox, 0 failures |
| `:app:assembleDebug` / `:app:assembleRelease` | BUILD SUCCESSFUL (`followup_jvm_assemble.log`) |

APK sha256 after the final build:
- `app-debug.apk` `a089547c32b712c0bd55aeef28104fc4e5d9986e3b3a6235e294ff0716f7aaf3`
- `app-release-unsigned.apk` `de0dc112ba566cf279f0942989b580aabf828129d444e715d62f4aecf1972ae1`

Logs: `reports/fix_signature_geometry/followup_*.log` (ignored `*.log`).
