# REVIEW — SF-07 REBASE DELTA (sf-07-share-cleanup rebased onto merged main)

- **Attempt:** `SF07-REBASE-REVIEW-20261205T151924Z` (`2026-12-05T15:19:24Z`), logged in `docs/SESSION_LOG.md`
- **Seat:** simple review `my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda` (author ≠ reviewer)
- **Target:** `cf0e2e4` ("SF-07: isolate staged share copies and clean on startup") on `sf-07-share-cleanup`, worktree `wt/close-sf07`, base `6b15e91` (merge SF-02, on top of SF-01 + SF-06)
- **Predecessor:** `6e1f9cd` → `reports/REVIEW_SF07.md` (PASS_WITH_CHANGES, P3-only)
- **Scope:** rebase delta only — isolation/cleanup/startup/chooser behaviour, SF-02 exact-URI save target, SF-06 AppLog, auto-merge resolutions, test strength, gate evidence. Read-only apart from this file. No Gradle executed by this seat (log evidence read instead).
- **Verdict: PASS_WITH_CHANGES** (P0/P1: none; one P2 evidence gap, P3 bookkeeping/cosmetic)

## Delta shape

`git diff main...HEAD` = 11 files, +481/−39. Only one commit above `6b15e91` (no rebase artifacts, no conflict markers in the lane's files, no duplicated functions in any changed test, AppGraph still has exactly the 2 pre-existing `init` blocks as on main).

| File | Change vs main |
|---|---|
| `saveshare/ShareSender.kt` | per-share `cache/share/<UUID>` child (`mkdir()` atomic), canonical containment refusal before `writeBytes`, fail-closed `deleteRecursively` + rethrow, `clearStaged()` doc widened to startup use |
| `ui/app/AppGraph.kt` | **+1 import, +6 lines**: `ShareSender(appContext).clearStaged()` as the first statement of the existing `init` block, before `sessionStore.loadResult()` |
| `res/xml/file_paths.xml` | comment only; still exactly one `<cache-path name="share" path="share/"/>` |
| tests | `ShareStagingIsolationTest` (new, 3), `ShareFileProviderInstrumentedTest` (new androidTest, compile-only), strengthened assertions in `RExportWitnessTest`, `R1WireWitnessTest`, `SaveShareWitnessTest`, +1 wiring test and +1 fresh-process test in `AppSessionWiringTest` |
| docs | `SESSION_LOG.md` line, `reports/SF07_SHARE_CLEANUP.md` |

## Confirmations

| Requirement | Evidence |
|---|---|
| SF-07 isolation intact | `ShareSender.kt:65-95`: `mkdir()` on a random UUID child under canonical root, containment check requires canonical leaf prefix **and** `parentFile == canonicalShareDir`, refusal precedes `writeBytes`; failure deletes only that child and returns no URI. |
| Startup cleanup intact | `AppGraph.kt:326-332` — clearStaged() is the first `init` statement, before `loadResult()`; `AppGraphHolder` (`:1838-1842`) is still a process singleton with no `graph = null` reset, so cleanup is once per process and cannot race an in-flight chooser on activity recreation. Verified the only production construction site is the holder. |
| Chooser behavior intact | `PdfSignerApp.kt:174-175` and `:316-317` unchanged (`git diff` empty for that file) — both entries use `StartActivityForResult` with result-agnostic `{ graph.onShareCompleted() }`; `AppGraph.onShareCompleted()` (`:787-789`) still calls `saveShare?.clearStagedShares()`. `SaveShareWitnessTest`'s static "count == 2" pin re-derived by this seat mechanically over the current file → count 2 (PASS). |
| SF-02 exact-URI save target intact | `AppGraph.kt:302` store, `:443` load by document URI, `:757-768` `saveTargetStore.save(documentUri, ...)` only after a successful save, `:1758-1769` persists `(uri, target)` pair else `clearFor(uri)` — all untouched by this delta (AppGraph diff confined to import + init). |
| SF-06 AppLog migration intact | no `android.util.Log` / `Log.d|v|i|w|e(` left anywhere in `app/src/main/java` (rg clean, `AppLog`/`WatchdogLog`/`Logger` excluded); the touched `AppGraph` share/save error path still uses `AppLog.w("AppGraph", "save_failed", e)`. No `Log` import reintroduced. |
| No test weakened | Every changed assertion got stricter: flat-path existence checks became "exactly one file, nested one level under the canonical root, at a random child, not at the legacy path" plus "staging root removed". `stagedShareFiles().single()` throws on 0 or >1, so the new helpers cannot pass vacuously. New coverage: per-share isolation/traversal refusal (3), process-start cleanup, completion-and-cancellation cleanup of active *and* stale trees. No test deleted, no expected-failure added, debug-only test excludes unchanged (`app/build.gradle.kts`). |
| No product behavior changed by conflict resolution | The only production delta beyond SF-07's own intent is the init-block call; `onShareCompleted`, save-target persistence and AppLog call sites are byte-identical to main. |

## Gate evidence (read, not run)

- `build/sf07_rebase_tests.out`: `debug EXIT=0`, `androidTest EXIT=0`, `DONE`.
- `build/sf07_rebase_tests.log`: `BUILD SUCCESSFUL in 1m`; `app/build/test-results/testDebugUnitTest/*.xml` (15:17, post-rebase) → `RExportWitnessTest 7`, `ShareStagingIsolationTest 3`, `AppSessionWiringTest 7` = **17 tests, 0 failures, 0 errors, 0 skipped** (re-counted from XML by this seat).
- `build/sf07_rebase_androidtest.log`: `:app:assembleDebugAndroidTest` → `BUILD SUCCESSFUL in 39s`; the artefact exists at `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` (sha differs from the pre-rebase one, as expected).
- Predecessor full-suite evidence (`build/sf07_gate_summary.log`, 11:41, pre-rebase) is unchanged and still shows `APP DEBUG XML: classes=50 tests=330 failures=0`, `SaveShareWitnessTest 7/0`, release failure provably inherited from the baseline — used only as P3-1 background, not as a substitute for the rebase gate.

## Findings

- **P0:** none.
- **P1:** none.
- **P2-1 (evidence gap):** the rebase gate exercised only the three focused classes. `R1WireWitnessTest` and `SaveShareWitnessTest` are also modified by this commit; both *compiled* (unit-test compilation covers all sources) but were not *executed* against the current main. This seat reduced the risk mechanically — the `SaveShareWitnessTest` chooser-count pin still evaluates to 2 on the rebased `PdfSignerApp.kt`, and `R1WireWitnessTest`'s changed block runs with a single `buildGraph()` per test (`:248`, `:307`, `:439`), so the new `AppGraph.init` staging wipe cannot empty the staged tree before its `assertEquals(1, ...)`; `RExportWitnessTest` clears staging per loop iteration (`:342`). Non-blocking for the merge, but run `:app:testDebugUnitTest` (full debug suite) once on `cf0e2e4` before or immediately after merge to close the gap on the record.
- **P3-1 (bookkeeping, rebase resolution):** the `docs/SESSION_LOG.md` merge appended the SF-07 start line with its original `2026-12-05T09:11:58Z` stamp to the end of the file, after the 14:27Z SF-06 entries and without the `- ` bullet/blank-line style of its neighbours — the log is now chronologically out of order at that tail. Harmless, but it reads like a lost edit.
- **P3-2 (carried, previously accepted):** `ShareSender.kt:98` fail-closed `IOException` is still not caught in `PdfSignerApp.launchShare`; `onShareCompleted` still uses `saveShare?` (tree only reclaimed at next start if the document was released); canonical check → `writeBytes` remains check-then-use (not attacker-reachable in private cache).
- **P3-3 (carried):** `ShareStagingIsolationTest.kt` and `ShareFileProviderInstrumentedTest.kt` still lack a trailing newline (re-verified: final byte `}`).
- **P3-4:** `ShareFileProviderInstrumentedTest` (nested `FileProvider.getUriForFile` + grant read) is compile-only in this lane; the runtime proof still has to be carried by the exclusive emulator wave. Documented as such in the test KDoc, not claimed as run.
- **P3-5 (cosmetic):** `AppSessionWiringTest` hardcodes `"share"` instead of `ShareSender.STAGE_PATH` in the new/edited cleanup tests — drift risk if the stage constant ever moves.

## Conclusion

The rebase is faithful: SF-07's isolation/cleanup/startup/chooser contract, SF-02's document-bound save target and SF-06's AppLog migration are all intact, the auto-merges in `AppGraph.kt`, `RExportWitnessTest.kt`, `AppSessionWiringTest.kt` and `SESSION_LOG.md` reduced to one import plus one init statement and stricter assertions, and neither gate log contradicts that. No test was weakened and no product behavior changed by the conflict resolution. Only a P2 evidence gap on two modified-but-not-executed witness classes and cosmetic P3s remain → **PASS_WITH_CHANGES**; mergeable after a full `:app:testDebugUnitTest` run is on the record.
