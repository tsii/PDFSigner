# FR-11 harness witness — fail-before (branch lane/fr11-harness, base ef5c99e)

**Pin** (`app/src/test/java/de/ii/pdfsigner/Fr11JumpHarnessTest.kt`): for a free-text placement,
`committedTextAnchorX == ghostFrameLeft + FreeTextFrameMetrics.contentPaddingStart × density`
(ghost text LEFT-edge == final text LEFT-edge — the text-inside-frame offset must agree across
the ghost→committed boundary). NOT a contradiction of the FR-9 witnesses: FR-9 pins frame-RECT +
text-STYLE equality through the shared seams (still green); FR-11 pins the text-content offset
relative to that frame — the frame rects can be identical while the committed text still jumps.

**Expected RED set — measured on ef5c99e** (`:app:frHarnessTest --tests de.ii.pdfsigner.Fr11JumpHarnessTest`, 3/3 FAILED):
- fresh tap-placement: frame-rect seam maps left = RAW anchorX (`freeTextFrameRectFor` returns
  `RectF(anchorX, …)`), measured left-jump **20.0 px = 20dp × density 1.0**;
- activated re-edit (real tap re-opens S06): same 20.0 px left-jump at fit scale 1.814;
- zoom variation (real pinch, S06 fall-through, scale 1.81 → 3.30): still 20.0 px — the ghost's
  20dp content padding is composition-space and does NOT scale with the transform (the planner's
  "× scale" term is 1.0 here; in user space the perceived jump shrinks with zoom: px/scale).

**Contradiction check**: `:app:frHarnessTest --tests de.ii.pdfsigner.Fr78910HarnessTest` →
4 tests, 0 failures (FR-7/8/9/10 stay green alongside the new RED).

**Fork wiring**: Fr11JumpHarnessTest joins the same isolated `:app:frHarnessTest` fork as
Fr78910HarnessTest, wired identically (excluded from `testDebugUnitTest`); rationale: same
harness family (same openDoc/tap/pinch real-dispatch fixtures, heavy Robolectric sandbox,
source-pin pattern) — order-independent fail-before evidence, kept out of the shared-VM battery.
`testDebugUnitTest --tests Fr11JumpHarnessTest` confirms the exclusion ("No tests found").
