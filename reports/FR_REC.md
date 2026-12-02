# FR-7..FR-10 RECONCILIATION — orchestrator-side completion (deputy option A, exec-d4b92dd0)

Base: integrated main 35f81f2 (L0 harness + L1 S06-ghost + L2 handle-resize). Attempts 1+2
(model-aborted, zero loss) preserved as WIP ff16482; the orchestrator completed the lane.

## Per-red verdicts (red set on 35f81f2: 4)

- **FR-7** (ghost paints only on the document area): **already GREEN on integration** — the L1
  overScrim slot + document-window clip turned the fail-before witness red→green. No action.
- **FR-8** (stale ghost after resizeSelectedFreeText): **(b) harness stale** — attempts 1+2 had
  already re-pointed the reproduction at the production seam (direct `graph.freeTextPreviewState()`
  subscription, L1's `remember` removal). Green as rewritten; L1's own witnesses stayed green.
- **FR-9** (ghost rect+style == final overlay, ACTIVATED flow): **(b) harness stale** — same rewrite:
  the reproduction now drives the shared `freeTextStyleFor`/`freeTextFrameRectFor` seam in both
  flows. Green; L1 witnesses stayed green.
- **FR-10** (corner-handle drag on a RE-ACTIVATED placement must rescale): **(a) PRODUCTION
  INCOMPLETE — real defect found and fixed.**
  1. The L2 hit areas (2r squares centred on the frame corners) OVERLAP when a frame axis is
     shorter than 2r (a flat placement — e.g. the harness's 150×11 px frame). A pointer-down in
     the overlap is delivered to two `detectDragGestures` instances that fight over consumption
     and the gesture DIES (minimal repro: bisect probes 2026-12-02 — single-hit-area point
     rescales 1.425×, exact-corner/overlap-band points stay 1.0). On-device consequence: flat
     signatures have dead handles everywhere; the client's natural exact-corner grab is dead for
     any frame < 2r on an axis.
  2. **Fix (hit-test cause only, PlacementFrame.kt):** per-axis hit side = min(2r, frameAxis)
     via `onSizeChanged` — the four areas are disjoint by construction, the exact corner lands in
     exactly ONE area, big-frame behaviour is unchanged (side stays 2r; L2 witnesses green).
  3. **Harness assertion bug (seat-authored) corrected:** the rewritten pin dragged the SCREEN
     top-right handle but asserted the BOTTOM-right drag's anchor mapping (copied from the L2
     witness). User space is y-UP (screen bottom = user min-y, per the witness's own comment):
     dragging the screen top-right anchors the user (left, bottom) corner. Assertions corrected
     to the equivalent-or-stronger form (left+bottom fixed, right grows, top rises). The pin
     keeps the FLAT placement (the defect case) and the FR-1/FR-2 committed-list guard.

## R1WireWitnessTest order-dependence (red in the full battery, green alone)

Resolved by the harness rewrite (attempts 1+2): green in the full battery on this lane
(reproduced green across repeated full runs). No R1Wire assertion was touched.

## NEW finding: harness class needs JVM isolation (app/build.gradle.kts)

The FR-10 harness pin deterministically breaks when Fr10HandleResizeWitnessTest AND
Fr3GraphSnapshotWitnessTest "recapture..." run earlier in the SAME JVM: the next ComposeView's
AndroidComposeView composition attaches EMPTY (DOWN handled=false; isolated: handled=true;
pairwise: green). JVM-static Robolectric+Compose fragility, NOT a production defect — production
FR-10 is pinned in the shared-VM battery by FR10HandleResizeWitnessTest (fresh + re-activated
handle drags, pinch intact) and FrPlaceEditWitnessTest (resume pinch). The harness class now runs
in its own fork (`:app:frHarnessTest`); `testDebugUnitTest` excludes it. **Full-suite gate =
:app:testDebugUnitTest + :app:frHarnessTest.** The bisect scratch dir was removed (probes are
documented here).

## Gates (offline, wt/rec)

`:ui:testDebugUnitTest` ✓ · `:app:testDebugUnitTest` ✓ (238, harness excluded) ·
`:app:frHarnessTest` ✓ (4/4 green incl. the flat-placement FR-10 pin) · `:session:test` ✓ ·
`:app:assembleDebug` ✓
