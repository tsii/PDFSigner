2026-12-05T15:56:42Z | attempt=REV-F2-TESTISO-20261205T155642Z | seat=simple-review (my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda) | target=close-f2-testiso-2 @ 913fb80 | scope=test isolation only

# Review — F2 test isolation (branch close-f2-testiso-2, commit 913fb80)

**Reviewer seat:** simple review `my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda` (author != reviewer)
**Reviewed:** `913fb80` only (diff vs parent `a2a0498`), worktree `wt/close-f2`. Gradle not run by reviewer (read-only evidence audit).
**Verdict: PASS_WITH_CHANGES** — no P0/P1; one P2 (gate wiring), three P3.

## 1. Diff scope
`git show --stat 913fb80` = exactly 2 files, 46 insertions / 6 deletions:
- `app/build.gradle.kts` (test-task wiring + comments)
- `docs/SESSION_LOG.md` (2 lane lines)
No production Kotlin, no test source, no assertions, no resources. **Scope check: PASS.**

## 2. Kotlin DSL / wiring correctness
- `testDebugUnitTest` and `testReleaseUnitTest` each `exclude(...)` the three harness classes (`Fr78910HarnessTest`, `Fr11JumpHarnessTest`, `Fr10HandleResizeWitnessTest`); class-file patterns match the actual compiled names (verified against the produced XML file names).
- `frHarnessTest` re-`include`s all three; new `frHarnessReleaseTest` mirrors it via `testClassesDirs` / `classpath` from `testReleaseUnitTest` (correct for the release source set — verified the task executed and produced release-variant results).
- `maxHeapSize = "2g"` on both harness tasks (unchanged value, preserved on the new task).
- `mustRunAfter(appTest)` / `mustRunAfter(appReleaseTest)`: correct soft ordering, no hard dependency introduced (matches the pre-existing pattern; ordering intent is "harness after battery").
- `forkEvery = 1` valid Kotlin DSL property on `Test`; builds and runs (see §4).
- Both tasks are `tasks.register<Test>` inside `afterEvaluate`, identical to the existing `frHarnessTest` pattern; `appReleaseTest` provider is resolved lazily and is safe there.
- `group`/`description` present on the new task; `verification` group keeps it discoverable. **Wiring: PASS.**

## 3. Isolation vs exclusion — nothing is dropped
Per-variant XML counts (worktree `app/build/test-results/`), 2026-12-05:

| task | files | tests | failures | errors |
|---|---|---|---|---|
| testDebugUnitTest | 54 | 356 | 0 | 0 |
| testReleaseUnitTest | 54 | 356 | 0 | 0 |
| frHarnessTest | 3 | 10 (4+3+3) | 0 | 0 |
| frHarnessReleaseTest | 3 | 10 (4+3+3) | 0 | 0 |

- No `Fr78910*`, `Fr11Jump*` or `Fr10HandleResize*` XML in either shared task → exclusions took effect.
- Each harness task has exactly the three class files → each excluded class is re-covered (356+10 = 366 per variant, matching the reported numbers).
- **No accidental test loss found.** `FrPlaceEditWitnessTest` and the rest of the shared battery remain in `testDebugUnitTest`/`testReleaseUnitTest` (356/356 green), so the FR-10 production pin the comment promises is still in the battery.

