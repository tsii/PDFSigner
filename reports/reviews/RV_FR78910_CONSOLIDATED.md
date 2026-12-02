# RV — FR-7..FR-10 consolidated review (binding, §4.4)

**VERDICT: PASS_WITH_CHANGES (P2/P3 only; no P0/P1).**

Pinned candidate: **77c4c0a** (verified `git log --oneline -3`; HEAD had advanced to
9d5e820/c820dc7 during review, both watchdog-log-only commits — `git diff 77c4c0a..HEAD`
touches `docs/watchdog_log.md` only; all source content reviewed == 77c4c0a).
Diff reviewed: `git diff 702651c..77c4c0a` (24 files). Author ≠ reviewer holds.

## FR-7/8/9 (L1 S06-ghost) — CORRECT, no findings above P3
- Ghost slots in `SheetOverlay.overScrim` (Sheet.kt:150, drawn after `if(scrim)Scrim`
  :156, before the `.imePadding()` sheet column) → above the document scrim (FR-5) and
  UNDER the opaque sheet (`surfaceContainerLow`, Sheet.kt:107) incl. IME-lift.
- Clip: S06FreeText.kt:166 `.clipToBounds()` on a window-sized box offset by
  `LocalDocumentPageWindow` (DocumentScreenScaffold.kt:48/onGloballyPositioned). Non-IME
  the sheet is geometrically unreachable (window bottom 620 < sheet top 640,
  FrGhostWitnessTest); IME-lift is z-order-guaranteed. **Ghost cannot paint over the
  field again.** FreeTextPreviewFrame (50%/full-alpha-dash/no-handle) untouched → FR-5
  protected.
- FR-8: PdfSignerApp.kt:945 direct `previewState = graph.freeTextPreviewState()` with
  `graph.surfaceFrame` read kept (:948) — stale `remember(surfaceFrame)` gone.
- FR-9: one style seam AppGraph.kt:1396 `freeTextStyleFor` feeds previewState.textStyle
  (:1461) and FreeTextFrameOverlay (PdfSignerApp.kt:975, inline copy removed); ghost
  renders `p.textStyle` (S06FreeText.kt:180). No inline seam left anywhere (verified).

## FR-10 (L2 + reconciliation) — CORRECT
- Wiring: PlacementFrame.kt hit areas (:155-158, per-corner `detectDragGestures` :202)
  → PdfSignerApp.kt `PlacementFrameOverlay` (internal, :835) → PlacementHandleRescale.kt
  (new) → same `beginRescale/rescaleBy/endRescale`. Pinch byte-unchanged
  (SignaturePlacementInput.kt NOT in diff); band/MediaBox untouched (controller NOT in
  diff). Frame body stays non-interactive → move path through the surface router intact.
- Disjoint hit areas: side = min(2r, frameAxis) (PlacementFrame.kt:150-153) — disjoint
  by construction (touching only at the midpoint measure-zero), exact corner lands in
  exactly ONE area, big-frame behavior unchanged (side stays 2r). No move regression.
- Anchor mapping CORRECT: screen top-right drag anchors user (left,bottom)
  (PlacementHandleRescale.kt:34-40 `FrameRect.corner`, :63-70 begin opposite; harness
  Fr78910HarnessTest asserts left+bottom fixed, right grows, top rises — user y-UP).

## Harness (L0 + reconciliation) — sound with one P2
- FR-8/9/10 pins EQUIVALENT-OR-STRONGER (direct seam drive + value equality + real
  composed-overlay dispatch; FR-10 actually exercises the production fix). No assertion
  weakened for green in these three.
- **P2 — Fr78910HarnessTest.kt:410 FR-7 pin `ghostBlock.contains("ime")` is VACUOUS:**
  the block contains "ime" only via the substring in `PdfSignerDimensions` (sheet
  content), not any IME-awareness. The original intent (pin the IME-lifted paint-site)
  is no longer guarded by THIS assertion. Coverage is NOT lost overall: the z-order
  guarantee is pinned by FRAppWiringWitnessTest (`overScrimIdx in 0 until sheetColumnIdx`)
  and FrGhostWitnessTest (IME-lift geometry). Fix: assert `"imePadding"` / the
  overScrim-before-sheet index, not bare `"ime"`.
- FR-10 corner-anchor mapping corrected correctly (see above). build.gradle.kts:152-165
  fork isolation sound (testDebugUnitTest excludes the class; frHarnessTest = same
  testClassesDirs+classpath, `mustRunAfter`) and honestly documented.

## FR-1..FR-6 protection — no regression vectors
Diff touches no double-tap fix, PssCodec v3, S04b Cancel geometry, tap re-select/move/
delete, or FR-6 curve code. SignaturePlacementFrame visual output byte-identical
(same drawBehind); committed-list guard pinned by FR10HandleResizeWitnessTest +
Fr78910HarnessTest. strings.xml:68 hint now names both gestures (correct, was wrong).

## Evidence (re-verified)
- :app:frHarnessTest **4/4** green (result XML, 0 fail/err).
- :app:testDebugUnitTest **238** tests 0 fail/err, harness excluded (verified).
- :ui:testDebugUnitTest **30** (FrGhostWitnessTest 6/6) green. :session not in diff.
- assembleDebug APK sha256 **9f00ff377edc…** == claimed 9f00ff37… ✓.
- **P3 — FR_REC.md states ":app:testDebugUnitTest ✓ (241)"; actual = 238.** Doc nit only.

## Ledger
PASS_WITH_CHANGES → does NOT count toward the 2-strike ledger. P2 (vacuous "ime" pin)
+ P3 (evidence count) booked as findings; both non-blocking.
