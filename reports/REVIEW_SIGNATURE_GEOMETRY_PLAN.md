# COMPLEX PLAN REVIEW — signature/export geometry fix

**Plan:** `docs/PLAN_FIX_SIGNATURE_EXPORT_GEOMETRY.md` (commit 5398b70)
**Reviewer seat:** Complex plan review (author-independent)
**Scope:** read-only product-code validation; only this report written.

## Verdict: PASS_WITH_CHANGES — implementation may start after amendments (P0 0 / P1 0 / P2 5 / P3 2)

## Root cause — CONFIRMED
- `PdfBoxDocument.mediaBox()` (29–46) exposes raw inherited MediaBox, pre-CropBox/pre-`/Rotate` (KDoc says so explicitly).
- `PageLayout` (89–97) is translation + y-flip only; no rotation/crop. `SurfaceTransform` (110/123/131–144) routes every tap/overlay through it.
- `PdfRendererTileSource.render()` (289–302) guards only `widthPt×heightPt` — 180° rotation and equal-size offset CropBox pass; `tileMatrixValues` (376–385) is an unrotated MediaBox matrix.
- Exporters (`PageContentBaker` 61–93/104, `RawCosAnnotations` 70–89/143/184–198) write raw user-space coords directly; `SignatureInkProvider` supplies already-transformed page-user-space ink. A conforming viewer applies `/Rotate`, mirroring the result.
- The W-4 control argument holds (all pages `/Rotate 0`, MediaBox==CropBox → identity mapping).

## Corner formulas — VERIFIED CORRECT
Checked the 0/90/180/270 table for BOTH round-trip consistency AND PDF clockwise-rotation direction convention (derived 90/270 from the clockwise/counterclockwise matrix in y-up space). All four agree; the 180 example (`u=W−X=411.976, v=Y=300`) is correct. The 90↔270 assignment is the one convention-sensitive element and is already mitigated by the asymmetric-ink render oracle (centroid-only would not suffice — the plan is right).

## Design decision (keep raw user space; fix only the shared visual mapping) — CONFIRMED CORRECT
`DocState` contract and `SignatureGeometry.placedStrokes` already bind raw page user space; export is standards-correct in both modes once tap→user is fixed. No export-only transform → no double-rotation. Normalizing source pages would be invasive. Sound.

## Feasibility of touch list — sound, with gaps (see amendments)
`DocumentEngine` (142–143, 194–212), `DocumentSurface.attach` (545), `PageLayout`, `TileGrid`, `PdfRendererTileSource`, `SignaturePlacementController`, `PageContentBaker` are all real and correctly located. `PDPage.getCropBox/getRotation/getUserUnit` are expected present in the pdfbox-android 2.0.27 port (verify at implementation).

## Required plan amendments (P2)

1. **§6 "no user action needed for saved sessions" is WRONG for rotated pages.** For `/Rotate 180` with MediaBox==CropBox the current dimension guard does NOT trip (180 preserves W×H), so tiles render and users HAVE saved ink/signatures whose raw coords are the un-rotated mirror. After the fix, `userToDoc` applies rotation and those legacy raw coords will display mirrored in-app (matching their already-wrong export). Byte-level survival ≠ position survival. Amend §6 to state: legacy sessions on rotated pages will shift visually and must be re-placed; only identity-geometry sessions are truly unaffected. Add a witness asserting this.
2. **`PageContentBaker` reset-context "change" is a no-op.** Line 61 already constructs `PDPageContentStream(document, page, AppendMode.APPEND, true)`. Remove the change from the touch list; keep only the malformed `q/Q`/residual-`cm` witness (rank 4 is already handled — the port honors `resetContext=true`).
3. **Touch list omits the actual transform seam and several callers.** `SurfaceTransform.kt` (110/123/131–144) calls `userToDoc/docToUser/docRect` and is the single seam — must be listed. `DocumentSurface` has ~15 direct `layout.mediaBoxes`/`docRect` sites (406–407, 771–792, 830, 883, 917, **974–978 overlay rect mapping**, 1462–1472, 1499–1500, 1585, 1648–1649) plus `FakeTileSource` (uses `TileGrid.userRect`) and `PdfBoxTextRuns.kt:44` (text-run mediaBox). All must switch to normalized visual geometry.
4. **`TileGrid` refactor is under-specified.** Its `userRect/visibleTiles` operate in y-up user space keyed off `mediaBox.left/top/right/bottom` with clamping to those edges. Switching to a normalized display box changes the origin AND axis (0,0,w,h y-down); the tile-matrix and clamp semantics must be spelled out, or the cache/stitch invariants break silently.
5. **"PdfRenderer may use CropBox dimensions" is an unproven platform assumption.** Android `PdfRenderer` page dims are MediaBox-derived on many versions (rotation applied, CropBox NOT always reflected). The rewritten guard compares against "visual CropBox dimensions" — if the platform reports MediaBox-based size for a differing-CropBox page, the new guard will null-tile. Pin this empirically on emulator-5560 with the `fw4-crop`/`fw4-mixed-geometry` fixtures BEFORE the guard rewrite; document the actual behavior.

## P3 (cosmetic/confirm-only)

- Line references drift (`PdfBoxExporter.kt:92-93,108` vs actual `when(mode)` ~94–102) — harmless.
- `SignatureGeometry.autoPlacementPoint` reads MediaBox; the plan's "use visible CropBox/visual bounds" must concretely change THIS method. Conversely, `clampInsidePage` clamps raw-space ink against MediaBox — that is CORRECT for export and must NOT be switched to visual bounds (the plan's "do not clamp a visual placement against an unrelated raw MediaBox" phrasing is misleading; only the auto-anchor is MediaBox-wrong).

## Missing tests (add to touch list)

- `SurfaceTransform` round-trip for rotated/cropped fixtures (currently only `PageLayout` and tile witnesses listed).
- Legacy-180-page session display-shift witness (amendment 1).
- `FakeTileSource`/`TileGrid` normalized-box equivalence witness (no cache-key change for identity geometry).

## Implementation may start?
**Yes**, on the non-visual lane after amendments 1–5 are folded into the plan. No product-code change is required to unblock; all amendments are plan-text/scope clarifications.
