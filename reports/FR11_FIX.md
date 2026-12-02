# FR-11 FIX — red→green (lane F, worktree r11)

**Diff (ONE seam, `AppGraph.freeTextFrameRectFor`, app/.../ui/app/AppGraph.kt:1440–1446):**
`left = anchorX − FreeTextFrameMetrics.contentPaddingStart.value × density` (right = left + wPx).
The contract anchor (FreeTextPlacement.position) is the TEXT's LEFT BASELINE; both S06 renderers
inset text by contentPaddingStart (20dp), so the frame origin is anchor − leading padding.
Top/bottom/height unchanged (FR11_DIAG rules the vertical mapping sound). Nothing else touched
(no placement position, drag/move, export, style, paddings, caption, FR-7..10 files).

**Red→green proof** (`./gradlew --offline :app:frHarnessTest`, offline):
- Fr11JumpHarnessTest: 3/3 FAILED on ef5c99e (commit a8c06a7, reports/FR11_HARNESS.md) → **3/3 GREEN**
- Fr78910HarnessTest: 4/4 GREEN before and after (no contradiction of the FR-9 pins)

**Gate 2** (`--offline :ui:testDebugUnitTest :app:testDebugUnitTest :session:test :app:assembleDebug`):
BUILD SUCCESSFUL — 268 tests, 0 failures/errors; APK assembled. FR-7..FR-10 + DR regressions protected.

**Geometry now equal in all three flows:** frame.left + 20dp×density == anchorX, so ghost text
left-edge == committed browse text left-edge (jump 20.0px → 0.0px): fresh tap-placement, activated
re-edit, and zoom variation (padding is composition-space; holds at every scale).
