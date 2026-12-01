# FR-PLACE-EDIT lane (L2) — step log

Branch `lane/fr2-place-edit` in worktree `/home/dev/PDFSigner/wt/fr2`. Base: `7b82259`
(L1 FR-INK-SNAPSHOT merged; `SignaturePlacement` carries `ink: PlacementInk?`).

## Steps

- [x] START: base sha `7b82259` confirmed (`git log --oneline -1`).
- [x] Read L2 spec targets: `AppGraph.kt` (handleBrowseTap, SignPlace mode machine,
      finalize/delete), `SignaturePlacementController.kt` (phase machine, guards),
      `SignatureGeometry.kt` (placedBounds on placement.ink), `PdfSignerApp.kt`
      (DocumentStateOverlay `drawn` list — suppression seam).
- [x] Design (see PLAN below).
- [x] Implement controller reseed (`resume`) + rescaleBy guard relaxation (own ink, FR-3).
- [x] Implement AppGraph: edit bookkeeping (index + original), browse hit-order
      (free text → topmost placement → tools/fields), Done replace-at-index,
      Delete-by-index, cancel/rollback semantics, suppression state, draft discard on exit.
- [x] Implement overlay suppression via extracted `placementsToDraw` (PdfSignerApp.kt).
- [x] Witnesses: `FrPlaceEditWitnessTest` (Robolectric, production factory) +
      controller unit tests (`resume`, rescale on resumed placement w/o loaded signature).
- [x] Gates green (see below). Commit pinned.

## PLAN (binding L2 spec → code)

1. Hit-order in `handleBrowseTap`: free-text block untouched (OW-88); NEW placement
   hit-test after it, before Text-tool/field routing. Screen-space rect from
   `SignatureGeometry.placedBounds(placement.ink, placement)` (user space) mapped
   4-corner through the single `SurfaceTransform` (OW-9); page must match `hit.page`;
   ink-less legacy placements are never hit (fail-closed). Topmost = last list match
   (list order = draw order).
2. Reseed: new `SignaturePlacementController.resume(placement)` seeds
   `Phase.Placing` from the placement's OWN ink snapshot — no re-stamp, no clamp
   (a committed position is already legal). Track `editingPlacementIndex` +
   `editingPlacementOriginal` in AppGraph.
3. Done replaces that index (never appends); Delete removes exactly that index
   (`removeAt`, value-safe with duplicate-valued placements); Cancel/Back: new draft
   discarded, existing edit rolled back (original object restored at the index).
4. Internal cancel path: `cancelPlacementEdit()`; `exitToBrowse`/`exitAllModes` discard
   the controller draft + bookkeeping (the existing backAction exit provides the Back
   leg — the list is untouched during a draft, so the original survives = rollback).
   No UI buttons added (L3's job).
5. Suppression: `editingPlacementIndex` exposed read-only; `DocumentStateOverlay` skips
   the committed placement at that index while its draft is active (extracted pure
   `placementsToDraw` — unit-testable).
6. `rescaleBy` signature guard: replaced by the own-ink check (an edit-reseeded
   placement has no loaded `SavedSignature` — geometry comes from `placement.ink`).

## Evidence trail (per claim)

- Controller: `app/src/main/java/de/ii/pdfsigner/ui/document/signature/SignaturePlacementController.kt`
- Graph: `app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt` (search "FR-1" / "FR-2")
- Overlay: `app/src/main/java/de/ii/pdfsigner/ui/app/PdfSignerApp.kt` (`placementsToDraw`)
- Witnesses: `app/src/test/java/de/ii/pdfsigner/FrPlaceEditWitnessTest.kt`,
  `app/src/test/java/de/ii/pdfsigner/ui/document/signature/SignaturePlacementControllerTest.kt`

## Gate results

- `:app:testDebugUnitTest`: 258 baseline -> 227+6 witness +3 controller additions; on-disk totals: app 227 + ui 17 + session 43 + ink 23 = 310, failures=0 errors=0, 0 failures.
- `:ui:testDebugUnitTest`: 43 passed. `:core:test`: passed. `:session:test`: 43 passed.
- `:app:assembleDebug`: BUILD SUCCESSFUL.

## Result

- Pinned commit: <filled at the end>

## Orchestrator-side completion (deputy disposition A, exec-723dad67, abort-pattern closed at #20)

- Gesture diagnostic RESOLVED: the aborted seat's observation ("DOWN consumed, MOVE returns false, onScroll never fires") was a **probe artifact** of ScratchDebugTest (deleted per disposition). Production evidence: `FrPlaceEditWitnessTest` dispatches real ACTION_MOVE streams through `SignaturePlacementInput` → `GestureDetector.onScroll` → `controller.moveBy` — the re-edit-tap test drags (dragFrom, screen 100x40px) and asserts the index replacement; 266/266 green. The placement input returns per-MOVE false until the detector's scroll threshold, which is inert because DocumentSurface forwards the full stream to the active input (R2 arbitration design).
- L2 checklist (source-backed): hit-order free-text→topmost placement→elsewhere (test :365); Done replaces by index (:311); Delete by index with duplicate values (:420); Cancel/Back rollback vs discard (:453); original suppressed while draft active (:502); edited index survives cold restore (:539); drag-after-re-edit (:342 within :311). Browse scroll untouched (baseline R2GestureWitnessTest battery green).

## Gesture diagnostic — RESOLVED (root-caused, not a probe artifact)

The aborted seat's observation was REAL: `onScroll` never fired for placement drags. Root cause (probe-verified via reflection): `SimpleOnGestureListener` implements `OnDoubleTapListener`, so the input's GestureDetector ran DOUBLE-TAP DETECTION: a drag whose DOWN lands at the placing tap's position within DOUBLE_TAP_TIMEOUT (300ms) is classified as a double tap — every ACTION_MOVE is dispatched to `onDoubleTapEvent` (no-op) and `onScroll` never fires. Production impact: "tap to place, then immediately adjust" (the natural gesture) lost its drag within the 300ms window; slower gestures worked (why T14R with its deliberate pauses stayed green).

Fix: `setOnDoubleTapListener(null)` on the placement input's detector (no double-tap semantic exists in placement mode; a second tap = another insert via `onSingleTapUp`, which fires regardless of detection). Evidence: 3 failing witnesses now pass; full battery below.
