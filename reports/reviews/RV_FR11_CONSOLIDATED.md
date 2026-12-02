# RV_FR11_CONSOLIDATED — FR-11 consolidated review (attempt 2, China-Deepseek-v4-pro)
**VERDICT: PASS_WITH_CHANGES (P3-only, non-blocking; no P0/P1/P2).**
Final PASS is CONDITIONAL on E2E ≤2px left-edge evidence + export-anchor witness
(`artifacts/t14fr11/final/FINAL_RUN.md`, running in parallel — orchestrator attaches before close-out).
Candidate pinned & verified: `b3b9271` (merge of harness a8c06a7 + fix 366aa05); a8c06a7 IS an
ancestor; reviewed files byte-identical at HEAD (only watchdog_log.md differs after b3b9271).
## Area 1 — Fix (AppGraph.freeTextFrameRectFor)
- P0/P1/P2: none. Contract correct: FreeTextPlacement.kt:27-30 (position = text left baseline);
  both renderers inset `contentPaddingStart`=20.dp (PlacementFrame.kt:230,268,311).
  AppGraph.kt:1445 `left = anchorX − contentPaddingStart×density`; top unchanged (:1437).
- Side effects clean: drag release = user-space deltas (AppGraph.kt:1510-1520, position
  untouched); export writes position.x verbatim (StubDocStateExporter.kt:194,249); hit rect =
  seam+slop shifts with box; FR-7 ghost clipped via clipToBounds (S06FreeText.kt:167) — clip
  still applies, no out-of-window paint; FR-9 same-seam pins stay green.
- P3: DIAG.md named `PAD_LEADING_DP` (FreeTextFrameGeometry.kt:30); applied `contentPaddingStart`
  is the paint-site constant (more precise). Both=20f — one "20dp" source would prevent drift.
## Area 2 — Witness (Fr11JumpHarnessTest.kt)
- P0/P1/P2: none. Pins ghost-text-left == committed-text-left (fresh/re-edit/zoom); RED 3/3 on
  ef5c99e → GREEN 3/3 (XML failures=0). KDoc (lines 68-82) separates FR-9 (frame-rect+style) from
  FR-11 (text-content offset) — no FR-9 assertion weakened; Fr78910HarnessTest 4/4 green.
- P3: fresh-flow source pin `frameSeamBlock.contains("contentPaddingStart")` (~:330) is a
  substring match the comment alone satisfies; runtime `assertGhostFinalTextAgreement` is
  authoritative. Optional: drop/tighten.
## Area 3 — Fork wiring
- P0/P1/P2/P3: none. build.gradle.kts:139-172 excludes Fr11JumpHarnessTest from testDebugUnitTest,
  includes it in frHarnessTest; rationale documented (same Robolectric/real-dispatch family).
  Confirmed: testDebugUnitTest has no Fr11 result; frHarnessTest=7 (3+4).
## Area 4 — Visual immutability
- P0/P1/P2/P3: none. Diff touches only AppGraph.kt seam + test + build.gradle.kts + docs/reports;
  no style/metrics/caption file. Ghost box + final frame shift 20dp left TOGETHER (one seam);
  50%/dash/caption composition unchanged → no ACC re-judge.
## Area 5 — Battery
- P0/P1/P2/P3: none. 268 green = app testDebugUnitTest 238 + ui 30 (0 failures/errors across
  app/ui/session/core XML); frHarnessTest 7/7 (3 Fr11 + 4 Fr78910) at 17:12:25Z (> b3b9271
  17:11:23Z). APK sha256 dda520168bc2cdbd (matches "dda5201…").
## Conditional note (binding)
PASS requires FINAL_RUN.md confirming E2E left-edge ≤2px + export-anchor equivalence. Interim
measure.json: run1/run2/run2_clipped/run3_reedit dx_left=0; run2_badspot dx_left=20 (name suggests
excluded bad-segmentation spot — adjudicate in FINAL_RUN.md). dy_top=4 is vertical, out of scope;
confirm pre-existing in FINAL_RUN.md.
