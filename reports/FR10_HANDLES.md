# FR-10 L2 HANDLE-RESIZE — implementation step log (deputy ruling option A, CD-25-64)

## What / where / why
Defect (reports/FR10_DIAG.md): S04b corner handles were VISUAL-ONLY — painted discs with no
pointerInput; the KDoc + hint promised handle-driven rescaling that never landed. Fix
(minimal, seam-preserving):
- `ui/.../chrome/PlacementFrame.kt` — `SignaturePlacementFrame` gains 4 transparent hit areas
  (one per painted handle, disc-sized/centred; ZERO visual change; S06 composables in the
  file untouched). Each reports `PlacementHandleCorner` + cumulative drag px
  (`detectDragGestures`, `rememberUpdatedState` = latest wiring in a running gesture).
- `app/.../signature/PlacementHandleRescale.kt` (new) — maps a handle drag onto the SAME
  machine the pinch drives: `begin` anchors at the OPPOSITE corner's user point via the SAME
  `SurfaceTransform.screenToUser` (pinchFocus semantics: null anchor when off-page);
  `dragBy` feeds INCREMENTAL factors (finger distance from anchor vs previous event,
  screen ratio == user ratio for a uniform transform); `end` → `endRescale`. Band 0.5..24 and
  `clampInsidePage` untouched (controller not modified).
- `PdfSignerApp.kt` `PlacementFrameOverlay` (now internal) — wires the callbacks + refreshes
  `graph.activePlacement` per step (the gesture bypasses the router). `AppGraph`:
  `placementController` internal + `syncActivePlacementFromController()`.
- `strings.xml:68` hint names BOTH gestures: "Drag to move; drag a corner handle or pinch
  with two fingers to rescale." PINCH PATH UNTOUCHED: `SignaturePlacementInput.kt` byte-identical.

## FR-1..FR-6 protection
Tap re-select/move/delete, double-tap fix, PssCodec v3, S04b Cancel geometry, S06 visuals:
no S06/S04b visual code changed (only handle pointerInput added); existing witnesses all
green (FrPlaceEditWitnessTest incl. the pinch witness :341-356, R2GestureWitnessTest, Fr3).

## Gates (offline, all green)
`:ui:testDebugUnitTest` · `:app:testDebugUnitTest` · `:session:test` · `:app:assembleDebug`

## Witnesses
- NEW `app/src/test/java/de/ii/pdfsigner/FR10HandleResizeWitnessTest.kt` (real Compose
  pointer dispatch on the composed PRODUCTION `PlacementFrameOverlay`):
  - W-HANDLE-FRESH: handle drag on a fresh draft → beginRescale/rescaleBy driven,
    scale > 1.2, opposite (top-left) corner fixed, dragged side grows.
  - W-HANDLE-REACT: same on a RE-ACTIVATED placement (FR-1 resume), committed list
    untouched; then W-PINCH-INTACT: the two-finger pinch still resizes it.
- `FrPlaceEditWitnessTest` (resume→pinch) unchanged and green.
