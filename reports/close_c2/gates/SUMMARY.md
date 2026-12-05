# C2 readout follow-up — gate summary

Attempt `C2-READOUT-FOLLOWUP-20261205T185440Z`, branch `close-c2-impl`. No emulator used (C1 owns it).
All commands ran with `ANDROID_HOME=/opt/android-sdk`, `--offline --no-build-cache --rerun-tasks`, unfiltered.
The worktree's git-ignored `artifacts/` is a symlink to the pinned main-worktree artifact cache (PDFBox port assets);
no artifact content is committed.

| Gate | Log | Result | Tests |
|---|---|---|---|
| focused new/updated classes (`C2ReadoutRuleTest`, `Fr16JumpStopMathTest`, `PageJumpMathTest`, `Fr16JumpStopWitnessTest`, `Fr17AutoPlaceWitnessTest`) | `focused_readout.log` | EXIT 0, BUILD SUCCESSFUL | focused set green |
| `:app:testDebugUnitTest` | `testDebugUnitTest.log` | EXIT 0, BUILD SUCCESSFUL | 366 / 0 failed / 0 errors (55 classes) |
| `:app:testReleaseUnitTest` | `testReleaseUnitTest.log` | EXIT 0, BUILD SUCCESSFUL | 366 / 0 failed / 0 errors (55 classes) |
| `:app:frHarnessTest` | `frHarnessTest.log` | EXIT 0, BUILD SUCCESSFUL | 10 / 0 failed / 0 errors (3 classes) |
| `:app:frHarnessReleaseTest` | `frHarnessReleaseTest.log` | EXIT 0, BUILD SUCCESSFUL | 10 / 0 failed / 0 errors (3 classes) |

`testDebugUnitTest` also ran `frHarnessTest`, and `testReleaseUnitTest` also ran `frHarnessReleaseTest`; the two harness
logs are additionally the dedicated standalone runs above. Counts were read from the JUnit XML in
`app/build/test-results/<task>/` after the final runs. New C2 witnesses: `C2ReadoutRuleTest` 7/7,
`Fr17AutoPlaceWitnessTest` 6/6, `Fr16JumpStopWitnessTest` 6/6 (all green).