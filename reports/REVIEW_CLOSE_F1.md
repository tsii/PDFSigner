# Simple review — CLOSE F1 / OWED-F16-P2-1 (fb98078, branch `close-f1-slack`)

- Seat: simple review (`my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda`), attempt `SR-F1-20261204150019`, 2026-12-04T15:00:19Z.
- Target: `fb98078` "Fix FR-16 top-edge slack units" on base `325bb93`, diff limited to
  `SurfaceTransform.kt`, `Fr16JumpStopMathTest.kt`, `reports/CLOSE_F1_SLACK.md`. `git diff --check` clean, tree clean.

## Verdict: PASS (P3 notes only, no rework required before cherry-pick)

## Unit reasoning — confirmed against source
- `currentPage()` works entirely in document points: `scrollY` is "the document point at the viewport's
  top-left corner" (`SurfaceTransform.kt:18`, `scrollTo(docX, docY)` line 100), and
  `pageAtDocY(scrollY + visibleDocH / 2f)` is the centre probe.
- `scrollToPage` rounds in the *same* space it scrolls in: `startY = t.scrollY.roundToInt()`,
  `deltaY = targetY.roundToInt() - startY` (`DocumentSurface.kt:549-551`), and the animation applies
  `t.scrollTo(0f, scroller.currY.toFloat())` (line 563). Both rounding steps are doc points, so the final
  landing is exactly `pageTop.roundToInt()`: error ≤ 0.5 **doc point, independent of scale**.
- Therefore the old `TOP_EDGE_SLACK_PX / scale` was wrong in both directions: too tight at zoom-in
  (0.2413 pt at scale 2.0763, below the 0.5 pt bound) and too loose at zoom-out (1.0 pt at scale 0.5).
  0.501 pt flat is the correct, scale-invariant tolerance; +0.001 pt float-noise room is adequate.
- `scrollTargetForPage` still returns `layout.pageTop[page]` unchanged, so the aligned stop and the jump
  path are untouched; the override is still gated on short top page
  (`pageHeights[topPage] + gapPt < visibleDocH / 2`), so portrait/tall-page and manual-scroll centre-line
  behaviour cannot change. No other consumer of the constant (grep: only `currentPage`).

## Test quality
- Fail-before is genuine and behavioural: `build/f1_witness_before.log` fails at
  `Fr16JumpStopMathTest.kt:172`, i.e. the `assertEquals(target, m.currentPage())` block (not the arithmetic
  preconditions at 164-169); after: 7 tests/0 failures, EXIT=0.
- The witness discriminates by construction: `landingErrorPt (0.4980) > oldSlackPt (0.2413)` and
  `<= 0.5`, asserted before the behaviour call, plus short-page/tall-predecessor preconditions — so it cannot
  pass vacuously or make every predecessor sticky. The pre-existing "1 whole doc point below" assertion
  bounds the slack from the other side.
- Good hygiene: exact expectations only where they pin the defect (0.4980/1.0341/2.0763/0.2413).

## Gate evidence — spot-verified
- APK `app-debug.apk` 44,404,181 B, sha256 `df1c6612…` matches the report; mtime 14:53:44.
- Source mtimes 13:45:15 (prod) / 13:41:22 (test) ⇒ the ui/app/harness/forms gates (13:45:57-13:49:51) do
  postdate the change; salvage gates (export/session/assembleDebug) at 14:48-14:53. XML: ui 56 tests,
  app 332 (= 325 unit + 7 harness), 0 failures; total 517 with forms 64 / export 22 / session 43 consistent.

## Findings
- **P3-1 (naming):** `TOP_EDGE_SLACK_PX` still says PX while now holding doc points. KDoc disambiguates and
  the name is kept deliberately for source compatibility, but any future `… / scale` at a call site would
  silently reintroduce this exact defect. Suggest rename in a later, separate commit.
- **P3-2 (coverage):** the tolerance also *tightens* at scale < 1 (0.501/scale → 0.501 pt). Correct per the
  quantisation bound, but no witness pins the zoomed-out bound, and the report calls out portrait only.
- **P3-3 (evidence provenance):** the fail-before log records only `AssertionError at line 172` without the
  expected/actual message, and before/after runs are both stamped 13:45. Line 172 matches the behavioural
  assertion, so this is acceptable, but the pre-fix state rests on the salvage narrative rather than a captured
  dirty-tree hash/diff. Recommend capturing that in future salvage logs.
- **P3-4 (cosmetic):** `reports/CLOSE_F1_SLACK.md` has no trailing newline.

No P0/P1/P2 findings. Cherry-pick onto rewritten main is recommended; re-run the app unit gate after the
cherry-pick only if the rewrite touches `SurfaceTransform.kt` or `PageLayout`.
