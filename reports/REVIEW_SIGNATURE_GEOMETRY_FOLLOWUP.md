# TARGETED RE-REVIEW — follow-up commit `09be82e` (base `35e94b1`)

**Scope:** verify each P2/P3 fix from `REVIEW_SIGNATURE_GEOMETRY_IMPL.md` is real and correct.
**Method:** static read of production + tests + `git diff 35e94b1..09be82e` + committed probe JSON.
No Gradle/emulator/find run (per constraint); gate results taken from `FIX_SIGNATURE_GEOMETRY_IMPL.md`.

## Verdict: PASS — P0 0 / P1 0 / P2 0 / P3 1 (non-blocking doc nit)

All three P2 fixes are real, correctly implemented, and witness-pinned. No new functional
regression or scope creep. Visual acceptance and merge may proceed.

## Findings verified

### P2-1 renderer dimension hypothesis + fallback — CORRECT
`PdfRendererTileSource.render` now classifies per page: crop-match → existing Android-17
direct matrix (unchanged, still first branch); media-match → `mediaSpaceTileMatrixValues`
+ `AppLog.w("renderer_media_space_fallback")`; neither → safe null (`OUTCOME_DIMS`).
Independently re-derived `visualToMediaVisual` for 0/90/180/270: it is a **pure
translation** (offsets: 0→(Δl,Δb), 90→(c.bottom−m.bottom, m.right−c.right),
180→(m.right−c.right, m.top−c.top), 270→(m.top−c.top, c.left−m.left)), so the min/max
corner bbox in `mediaSpaceTileMatrixValues` is exact and stays inside `mediaVisualBox`.
`mediaVisualWidth/Height` correctly swap for 90/270 and ignore UserUnit (consistent with
crop path). Tests cover both dim hypotheses, the fallback matrix corners (top-left→(0,0),
bottom-right→(w,h)), the first-pixel crop sample, and the neither-case null. Crop==media
size-offset ambiguity is documented (crop path wins). Android-17 path unchanged. ✔

### P2-2 PdfBoxTextRuns rotation/crop mapping — CORRECT
`RunCollector` now maps stripper coords through `textFrame` = same media/crop/UserUnit,
**rotation 0**. Re-derivation confirms `visualToUser` at rotation 0 gives
`(c.left+x, c.top−yDown)` — the correct raw recovery for CropBox-relative top-left/y-down
unrotated stripper output. The previous rotated-frame mapping would misplace runs. Real
glyph witness `PdfBoxTextRunsGeometryTest` + `TestPdfs.glyphPage` (raw baseline 150,600,
20 pt Helvetica) pins rect invariance across 0/90/180/270 and crop offsets, and the
raw-not-crop-relative assertion. ✔

### P2-3 raw CropBox clamp with legacy fallback — CORRECT
`clampInsidePage` uses `pageGeometry(page)?.cropBox ?: pageMediaBox(page) ?: return`.
`cropBox` is the effective raw crop (intersected); `placedBounds` and clamp rect stay RAW,
export unchanged. Production wiring confirmed live: `AppGraph.kt:280` passes
`pageGeometry = { surface.pageGeometry(it) }`. Tests pin crop-edge clamps, cropped-margin
tap, and rotated crop clamp (bounds.left == cropBox.left). ✔

### P3-1/P3-2 — DONE
Raw `autoPlacementPoint(mediaBox)` is `@Deprecated(WARNING)` + documented identity-only;
E2E class KDoc states the overlay oracle is a geometry re-implementation, not production
overlay instrumentation. ✔

### API-34 probe claim — VERIFIED
`reports/signature_geometry_probe_api34.json` (`sdk: 34`) shows crop-derived raw dims on
discriminating assets (fw4-crop 539x671 vs media 611x791 → cropRaw True/mediaRaw False;
offset-r180; mixed r90/r270) and UserUnit ignored (cropRaw True/cropUserUnit False on
1.5× pages). Matches the report claim; media fallback remains JVM-simulated only (honestly
noted).

### New regressions / scope creep — NONE (functional)
Commit changes are strictly the review's required items. One documentation drift (P3-1,
non-blocking): stale "MediaBox clamp" comments in `AppGraph.kt:278/1184` and
`PlacementHandleRescale.kt:24` still describe the pre-follow-up clamp target. Behavior is
correct; comments only. Recommend a follow-up polish, not a blocker.

## Conclusion
PASS. P0 0 / P1 0 / P2 0 / P3 1 (doc nit). Visual acceptance and merge may proceed.
