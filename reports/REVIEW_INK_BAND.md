# REVIEW — FR-6 width-band test alignment (`fix-fr6-width-band`, de24fc2)

- **Seat:** simple review (`my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda`), author != reviewer
- **Attempt ID:** REV-INKD-20261205164310 — start 2026-12-05T16:43:10Z
- **Target:** worktree `wt/close-sf06`, branch `fix-fr6-width-band`, commit `de24fc2`
  ("test: align InkSurface width band with FR-6 expressive curve"), merge-base `678eb9a`
- **Mode:** read-only review; no Gradle run by this seat (evidence supplied by the lane is verified by artifact inspection)

## Verdict

**PASS** — no P0/P1/P2 findings; three P3 notes.

## Scope check (test-only)

`git diff 678eb9a..de24fc2` = **1 file, +8/-2**:
`app/src/androidTest/java/de/ii/pdfsigner/ink/InkSurfaceInstrumentedTest.kt`.
No production, resource, build or docs file touched by the commit; worktree is clean and the
file on disk is byte-identical to the committed blob (md5 `6b9e66e1…`).

## Findings

### P3-1 — Import correct (no action)
`import de.ii.pdfsigner.ui.document.Fr6ExpressiveCurve` (line 16) resolves to the singleton declared
at `app/src/main/java/de/ii/pdfsigner/ui/document/DocumentSurface.kt:1545` — the same package as the
already-imported `InkSurfaceTransform` / `StrokeInputStats`. Inserted in alphabetical position
(`Fr6…` < `Ink…`). No shadowing, no unused import.

### P3-2 — Derivation is the production curve, not a new literal (no action)
`Fr6ExpressiveCurve` is verifiably **the one** source of the curve:
`DocumentSurface.kt:1184-1188` (pen) and `AppGraph.kt:1029-1033` (preview) both read
`minWidthRatio`/`maxWidthRatio`/`contrastExponent`/`speedSmoothing`/`halfWidthSpeedDpPerSec`.
Values: `minWidthRatio = 0.22f`, `maxWidthRatio = 1.90f` (DocumentSurface.kt:1546-1547).
The test's band is therefore `stroke.baseWidth * ratio`, and `stroke.baseWidth = baseWidthPx * scale`
(asserted a few lines above, line 108). Units are consistent: the production width path
`ink/src/main/kotlin/ink/WidthProfile.kt:22-33` computes `minW = baseThickness * minWidthRatio`,
`span = baseThickness * (maxWidthRatio - minWidthRatio)`, so `widthAt ∈ [base*min, base*max]` up to
float rounding. The test host (`InkTestActivity`, `app/src/debug/...`) instantiates the real
`DocumentSurface`, so the measured widths really come from the FR-6 curve — the band is not a
re-statement of a private test constant.

### P3-3 — Comment accuracy (verified)
- "FR-6 (client 2026-12-01)": FR-6 plan landed 2026-12-01 (`L1.5a` f6afd2f, watchdog log
  2026-12-01T16:02Z) — date and attribution correct.
- "original 0.30..1.65 band": exactly the removed literals (diff `-val minAllowed = … * 0.30f`,
  `-val maxAllowed = … * 1.65f`).
- "measured width 15.2 at base 8.0" and "intentional 1.90 max": baseline log shows
  `AssertionError: width 15.2 outside band [2.4, 13.2]`; `[2.4, 13.2] = 8.0 × [0.30, 1.65]`, and
  `15.2 = 8.0 × 1.90` exactly. Claim is factual, not an excuse.
- No assertion was removed or relaxed in kind: the 50 % velocity-sensitivity assertion
  (`slowMean > fastMean * 1.5f`), the ≥3-sample-per-zone assertions, the `baseWidth` carry assertion
  and the per-point band loop all remain.

### P3 notes (informational, not blocking)
1. **Band auto-follows the curve** — this witness no longer pins the FR-6 endpoint *values*. That
   guard exists elsewhere and is intact: `app/src/test/java/de/ii/pdfsigner/R2GestureWitnessTest.kt:350-352`,
   `FRAppWiringWitnessTest.kt:598-600`, `ink/src/test/kotlin/ink/WidthContrastTest.kt:20-23`.
   The alignment therefore removes a stale duplicate, it does not remove coverage.
2. **Boundary is knife-edge** — the upper bound equals the analytic curve maximum, and `widthAt`
   reaches it as `minW + span*1f` rather than `base*maxRatio`. For the current base (`16 px × 0.5`)
   the two forms are bit-identical in float32 (checked: `0.22*8 + 1.68*8 == 1.90*8 == 15.2f`), so no
   flake today; if the test base width ever changes, prefer a small relative tolerance.
3. **Branch is one commit behind `main`** (`e7ee612`, docs-only `SESSION_LOG.md` change; merge-base
   `678eb9a`). No conflict (the branch touches no docs file), but merge/rebase onto current `main`
   before merging so the docs commit is not re-introduced out of order.

## Baseline / green proof (verified from artifacts, not taken on trust)

| Evidence | Path | Content |
|---|---|---|
| Fail-before | `/tmp/sf07-baseline-e641cda/build/baseline_ink_connected.log:300-301` | `InkSurfaceInstrumentedTest > bDrawSyntheticStroke_rendersPixels_andCommitsContractStroke … FAILED`, `AssertionError: width 15.2 outside band [2.4, 13.2]`, `:app:connectedDebugAndroidTest FAILED`, `BUILD FAILED in 2m 40s` |
| Green-after | `wt/close-sf06/build/ink_band_fix.log:281-286` | `> Task :app:connectedDebugAndroidTest`, `Starting 2 tests`, `Finished 2 tests`, `BUILD SUCCESSFUL in 1m 17s` |
| Green-after (machine) | `app/build/outputs/androidTest-results/connected/debug/TEST-acc3_a37(AVD) - 17-_app-.xml` (16:42) | `tests="2" failures="0" errors="0"`, includes `bDrawSyntheticStroke_rendersPixels_andCommitsContractStroke` |

Baseline transferability checked: the test file at pristine `e641cda` is byte-identical to `main`'s
(`678eb9a`) version (md5 `d7fd7b0e…`), `e641cda` is an ancestor of `main`, and the FR-6 curve is
already present at `e641cda` (`minWidthRatio = 0.22f` at DocumentSurface.kt:1546 there). The
fail-before/green-after pair therefore isolates exactly the literals that were replaced.

## Stray observations (out of scope, no action for this commit)

Grep output in this review session rendered several numeric literals (`1.90`, `0.30..1.65`) as `n` in
`docs/SESSION_LOG.md` and `docs/watchdog_log.md`; direct byte inspection shows the files are correct —
it is a display artifact of the review harness, **not** a repository defect.

## Conclusion

Correct, minimal, test-scoped alignment of a stale witness to the FR-6 production curve; assertion
strength preserved in kind and covered in value by existing unit witnesses. **PASS.**
