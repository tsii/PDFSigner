# FR-10 L2 DIAGNOSTICS — re-activated signatures: move ✓, resize ✗

## Traced path (fresh vs re-edit, line by line) — NO divergence in the traced chain
- `editPlacement` (AppGraph.kt:1235-1241) → `resume` (SignaturePlacementController.kt:80) reseeds
  `Phase.Placing` from the committed placement's own ink — machine state identical to post-`insertAt`.
- `enterMode(SignPlace)` → `applyInputRegime` (AppGraph.kt:724-738): `placementInput` is NOT recreated
  (transform unchanged — correct: one transform per document attach, DocumentSurface.kt:286, not stale).
- `SignaturePlacementInput.onTouchEvent` (:81-110): `activePlacement != null` after resume ⇒ multi-pointer
  streams claimed + fed to the scale detector — same as fresh. Detector staleness is self-healing: the next
  `ACTION_DOWN` resets `sawMultiPointer` and ScaleGestureDetector state; session 1 always ends with its UP
  routed through the router (clean `onScaleEnd`→`endRescale`).
- `onScaleBegin` (:151-158) → `beginRescale(pinchFocus())`; `pinchFocus` (:111-117) page-mismatch only drops
  the ANCHOR (null ⇒ unanchored rescale — still resizes). `onScale` (:161-165) → `rescaleBy`.
- `rescaleBy` (Controller :167-186): band 0.5..24 (companion :290-291); a committed placement is inside the
  band by construction, and `clampInsidePage` (:266) only SHIFTS position — it never rejects a scale delta.
- End-to-end witness GREEN: `FrPlaceEditWitnessTest.kt:341-356` drives a real two-finger pinch through
  `surface.dispatchTouchEvent` on a RE-ACTIVATED placement and asserts scale > 1.2. So the traced path
  resizes re-edits in the harness; a unit witness cannot contradict this — the path is already pinned.

## Root cause (the exact divergence, file:line)
The S04b corner handles are VISUAL-ONLY: `ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/PlacementFrame.kt:65-77`
— `Box` + `drawBehind` only, NO pointerInput; zero callers of `beginRescale`/`rescaleBy` outside
`SignaturePlacementInput` (rg over app/ + ui/). The input's own KDoc (SignaturePlacementInput.kt:26-27)
claims the handles drive `beginRescale`/`rescaleBy` — that wiring never landed. The app's own hint even
instructs the wrong gesture: strings.xml:68 "pinch a corner handle to rescale" (actual gesture: plain
two-finger pinch anywhere on the page). The client's natural resize — single-finger drag of a painted
handle — is a guaranteed no-op ⇒ "cannot be resized". If the device pinch itself also fails, it is OUTSIDE
the traced path (Compose interop pointer splitting when the second finger lands on the sheet's
tap-consuming Column, Sheet.kt:157) — not settleable statically; needs a real-UI multi-touch probe.

## Minimal fix sketch (planner's call, NOT applied — read-only)
1. Wire the corner handles: pointerInput drag on each handle → corner user point via the single transform →
   `controller.beginRescale(cornerPoint)` / `rescaleBy(ratio)` / `endRescale` (the plumbing the KDoc already
   promises); or, minimal-only: fix strings.xml:68 to name the real pinch gesture.
2. A new Robolectric witness can pin the HANDLE wiring once implemented (handle drag ⇒ rescale called);
   the resume-path rescale itself needs NO new witness (already green). The device-pinch question needs a
   T14R-style emulator probe on the real Compose UI (multi-touch via uiautomator), not a unit test.

## UX note for the planner
The client most likely expects handle-drag resizing (the frame paints 4 corner handles; the hint says so).
Even after wiring, keep the pinch path — both should work. Handles ≠ interactive today = expectation gap.