## 4. Evidence audit (logs / XML)
- `build/f2_frharness_both.log` (15:40): `> Task :app:frHarnessTest` **and** `> Task :app:frHarnessReleaseTest` both *executed* (not UP-TO-DATE), `BUILD SUCCESSFUL in 1m`, 2 tasks executed. XMLs written 15:40:00 (`frHarnessTest`) and 15:40:21 (`frHarnessReleaseTest`), 10 tests each, 0 failures → the 10/10 claim for both variants is **evidenced by execution**, not by a cached task.
- `forkEvery=1` provenance: `build/f2_frharness_debug.log` (15:37) and `f2_frharness_release.log` (15:38) show `10 tests completed, 1 failed` — `Fr78910HarnessTest > FR-10 - a corner-handle drag on a re-activated placement drives beginRescale-rescaleBy FAILED` in both variants (the FR10→Fr78910 same-JVM pollution). `app/build.gradle.kts` mtime is 15:39:20, i.e. `forkEvery=1` landed *after* those red runs and *before* the green 15:40 runs. Chronology supports the comment/log claim. **Good evidence chain.**
- `build/f2_full_debug.log` (15:42) — `:app:testDebugUnitTest` executed, `:app:frHarnessTest UP-TO-DATE`, `BUILD SUCCESSFUL`, `build/f2_full_debug.exit` = 0.
- `build/f2_full_release.log` (15:54) — `:app:testReleaseUnitTest` executed, `:app:frHarnessReleaseTest UP-TO-DATE`, `BUILD SUCCESSFUL`, `build/f2_full_release.exit` = 0.
- Caveat (not a defect): in the two full-gate invocations the harness tasks were UP-TO-DATE, so the "356+10" figures combine a fresh battery run with the 15:40 harness results. Both sets of XMLs are from the same commit (working tree clean at HEAD 913fb80), so the claim holds; wording in SESSION_LOG could say "harness results reused (UP-TO-DATE)".
- Base: `913fb80^ = a2a0498` was main's head at branch time; main has since advanced 4 commits (`f71fdd3`, `0571581`, `93ee15b`, `118d248` — watchdog/duty-ledger only, `118d248` touches `docs/DUTY_LEDGER.md` only). No source drift, so the evidence is not stale against main.

## 5. Comments accuracy
Mostly accurate and specific. Two nits:
- "repro trio: FR10HandleResizeWitnessTest + …" and the new block use `FR10`, while the actual class (and the `include`/`exclude` lines and SESSION_LOG in one place) is `Fr10HandleResizeWitnessTest`. Harmless but inconsistent naming between comment and pattern.
- "FR10HandleResizeWitnessTest (test class Fr10HandleResizeWitnessTest)" is redundant.
- Claim "testReleaseUnitTest … unfiltered it failed 1-3 tests of this family depending on order" has no log in `build/` backing the *release-battery* count (only the isolated-harness red runs and a debug baseline exist). Soften to what was observed, or attach the run.

## 6. Findings

**P0:** none. **P1:** none.

**P2-1 — The combined gate is documentation-only; nothing in Gradle forces the harness tasks.**
Both harness tasks are `register`ed standalone and attached to no lifecycle task (`check`, `test`, or a `finalizedBy`/`dependsOn` edge). Before this commit the shared battery lost 2 classes; now it loses 3 in **both** variants, so an invocation of plain `./gradlew :app:test` or `:app:check` (or a CI job, or a future lane copying the usual command) silently runs 356+356 and reports green while the whole FR harness family — including the FR-10 witness — is skipped. The stated gate (`:app:testDebugUnitTest + :app:frHarnessTest`, release mirror) survives only in prose (`docs/PLAN_CLOSEOUT_2026-12-04.md`, `reports/FR12_FIX.md`, …). Suggested minimal change: `appTest.configure { finalizedBy(tasks.named("frHarnessTest")) }` and the release equivalent, or `tasks.named("check") { dependsOn(...) }` — one line each, no behaviour change when the tasks are named explicitly. If the board prefers not to widen `check` this cycle, record it as accepted debt with the reason in SESSION_LOG, so the next lane cannot read the diff as "battery is the gate".

**P3-1 — Naming inconsistency** `FR10HandleResizeWitnessTest` (comments, SESSION_LOG in one place) vs actual `Fr10HandleResizeWitnessTest` (patterns, XML, other SESSION_LOG mentions). Align to the class name.

**P3-2 — Redundant parenthetical** "(test class Fr10HandleResizeWitnessTest)" in the new FR-10 fork comment.

**P3-3 — Unevidenced release-baseline figure** ("unfiltered it failed 1-3 tests … depending on order") in the code comment: no matching log in `build/`. Either cite the run or reduce to "was order-sensitive in unfiltered release runs".

**P3-4 — Full-gate log wording:** the harness tasks were UP-TO-DATE in `f2_full_debug.log` / `f2_full_release.log`; SESSION_LOG presents "356+10" as a single run. Consider noting "harness UP-TO-DATE from the 15:40 focused run" (same commit, so the result stands).

