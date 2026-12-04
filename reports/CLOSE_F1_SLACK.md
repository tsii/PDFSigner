# CLOSE F1 — OWED-F16-P2-1 top-edge slack units

## Attempt and scope

- Salvage attempt: `F1-SLACK-SALVAGE-20261204T144131Z`, started `2026-12-04T14:41:31Z`
  (first-step log: `build/f1_attempt.log`). Branch `close-f1-slack`, base `325bb93`.
- Prior lane attempt `F1-SLACK-20261204T123941Z` disappeared harness-side; its uncommitted
  implementation and gate logs were reviewed and salvaged. The lane-owned
  `docs/DUTY_LEDGER.md` edit was discarded as required; this report is the lane log.
- Scope is readout-only: `SurfaceTransform.currentPage()`. `DocumentSurface.kt`, the
  OverScroller call, `scrollTargetForPage`, animation timing, drawing, and all non-readout
  consumers are untouched.

## Diff review and unit proof

`scrollToPage` rounds its start and target in the same coordinate system that the transform
scrolls: **document points**. The OverScroller therefore lands at most 0.5 document point from
the requested page top, not 0.5 screen pixel. The old top-edge probe used
`TOP_EDGE_SLACK_PX / scale`, which reduced the tolerance to 0.2413 point at the witnessing
scale and could select the predecessor at the top line. For a short page, the centre-page rule
then announced the successor.

The implementation now probes `scrollY + 0.501f` directly in document space. The extra
0.001 point is float-noise room beyond the 0.5-point quantisation bound. The constant keeps
its historical name for source compatibility, but its KDoc now explicitly defines document
points. No other production behaviour changed.

Portrait/tall-page behaviour is unchanged: the top-page override still applies only when the
top page is short (`height + gap < visibleDocH / 2`). The aligned jump target and actual
jump path are unchanged. Existing portrait/master/jump witnesses plus the new boundary
witness are green.

## Fail-before / pass-after evidence

Discriminating mixed-document witness: a short landscape page at index 6 follows a tall page.
At scale 2.0763 px/pt its exact page top rounds to an OverScroller landing with:

| Quantity | Before | After |
|---|---:|---:|
| Effective top-edge tolerance | 0.2413 doc pt (`0.501 / scale`) | 0.501 doc pt |
| OverScroller landing error | 0.4980 doc pt = 1.0341 px | 0.4980 doc pt = 1.0341 px |
| Error within tolerance? | No — readout witness failed | Yes — readout remains page index 6 |
| `Fr16JumpStopMathTest` result | 7 tests, 1 failure (`build/f1_witness_before.log`, EXIT=1) | 7 tests, 0 failures (class XML + `build/f1_witness_after.log`, EXIT=0) |

The old failure is the new short-landscape assertion at
`Fr16JumpStopMathTest.kt:172` (fail-before log). The test also checks that a landing one whole
document point beyond the aligned stop is outside the slack, so it does not make every
predecessor position sticky.

## Gates

All required gates are `EXIT=0`. Logs contain complete Gradle output with START/END UTC and
load; no test filter or `FROM-CACHE` replay is present. Counts below were parsed from the
JUnit XML, not inferred from console output. The first four logs predate this salvage seat,
were checked complete, and postdate both modified source files; the truncated prior export
log had no END/EXIT and was re-run. Export and session were run with `--no-build-cache`, and
export test outputs were deleted first to remove the interrupted attempt's partial results.

| Gate | Log | XML verification | Result |
|---|---|---|---|
| `:ui:testDebugUnitTest` | `build/f1_ui_testDebugUnitTest.log` | 8 suites, 56 tests, 0 failures/errors | EXIT=0 |
| `:app:testDebugUnitTest` | `build/f1_app_testDebugUnitTest.log` | 49 suites, 325 tests, 0 failures/errors | EXIT=0 |
| `:app:frHarnessTest` | `build/f1_app_frHarnessTest.log` | 2 suites, 7 tests, 0 failures/errors | EXIT=0 |
| `:forms:test` | `build/f1_forms_test.log` | debug 32 + release 32 = 64 tests, 0 failures/errors | EXIT=0 |
| `:export:test` | `build/f1_export_test.log` | debug 11 + release 11 = 22 tests, 0 failures/errors | EXIT=0 |
| `:session:test` | `build/f1_session_test.log` | 7 suites, 43 tests, 0 failures/errors | EXIT=0 |
| `:app:assembleDebug` | `build/f1_app_assembleDebug.log` | APK built; no test task | EXIT=0 |

Total JUnit executions across the variant-aware module gates: **517, 0 failures/errors**.
Debug APK: `app/build/outputs/apk/debug/app-debug.apk`, 44,404,181 bytes, sha256
`df1c6612014689b72a1528c14b436c60c0532400041abd82aa5968090dc37739`.

Gate chronology (UTC):

- Existing complete gates: ui 13:45:57–13:46:08; app unit 13:46:09–13:48:30;
  harness 13:48:44–13:49:19; forms 13:49:20–13:49:51.
- Salvage re-run/missing gates: export 14:48:50–14:49:57; session
  14:51:54–14:52:30; assembleDebug 14:52:31–14:53:46.

`git diff --check` is clean. Only the two intended source/test files and this report are
committed; no merge or push is part of this lane.