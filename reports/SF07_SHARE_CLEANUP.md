# SF-07 — per-share isolation and staging lifecycle cleanup

- **Finding/task:** F-07 / SF-07
- **Attempt:** `SF07-IMPL-20261205T091158Z` (`2026-12-05T09:11:58Z`)
- **Branch / baseline:** `sf-07-share-cleanup` / `e641cda15f1708a77ca590ddf4efaeab35c1459c`
- **Implementation route:** non-visual `sipgate/Amazon-FMR/Ergo`
- **Scope guard:** no UI redesign, R8/dependency changes, R3/fastlane files, merge, or emulator use.

## Design

### Per-share isolation (`ShareSender.kt`)

- A share now stages at `cache/share/<UUID.randomUUID()>/<leaf>.pdf`. The UUID is
  cryptographically random and is not derived from document data.
- The random child is created with an atomic `mkdir()`. An already-existing child
  fails closed instead of overwriting another share. `ExportNaming` and `stageName`
  keep their existing filename behaviour for normal share/save entries.
- Before writing, canonical containment is checked against both the canonical
  `cache/share` root and the exact random child. A leaf that resolves outside its
  own child (including a direct traversal-style name) is refused before any write.
  Write/URI-factory failures remove the newly created child and leave no grant.
- `clearStaged()` still deletes the private `cache/share` root. It is not called at
  export start, so it cannot race an active recipient.

### Lifecycle (`AppGraph.kt`, existing chooser wiring)

- Process-scoped `AppGraph` construction is the app-start cleanup seam. It calls
  `ShareSender(applicationContext).clearStaged()` before session load, hand-over
  handling, or `restoreOnLaunch()`. Thus a fresh process removes staged trees left
  by process death even though no chooser callback can arrive.
- Both existing S02 and S07 share entry points retain their
  `StartActivityForResult` callback. The callback ignores the result code, so both
  chooser completion and cancellation call `graph.onShareCompleted()`.
- Save remains direct SAF (`ACTION_CREATE_DOCUMENT`/`"wt"`); the share path still
  never arms `pendingSave`.

### FileProvider coverage (`file_paths.xml`)

The provider declaration remains exactly one `<cache-path name="share"
path="share/"/>`. This is deliberate: FileProvider resolves descendants
recursively, so every random child is covered without a new permission or a wider
root. Only the explanatory comment was updated.

## Witnesses

| Witness | Evidence |
|---|---|
| `ShareStagingIsolationTest` (3 tests) | Same-name/same-byte shares get different UUID v4 directories and distinct content URIs; a later share's directory lists only its own bytes; direct canonical traversal fails closed with no file written. |
| `AppSessionWiringTest` (7 tests) | Chooser cleanup removes active + stale nested trees; a fresh graph over the same private cache simulates process death and removes stale nested staging before launch restore. |
| `SaveShareWitnessTest` (7 tests) | Both S02 and S07 chooser entry points are pinned to the same result-agnostic cleanup callback; FileProvider XML still has exactly one root; share/save byte round-trips remain green. |
| `RExportWitnessTest`, `R1WireWitnessTest` | Nested staged paths replace old flat-path assumptions; edited names, long capped names, share grants, save/share decoupling, and chooser cleanup remain green. |
| `ShareFileProviderInstrumentedTest` (androidTest, compile-only in this lane) | Uses production `FileProvider.getUriForFile`, opens the nested content URI, and compares payload SHA-256. Actual ART execution is deferred to the exclusive emulator wave; **not claimed run here**. |

### Fail-before evidence

Before the production change, the new focused witnesses were executed against the
unmodified sources (`build/sf07_failbefore.log`): 9 tests ran and the expected 3
failed:

- `ShareStagingIsolationTest.later share directory cannot see earlier staged files`
- `ShareStagingIsolationTest.same-name shares use distinct random child directories and content uris`
- `AppSessionWiringTest.fresh process graph clears stale nested shares before launch restore (SF-07)`

The final XML for those same tests is green in both build variants.

## Gate evidence

All commands used `--offline` and ran one at a time. Final gate logs and the
machine-readable summary are under `build/sf07_*.log` (notably
`build/sf07_gate_summary.log`).

| Gate | Result | XML / artifact evidence |
|---|---|---|
| `./gradlew --offline :app:testDebugUnitTest` | **EXIT=0** (`build/sf07_app_debug.log`) | 50 classes, **330 tests, 0 failures, 0 errors, 0 skipped** (`build/sf07_debug_xml_summary.log`). |
| `./gradlew --offline :app:testReleaseUnitTest` | **EXIT=1, one pre-existing failure** (`build/sf07_app_release.log`) | 52 classes, 337 tests; the only failure is `Fr78910HarnessTest` FR-10 at line 746. Every SF-07 witness and all save/share classes have 0 failures (`build/sf07_release_xml_summary.log`). |
| Baseline `e641cda` full `:app:testReleaseUnitTest` | **EXIT=1, identical pre-existing failure** (`build/sf07_baseline_release.log`) | 51 classes, 332 tests, same single FR-10 assertion (`scale 1.0 -> 1.0`) and same line. Baseline XML copy: `build/sf07_baseline_release_unfiltered_failure_evidence.xml`. |
| `./gradlew --offline :app:assembleDebugAndroidTest` | **EXIT=0** (`build/sf07_app_androidtest.log`) | Instrumentation test APK assembled; SHA-256 `c44188fec23e3d6c16425dd760c607dfa4de91ff372085fe97ab0a69d1cb2914` (`build/sf07_apk_sha256.log`). |

The release failure predates this change and is not hidden by filtering: the app
build excludes `Fr78910HarnessTest`/`Fr11JumpHarnessTest` only from
`testDebugUnitTest`; the release task still includes the known order-sensitive
harness. The identical full unfiltered baseline failure is the comparison
evidence. No SF-07 production or test path touches the FR-10 overlay behaviour.

`:app:connectedDebugAndroidTest` was **not run** in this lane because the task
explicitly forbids emulator use. The new production-FileProvider nested-path/
payload-SHA witness is compiled into the androidTest APK for the later exclusive
emulator gate.

## Security invariants retained

- No cross-share filename overwrite or directory enumeration.
- No staged leaf at the old flat root path; no canonical escape.
- No stale active or process-death staging after chooser return/app start.
- One private FileProvider cache root; no new permission, export, or save path.
- Share payload bytes, edited leaf names, Save/SAF semantics, and both chooser
  entry behaviours are unchanged.