## 7. Verdict
**PASS_WITH_CHANGES.** The change does exactly what it says: three fragile classes are isolated per variant, each battery stays at 356, each harness task runs the full 10 tests in its own per-class JVM, and both variants are green with executed evidence (15:40 focused run + 15:42/15:54 full runs, EXIT=0). No production or assertion changes. Merge may proceed; P2-1 should be closed or explicitly booked as accepted debt in this lane (it is a one-line addition), P3s are cosmetic and can ride along. Loop credit: **PASS_WITH_CHANGES (P2/P3 only) — does not count as a failed review pass** under the inherited loop accounting.

---

## 8. Delta review — 01bf792 (P2-1 closure) — 2026-12-05T16:00Z
Attempt SIMPLE-REVIEW-F2-P2CLOSURE-20261205T160034Z · seat: simple review (`my/...deepseek-v4.1-flash-1017-verda`) · author != reviewer · delta only (913fb80..01bf792), worktree `wt/close-f2`, branch `close-f2-testiso-2`. Gradle not run by reviewer.

**Scope of delta:** one file, `app/build.gradle.kts` (+12/−6): comment cleanups (P3-1/2/3) and two lifecycle edges inside the existing `afterEvaluate` block:
`appTest.finalizedBy(frHarnessTest)` and `appReleaseTest.finalizedBy(frHarnessReleaseTest)`. No source, resource, assertion or test-class changes (`git diff --name-only 913fb80 01bf792` = 1 file).

**KTS wiring validity:**
- Both targets are `tasks.register`ed earlier in the *same* `afterEvaluate` block, so `tasks.named("frHarnessTest")` / `("frHarnessReleaseTest")` resolve at configuration time; `finalizedBy(Object...)` accepts a `TaskProvider`. Valid and configuration-order safe.
- Ordering edges are one-way: `frHarnessTest mustRunAfter appTest`, `frHarnessReleaseTest mustRunAfter appReleaseTest`; neither harness task carries `finalizedBy`/`dependsOn` back to the battery → **no recursion** (no finalizer cycle; each harness task also has its own `testClassesDirs`/`classpath`, no shared `Test` mutation).
- **No skip path in the plain-invocation case:** `finalizedBy` schedules the finalizer also when the battery is UP-TO-DATE or FAILS, and there is no `onlyIf`/`enabled=false` on either harness task; the excluded family is therefore always re-run in its own fork. `-x testDebugUnitTest` (explicit exclusion) can still drop the pair — pre-existing Gradle semantics, not a regression (P3 note only).
- Residual nit: comment lines 145/147 still spell `FR10HandleResizeWitnessTest` while the class/patterns are `Fr10HandleResizeWitnessTest` — P3-1 fixed only in the reworked block.

**Dry-run evidence (`wt/close-f2/build/f2_dryrun.log`, mtime 16:00:25Z > commit 15:59:50Z, clean tree):** a *single* invocation schedules `:app:testDebugUnitTest` → `:app:frHarnessTest` (lines 175–176) and `:app:testReleaseUnitTest` → `:app:frHarnessReleaseTest` (lines 280–281); both variants in one task graph, harness immediately after its battery, `BUILD SUCCESSFUL`. Scheduling of the finalizers on the plain path is therefore evidenced; the earlier executed evidence (15:40 harness 10/10 both variants, 15:42/15:54 full gates) remains from 913fb80 and is not invalidated by a config-only delta.

**Findings:** P0 none · P1 none · P2 none (**P2-1 closed**). P3-a: comment naming `FR10…` at lines 145/147 still inconsistent. P3-b: dry-run proves scheduling only — one executed `:app:test`/`:app:check` run at 01bf792 is recommended before merge so the gate has executed evidence at this commit (no doubt about correctness, only custody). P3-c: cite `reports/SF01_PDF_BOUNDS.md` claim verified — that report records the unmodified `e641cda` release run failing 3 tests, all in this family, so the softened comment is accurate.

**Verdict: PASS_WITH_CHANGES** (P3 only; PASS credit not required). P2-1 is properly closed; merge may proceed. Loop ledger: P2/P3-only pass — does not count as a failed review pass.
