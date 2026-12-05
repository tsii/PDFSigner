# REVIEW — SF-07 (F-07 share staging isolation + cleanup)

- **Attempt:** `SF07-REV-20261205T114418Z` (`2026-12-05T11:44:18Z`)
- **Seat:** simple review `my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda` (author != reviewer)
- **Target:** `6e1f9cd7b01e39f04274cda9161aedd84e0ab85b` on `sf-07-share-cleanup` (worktree `wt/close-sf07`), base `e641cda`
- **Scope:** F-07 only. Mode: read-only apart from this file.
- **Verdict: PASS_WITH_CHANGES** (no P0/P1; P3 only)

## Verified

| Item | Evidence |
|---|---|
| Per-share isolation | `ShareSender.kt:71-76` stages at `cache/share/<UUID v4>/`; `mkdir()` is the atomic create and returns false on an existing child (no overwrite). |
| Canonical containment / traversal refusal | `ShareSender.kt:79-88` checks the canonical leaf against the canonical `share` root prefix **and** requires `parentFile == canonicalShareDir`; refusal precedes `writeBytes`. Witness `ShareStagingIsolationTest.kt:106-121` (`../../escaped.pdf` → IOException, nothing written). UI names are already separator-sanitised (`ExportNaming.kt:135-137`), so this is defense-in-depth. |
| Same-name isolation | `ShareStagingIsolationTest.kt:52-88`: two identical names/bytes get different UUID dirs and different URIs; later dir lists only its own leaf. |
| Fail-closed cleanup | `ShareSender.kt:96-100` deletes only the just-created child and rethrows; no URI on failure. `clearStaged()` (`:110`) removes only `cacheDir/share/` — never above it. |
| Process-start ordering | `AppGraph.kt:311-316`: cleanup in `AppGraph.init` before `sessionStore.loadResult()`; `AppGraphHolder` (`:1779-1786`) is a process singleton constructed in `MainActivity.onCreate:35` before `handleIntent`/`restoreOnLaunch` (`:50-53`). No `graph = null` reset anywhere → one cleanup per process, no per-recreation race with an in-flight chooser. |
| Chooser wiring | `PdfSignerApp.kt:173-175` (S07) and `:315-317` (S02) both use `StartActivityForResult` with `{ graph.onShareCompleted() }` (result-agnostic → completion and cancellation); pinned statically by `SaveShareWitnessTest` and behaviourally by `AppSessionWiringTest` (active + stale trees removed). |
| FileProvider root | `file_paths.xml` still exactly one `<cache-path name="share" path="share/"/>` (comment-only change); descendants are covered by the same root. |
| Zero-permission/offline policy | No manifest change at all (`git diff e641cda -- '*AndroidManifest.xml'` empty); no new permission, no network path touched. Save/SAF decoupling unchanged. |

## Gate evidence (present, internally consistent)

- `build/sf07_gate_summary.log`, `build/sf07_app_debug.log` EXIT=0 → `DEBUG XML: classes=50 tests=330 failures=0 errors=0 skipped=0`.
- `build/sf07_app_release.log` EXIT=1 → `RELEASE XML: classes=52 tests=337 failures=1`; sole failure `Fr78910HarnessTest.kt:746` FR-10 (`scale 1.0 → 1.0`).
- Baseline `build/sf07_baseline_release.log` EXIT=1 → `BASELINE e641cda RELEASE XML: classes=51 tests=332 failures=1`; same class, same line 746, same assertion string (`build/sf07_baseline_release_unfiltered_failure_evidence.xml` vs `build/sf07_release_unfiltered_failure_evidence.xml` — identical `failure message`). Baseline was run in a separate checkout `/tmp/sf07-baseline-e641cda`, so it is genuinely pre-existing.
- `build/sf07_app_androidtest.log` EXIT=0; androidTest APK sha256 `c44188fe…2914` (`build/sf07_apk_sha256.log`).
- No hidden filtering: `app/build.gradle.kts:164-173` excludes `Fr78910HarnessTest`/`Fr11JumpHarnessTest` only from **debug** (pre-existing), release includes them — which is exactly why the release run shows the baseline failure. Test count delta +5 (3 isolation + 1 wiring + 1 chooser-pin) matches the new tests, nothing removed.
- Fail-before evidence documented in `reports/SF07_SHARE_CLEANUP.md` (3 expected failures, `build/sf07_failbefore.log`) and the claim is scoped correctly ("final XML green in both variants").

## Findings

- **P0:** none.
- **P1:** none.
- **P2:** none.
- **P3-1** `ShareSender.kt:98` — a fail-closed `IOException` from `shareIntent` is not caught in `launchShare` (`PdfSignerApp.kt:228-230`), so it would surface as a main-thread crash. Unreachable today because the UI names go through `ExportNaming` sanitising, but note the contract for future callers.
- **P3-2** `AppGraph.kt:735-737` — `onShareCompleted()` uses `saveShare?`, so if the document were released while the chooser is open the tree is only reclaimed at next process start. Acceptable given the new startup cleanup; worth a comment.
- **P3-3** `ShareSender.kt:82-88` — canonical check and `writeBytes` are a check-then-use pair; a symlink swapped in between would bypass it. Not attacker-reachable inside the private app cache; informational only.
- **P3-4** `ShareStagingIsolationTest.kt:129` and `ShareFileProviderInstrumentedTest.kt:77` lack a trailing newline.
- **P3-5** Nested-path `FileProvider.getUriForFile` execution is compile-only in this lane; the runtime nested-grant proof must be carried by the exclusive emulator wave before release (documented, not claimed run — accepted).

## Conclusion

Scope F-07 is implemented as specified and evidenced: per-share random child, atomic create, canonical containment refusal, single provider root, process-start plus both chooser-callback cleanup, and unchanged zero-permission/offline policy. Gate evidence exists and the release failure is provably inherited from `e641cda`. Only cosmetic P3 items remain → **PASS_WITH_CHANGES**, mergeable after the P3 notes (no re-review required).
