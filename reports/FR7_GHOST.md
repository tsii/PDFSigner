# FR7_GHOST — S06 ghost defects FR-7/FR-8/FR-9 (lane/fr7-ghost, base 702651c)

Planner exec-42d47ba0, wallclock exec-767dd836. Scope: FR-7 (ghost paints over the
S06 sheet incl. IME-lifted bounds), FR-8 (size changes don't update the ghost),
FR-9 (final text diverges from the ghost's position/size in the activated flow).
Protection clauses (binding): FR-5 accepted appearance stays — 50% ghost, full-alpha
dashed border, no handle, above the DOCUMENT scrim; NOT fixed by hiding the ghost
or moving it below the scrim.

## Root causes (evidence)
- FR-7/FR-9 position: `FreeTextScreen` draws the ghost AFTER `SheetOverlay` in the
  scaffold's full-screen `overlay` slot, unclipped (ui/.../S06FreeText.kt:171-177 in
  base 702651c). The ghost's offsets are PAGE-WINDOW-relative (AppGraph.
  freeTextPreviewState → freeTextFrameRectFor → SurfaceTransform.userToScreen =
  surface-VIEW px, SurfaceTransform.kt:108-112) but applied from the SCREEN origin
  → systematic divergence AND, zoomed, the rect extends past the page window over
  the sheet (opaque sheet drawn BEFORE the ghost → ghost paints INSIDE the sheet).
- FR-8: `FreeTextHost` keys the ghost with `remember(graph.surfaceFrame)` only
  (PdfSignerApp.kt:938 in base); `resizeSelectedFreeText` replaces `selectedFreeText`
  without bumping `surfaceFrame` (AppGraph.kt replaceFreeText) → stale ghost.
- FR-9 style: `FreeTextPreviewFrame` renders the DEFAULT 17 sp style while the final
  overlay supplies the zoom/size-scaled style computed inline in
  `FreeTextFrameOverlay` (PdfSignerApp.kt:963-968) — two style sources, divergence.

## Step log (UTC, attempt FR7-a1)
2026-12-02T08:17:48Z | attempt=FR7-a1 | step: roots pinned (see above); design decided: (1) FR-7 SheetOverlay gains an overScrim slot (Sheet.kt) drawn AFTER the scrim, BEFORE the sheet column — ghost above the document scrim (FR-5 protection) while the OPAQUE sheet (incl. imePadding-lifted bounds) always paints over it; (2) DocumentScreenScaffold reports the live page-window bounds via onGloballyPositioned into LocalDocumentPageWindow; FreeTextScreen slots the ghost into a box offset+clipToBounds to that rect — same PAGE-WINDOW-relative space as the final item overlay (fixes the origin mismatch = FR-9 position divergence) and it can never paint outside the document window; (3) FR-8 FreeTextHost calls freeTextPreviewState directly (state reads subscribe) + keeps the surfaceFrame read; (4) FR-9 AppGraph.freeTextStyleFor = ONE style seam feeding both freeTextPreviewState (FreeTextPreviewState.textStyle) and FreeTextFrameOverlay; S06p matching state hoisted to S06PreviewSampleState with page-relative (54,160) = master on-screen (90,300)
2026-12-02T08:39:00Z | attempt=FR7-a1 | step: ui+app seams implemented, witnesses written (ui tier: FrGhostWitnessTest — geometry pins; app tier: FRAppWiringWitnessTest FR-7/8/9 section — source pins over production :ui sources + graph seam behaviour); first compile round: 3 errors (boundsInRoot extension import, FreeTextItemTextStyle import) — fixed; second compile round running (host Gradle backpressure: daemon queue ~12min/build)
