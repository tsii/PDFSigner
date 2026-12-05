# SF-02 — document-bound persisted save target

**Attempt:** `SF02-20261205T091206Z` (start 2026-12-05T09:12:06Z)  
**Branch:** `sf-02-save-target` (base `main` `e641cda`)  
**Scope:** finding F-02 only. No UI redesign, no R8/dependency changes, no R3/fastlane
files, no emulator use.

## Design

New `app/src/main/java/de/ii/pdfsigner/saveshare/SaveTargetStore.kt` replaces the bare
`save_target.txt` value with one versioned record:

```json
{"version":1,"documentUri":"<exact open URI string>","targetUri":"<exact SAF target URI string>"}
```

- Both URI strings are treated as opaque. They are never parsed, canonicalised,
  decoded, joined as paths, or logged by the store.
- `load(documentUri)` returns a target only when the JSON parses, `version` is the
  integer `1`, both fields are non-empty strings, and `record.documentUri` is an
  **exact** `String` match of the currently open URI. Every other case returns null
  without writing: legacy bare URI, empty file, malformed JSON, missing/null fields,
  unsupported/string version, and document mismatch.
- Writes are `save_target.txt.tmp` + atomic `renameTo(save_target.txt)` in the same
  app-private directory. A failed write throws; the prior valid record is never
  replaced by a partial one. There is no non-atomic fallback.
- `AppGraph.onOpened` drops the previous engine (`saveShare = null`), builds the new
  engine, calls the new explicit `clearSavedTarget()`, and only then restores a
  matching record. A foreign/legacy/malformed record therefore cannot authorise a
  picker-less re-save.
- `onSaveTargetPicked` requires the current `openUriString`, performs the existing
  SAF save, then persists `(openUriString, target)`. A persistence failure flows
  through the existing `save_failed:` warning path.
- `saveSession` persists the same pair. When the current engine has no target it
  calls `clearFor(currentUri)`, which removes only this document's own record; a
  foreign pair (A while B is open) survives, so warm A -> B -> A still restores A's
  own target while B never receives it.
- `forgetWip` clears the record (live + temp) and the WIP as before.
- `SafSave`/`SaveShareEngine` gain `clearSavedTarget()`; re-save still uses `"wt"`
  on the same URI and still refuses (`IllegalStateException`) before opening any
  stream when no target is bound.

## Safe migration

The chosen plan option is **ignore, then overwrite only after the next successful
explicit SAF save** (the alternative allowed by the plan was ignore + delete). A
legacy bare `save_target.txt` is never restored and is not rewritten or deleted
merely by opening a document. Once the user picks a destination through SAF, the
new bound record atomically replaces it. This keeps the fail-closed matrix
write-free and removes the ambiguous value after an explicit user action.

## Tests

New witnesses:

- `SaveTargetStoreTest` (6): missing/empty, legacy migration, malformed/missing/
  null/unsupported matrix, exact-URI matching (no normalisation), `clearFor`
  isolation, and failed-write preservation of the prior record.
- `SaveTargetBindingWitnessTest` (5):
  - **A -> B overwrite regression:** save A to TA; seed TA with sentinel bytes;
    open B in a fresh graph; `hasSavedTarget == false`; re-save refuses with
    `IllegalStateException`, no write open mode is recorded for TA, and TA remains
    byte-for-byte unchanged. B then saves only through a new picker result TB; TB
    changes while TA stays unchanged.
  - same-document cold restart restores TA and re-save opens it with `"wt"`;
  - warm A -> B -> A restores only A's own persisted pair;
  - legacy bare target is ignored and replaced only by an explicit SAF save;
  - process-death reopen restores WIP + target together, while an explicit B open
    gets neither and does not clobber A's pair.

Updated without weakening:

- `AppSessionWiringTest` OW-77 now pins the versioned document/target record and
  cold restore.
- `RExportWitnessTest` save entry now pins the bound record; its existing picker
  cancellation, save-failure/no-persist and no-share-arming assertions remain.

## Gate evidence

All commands used `ANDROID_HOME=/opt/android-sdk` and `--offline`. Test gates were
run one at a time with `--rerun-tasks --no-build-cache`; logs are in `build/`.

| Gate | Result | XML evidence |
|---|---|---|
| `:app:testDebugUnitTest` (full, unfiltered) | `EXIT=0`, 18m48s — `build/sf02_app_debug.log` | 51 suites / 336 tests / 0 failures / 0 errors / 0 skipped |
| `:app:testReleaseUnitTest` (full, unfiltered) | `EXIT=1`, 14m29s — `build/sf02_app_release.log` | 53 suites / 343 tests / 1 failure / 0 errors; all SF-02 and named witnesses green |
| `:app:frHarnessTest` (isolated harness family) | `EXIT=0`, 19m35s — `build/sf02_app_frHarness.log` | 7 tests / 0 failures (`Fr78910HarnessTest` 4 + `Fr11JumpHarnessTest` 3) |
| XML verification | `build/sf02_xml_verify.log` | named tests all executed: `SaveShareWitnessTest` 6, `RExportWitnessTest` 7, `AppSessionWiringTest` 6, `RWipRestoreWitnessTest` 4, plus the 11 new SF-02 tests |

### Pre-existing release failure (honest disclosure)

The only failure in the unfiltered release gate is
`Fr78910HarnessTest > FR-10 - a corner-handle drag on a re-activated placement
drives beginRescale-rescaleBy` (scale 1.0 -> 1.0), which is unrelated to F-02 and
is order/isolation-sensitive: the same class passes in its dedicated
`:app:frHarnessTest` fork. The complete unfiltered release gate was therefore also
run on the pinned baseline `e641cda` in a separate clean worktree
(`build/sf02_baseline_app_release_full.log`): `EXIT=1`, 332 tests, the **same single
failure**. It is pre-existing and was not hidden by filtering or by changing the
build/test configuration. The 11 additional tests in this branch all pass in both
variants.

Environment note: the worktree had no git-ignored PDFBox test assets; the pinned
`artifacts/pdfbox-android-2.0.27.0-assets` directory and `artifacts/cache` were
copied from the sibling checkout (the standard `tools/pdfbox_port_assets.sh` output)
so the existing tests could run. No toolchain install was needed.