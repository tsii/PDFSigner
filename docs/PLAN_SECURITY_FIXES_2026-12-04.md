# Security-fix implementation plan — F-01, F-02, F-06, F-07

**Planner attempt:** `secfix-20261204-090548`  
**Log:** `2026-12-05T09:05:48Z` — SECURITY-FIX PLANNER attempt started (the requested date is the plan/operator-instruction date; this timestamp is the container clock).  
**Planning baseline:** main `e641cda15f1708a77ca590ddf4efaeab35c1459c`; static/read-only inspection only. No Gradle or device run was performed by this planner.  
**Authority/scope:** `docs/security/SECURITY_AUDIT_2026-12-04.md` and `docs/security/DISPOSITION_2026-12-04.md`. F-03 is rejected and must not be implemented. F-04/F-05/F-08/F-09/F-10, R8, dependencies, encoding, tooling, manifest intent filters, exporter restructuring and visual changes are excluded.

## 1. Shared rules, routes and evidence standard

- The orchestrator creates one worktree per task. Implementation is non-visual: **`sipgate/Amazon-FMR/Ergo`** for every task. No `my/China-GLM5.4` visual lane is needed: existing Corrupt/Missing dialogs, SAF picker, re-save and share UI remain unchanged.
- Review: F-01/F-02/F-06 use **complex review `my/China-Deepseek-v4-pro`**; if unavailable use only **`cortecs/deepseek-v4-pro-0813`**. F-07 uses **simple review `my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda`**. Author != reviewer. Two failed passes with open P0/P1 findings trigger the independent Kimi escalation rule; P2/P3-only passes do not consume a loop.
- Every task first adds its focused witness and records fail-before output against the unmodified baseline where practical. Error-injection and limit tests must be deterministic and small. Do not allocate a fixture anywhere near the production byte cap.
- Proposed limits below are policy choices with stated rationale, **not measurements**. Device/cache/headroom validation is explicitly listed under OPEN_QUESTIONS; no silent claim of comprehensive parser-bomb prevention is allowed.
- Keep all existing behaviour outside the hostile/over-limit cases, including the FR-15 cache accounting: 128 MiB surface cache and 32 MiB provider cache (`TileCache.kt:15-21`; `PdfRendererTileSource.kt` companion constants). Do not alter tile sizes, rendering, zoom, lifecycle or design strings.

## 2. Dependency-ordered execution waves

| Wave | Tasks | Parallelisation / dependency | Merge gate before next stage |
|---|---|---|---|
| 0 | Orchestrator pins baseline and creates four worktrees | No implementation dependency | Baseline SHA and focused fail-before evidence booked |
| 1 | **SF-01**, **SF-02**, **SF-06**, **SF-07** | All four may implement/review in parallel. SF-01 owns `:pdfbox` open internals; the other three own app seams. AppGraph/test overlaps are resolved at integration, not by widening task scope | Each task: focused witnesses + affected module debug/release unit tests + review verdict |
| 2 | Integration in the single order below | Sequential rebases/conflict resolution; no independent redesign | Full unfiltered JVM/build gate on the merged tree |
| 3 | Security instrumentation + release/manual security E2E | **Exclusive use of `emulator-5560`**; install/run security suites first, then release-log/save/share smoke | All emulator evidence green; then release the device lock |
| 4 | R3 marketing production | Starts only after Wave 3 completes and `emulator-5560` is explicitly released. Never share the device concurrently with security runs | Separate R3 evidence; no security source changes |

**One integration/merge order:** `SF-01 -> SF-06 -> SF-02 -> SF-07`. This lands the parser foundation first, then the cross-cutting logger, then the persistence semantics, then the smaller staging delta. Rebase SF-02 and SF-07 onto the already integrated AppGraph/Fr15 changes and rerun their focused tests; do not resolve conflicts by dropping a log gate, URI binding, or cleanup callback.

---

## 3. SF-01 — bounded open, resource-failure mapping and restore disarm

**task_id:** `SF-01`  
**finding:** F-01  
**estimated complexity:** Medium/high (parser ownership + process-death semantics), one implementation lane, complex review.

### Exact files/seams and current evidence

1. `core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxDocumentSource.kt:37-39` documents main-memory loading; `:61-71` performs `opener.open(uri).use { it.readBytes() }` then `PDDocument.load(bytes)`; `:73-90` owns replacement/close.
2. `core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/UriStreamOpener.kt:21-28` is the sole injected stream seam and carries no size/metadata contract.
3. `app/src/main/java/de/ii/pdfsigner/ui/document/real/DocumentEngine.kt:36-40` constructs the resolver opener; `:63-90` constructs a fresh source, opens, obtains the PFD, enumerates every MediaBox, and catches only `Exception`; `:88` currently logs URI/message (SF-06 will replace that line).
4. `app/src/main/java/de/ii/pdfsigner/ui/app/DocumentOpener.kt:54-88` runs open/prepare off-main; `:61-69` catches only `Exception` from preparation.
5. `app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt:296-299` holds `pendingRestore`; `:310-316` loads it at graph construction; `:373-377` reopens without first disarming persistence; `:411-416` consumes it only after a successful open; `:508-511` clears it on failed-open only indirectly/not at all today.
6. Tests: extend `core/pdfbox/src/test/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxDocumentSourceTest.kt`, `app/src/test/java/de/ii/pdfsigner/ui/app/DocumentOpenerTest.kt`, and `app/src/test/java/de/ii/pdfsigner/RWipRestoreWitnessTest.kt`; add a focused `DocumentEngine` outcome-policy test only if the real resolver cannot be hosted safely by Robolectric.

### Minimal robust design

**A. Hard limits (single immutable `DocumentOpenLimits` value in `:pdfbox`, production defaults used by app):**

- `MAX_DOCUMENT_BYTES = 128 MiB (134,217,728)`: within the audit's suggested 100–200 MiB range; generous for normal forms and many scanned documents while putting a finite ceiling on source bytes. Exactly 128 MiB is accepted; 128 MiB + 1 is refused.
- `MAX_PAGES = 1,000`: bounds the eager MediaBox list and downstream one-page-at-a-time UI work while retaining a high ceiling for legitimate reports/forms. Page count is checked immediately after `PDDocument.load` and **before** `0 until pageCount` in DocumentEngine. Over-limit documents close and map to Corrupt.
- `PDFBOX_MAIN_MEMORY_BYTES = 32 MiB`: finite parser main-memory budget, deliberately below the existing tile caches and ordinary app heap needs.
- `PDFBOX_SCRATCH_BYTES = 256 MiB`: 2× source-byte cap, allowing parser scratch spill without unbounded storage. This is a budget ceiling, not a pre-allocation.

**B. Preflight plus enforced streaming bound; remove production `readBytes`:**

- In `DocumentEngine`, query `OpenableColumns.SIZE` for the incoming URI before source open. A known value above `MAX_DOCUMENT_BYTES` returns Corrupt without opening/parsing the stream. Unknown, negative, absent, or lying metadata is not trusted.
- Inject an app-owned scratch directory, `File(cacheDir, "pdfbox-scratch")`, into `PdfBoxDocumentSource`. The core class remains Android-free apart from its existing module setup: only `java.io.File` crosses the constructor.
- Replace `readBytes`/`PDDocument.load(ByteArray)` with `PDDocument.load(InputStream, MemoryUsageSetting.setupMixed(32 MiB, 256 MiB).setTempDir(scratchDir))`, using the API signature confirmed by compilation against the pinned existing port; no dependency upgrade.
- Wrap the opened stream in a small local counting/limited `InputStream` that throws `IOException` on the first byte above the cap. Thus metadata is an early optimisation, not the security boundary. Use normal `use`/close and PDDocument cleanup on every failure. No multi-GB copy is created.
- Create the scratch dir safely and ensure it is outside FileProvider's `cache/share/` scope. PdfBox-owned scratch files close/delete with the document; best-effort removal of stale files in this dedicated directory is permitted only at process/graph startup, never while another open is active.

**C. Failure mapping and existing UX:**

- In `PdfBoxDocumentSource`, translate stream/parse `IOException`, over-limit conditions, `OutOfMemoryError`, and `StackOverflowError` into `DocumentOpenException` without embedding document URI or parser-controlled message text. Preserve cause only for in-process classification/debugging. Do not catch arbitrary `Throwable`.
- In `DocumentEngine.openWithOutcome`, close the fresh source/PFD on all failures and add explicit `OutOfMemoryError`/`StackOverflowError` handling mapping to `Outcome.Corrupt`; existing `FileNotFoundException`/`SecurityException` cause-chain mapping remains Missing.
- In `DocumentOpener`, map the same two Errors escaping `prepare` to Corrupt, token-check exactly as for Exception, and never deliver a stale session. This is not a promise that every OOM is recoverable; it is a best-effort boundary with deterministic injected witnesses.
- Reuse the existing generic Corrupt dialog. No size/page-specific UI, new string, or visual acceptance is introduced.

**D. One-shot crash-loop disarm:**

- `restoreOnLaunch` must atomically consume the one-shot restore before starting the heavy reopen: take the pending state into a separate `restoreInFlight` candidate, set `pendingRestore = null`, and clear the persisted WIP through `sessionStore.clear()` **before** `opener.open`. A process death during that open therefore starts with no automatic hostile reopen.
- On the matching successful `onOpened`, apply `restoreInFlight` exactly where `pendingRestore` is currently matched/applied, then clear the candidate; normal commits persist a fresh session. On failed open, superseding user open, release, or mismatched URI, discard the candidate. Explicit hand-over intents retain priority in `MainActivity`.
- This deliberately trades recovery of that WIP for crash-loop safety only when the restored document must be reopened. Document this edge in the implementation report; do not silently keep a second persistent copy that would re-arm the loop.

### Tests / witnesses (small synthetic inputs only)

- Known oversized metadata: fake resolver/cursor reports `MAX_DOCUMENT_BYTES + 1`; assert Corrupt and that neither input stream nor PFD open occurs.
- Unknown/zero/exact-limit metadata policy tests. A configurable **test-only small limit** (e.g. 16 bytes) proves an unknown-size stream is accepted through its last allowed byte and refused on the next; no large array/stream.
- A tiny synthetic non-PDF and valid `TestPdfs.blankPages` prove mixed-load success/failure. Constructor-injected test limits (`maxPages = 2`) with a three-page synthetic PDF prove over-cap close/Corrupt; a two-page boundary passes. Production constants are separately asserted to the values above.
- Openers that directly throw `OutOfMemoryError` and `StackOverflowError` prove Corrupt mapping without allocating. Repeat at `prepare` in `DocumentOpenerTest`; prove newest-token behaviour still wins.
- Assert scratch settings/dir reach the loader through a narrow injectable loader seam if needed; otherwise the emulator witness verifies real PdfBox mixed loading. Assert no source byte array/readBytes remains in the production open path by source inspection, not as the sole behavioural witness.
- Restore witnesses: (1) normal cold WIP restore still reapplies field/ink/free-text/signature state and re-save data when paired with SF-02; (2) injected open failure consumes the one-shot restore and a fresh graph does not reopen; (3) simulated process death after disarm sees empty session storage; (4) a different explicit document cannot consume the candidate; (5) no automatic retry loop after Corrupt.
- Existing open, forms, session, multipage and tile-cache suites are regression witnesses. Instrumentation opens a small valid PDF and malformed PDF through the production resolver and verifies generic error UX plus no crash/restart.

### Edge cases, invariants, gates and dependencies

- Covered: lying/changing/growing providers, unknown size, exact boundaries, zero pages, excessive pages, stale opens, scratch close on failure, temporary VIEW grants, process death after disarm, and recovery best effort under memory pressure.
- **Security invariants:** source bytes <= 128 MiB; PdfBox main/scratch budgets finite; page enumeration <= 1,000; no persistent automatic reopen survives a failed/crashed restore; current valid document is never closed/replaced by a stale outcome; no change to 128/32 MiB tile bounds.
- **Task gates:** `:pdfbox:testDebugUnitTest`, `:pdfbox:testReleaseUnitTest`, `:app:testDebugUnitTest`, `:app:testReleaseUnitTest`, all unfiltered; focused tests forced to execute. No dependency/build-file change.
- **Dependencies:** none. SF-06 must preserve SF-01's redacted failure handling when rebasing. SF-02 adds the same-document restore witness after merge.

---

## 4. SF-02 — document-bound persisted save target

**task_id:** `SF-02`  
**finding:** F-02  
**estimated complexity:** Medium (migration + lifecycle + overwrite witness), complex review.

### Exact files/seams and current evidence

- `app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt:293` defines single-file `save_target.txt`; `:379-405` rebuilds the engine and restores any stored target on every `onOpened`; `:699-716` writes the bare target after save; `:1696-1706` (`saveSession`) rewrites/deletes the same bare value; `:567-570` deletes it in `forgetWip`.
- `app/src/main/java/de/ii/pdfsigner/saveshare/SafSave.kt:43-51` exposes the in-memory target and accepts any restore; `:89-106` reSave truncates the remembered URI with `"wt"`.
- `app/src/main/java/de/ii/pdfsigner/saveshare/SaveShareEngine.kt:53-63` exposes restore/hasSavedTarget; `:87-88` preserves reSave.
- Existing witnesses to update without weakening: `app/src/test/java/de/ii/pdfsigner/ui/app/AppSessionWiringTest.kt:203-225`, `RExportWitnessTest.kt:250-276`, and other tests that currently expect raw `save_target.txt` contents.

### Minimal robust design

- Add one small `SaveTargetStore` (preferred new file under `app/src/main/java/de/ii/pdfsigner/saveshare/`) rather than spreading parsing through AppGraph. Persist a versioned record containing **both exact URI strings**: `{version:1, documentUri:<openUriString>, targetUri:<target>}`. JSON via platform `org.json` is sufficient; URI strings remain opaque and are never canonicalised, decoded, joined as paths, or logged.
- Use the existing `save_target.txt` pathname for migration simplicity, but write temp + atomic rename (following the existing session-store pattern) so a crash cannot leave a syntactically valid target detached from its document. A failed persistence write is surfaced through the existing save-failure path and must not replace the prior valid record with a partial one.
- `load(documentUri)` returns a target **only** when parsing/version succeed and `record.documentUri == currentlyOpenedUri.toString()`. Otherwise the engine has no saved target and Save follows the existing SAF picker path.
- In `onOpened`, explicitly establish the no-target state before any restore: the freshly built `SaveShareEngine` starts null; if a reusable engine is ever introduced, call an added `clearSavedTarget()` before loading. Never carry the previous engine/target across documents. Restore only from the matching record.
- `onSaveTargetPicked` requires non-null current `openUriString`, saves through SAF as today, then persists `(openUriString,target)`. `saveSession` uses the same pair. `forgetWip` clears both target and WIP as today.
- **Safe migration:** a legacy file containing only one URI is ambiguous and must never be restored. Ignore and delete it (or overwrite it only after the next successful explicit SAF save). The user reselects a destination once; no silent guess that the current document owns it. Malformed/newer-version records likewise fail closed without throwing during open.

### Tests / acceptance witness

- **A→B overwrite regression:** save A to target TA and persist the pair; open B in a fresh graph; assert `hasSavedTarget == false`; seed TA with sentinel bytes and verify a reSave attempt refuses/no output stream opens and TA remains byte-for-byte unchanged. Save B only after a new picker result TB; assert TB changes and TA does not.
- Same-document cold restart restores the target and reSave still opens TA in `"wt"`; warm A→B→A restores only A's own persisted pair if it still exists, never B's.
- Legacy bare target, empty, malformed JSON, missing fields, unsupported version, nulls, and document mismatch all yield no target and no write. Same URI exact match succeeds; different URI spelling does not get normalised into a match.
- Save failure does not persist a new pair; picker cancellation preserves current semantics; `forgetWip` deletes the pair; successful SAF grant/reSave tests remain green.
- Restore/process-death integration with SF-01: matching document reapplies both WIP and target; failed/disarmed restore cannot leak the old target to an explicit B open.

### Security invariants, gates and dependencies

- A target can authorise picker-less overwrite only for the exact document URI with which it was saved. No legacy/malformed/mismatched record can authorise a write. SAF `ACTION_CREATE_DOCUMENT`, persistable read/write grants and `"wt"` same-document re-save remain unchanged.
- **Task gates:** unfiltered `:app:testDebugUnitTest` and `:app:testReleaseUnitTest`; existing `SaveShareWitnessTest`, `RExportWitnessTest`, `AppSessionWiringTest`, `RWipRestoreWitnessTest` must execute.
- **Dependencies:** none at implementation; integrate after SF-06 and rerun the combined cold-restore witness with SF-01.

---

## 5. SF-06 — release log suppression/redaction without R8

**task_id:** `SF-06`  
**finding:** F-06  
**estimated complexity:** Medium (cross-cutting inventory + variant proof), complex review.

### Complete relevant production call-site inventory at baseline

| File | Current lines | Sensitive/diagnostic content |
|---|---|---|
| `app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt` | 404, 672, 715, 1415 (four calls; audit's fifth reference is historical) | parser/storage exception messages; field qualified name |
| `app/src/main/java/de/ii/pdfsigner/ui/app/DocumentOpener.kt` | 62 | preparation/parser exception message |
| `app/src/main/java/de/ii/pdfsigner/ui/document/real/DocumentEngine.kt` | 88 | full document URI + exception message |
| `app/src/main/java/de/ii/pdfsigner/saveshare/SafSave.kt` | 85 | target URI + exception message |
| `app/src/main/java/de/ii/pdfsigner/ui/document/real/PdfRendererTileSource.kt` | 230, 296-300, 338 | throwable messages; numeric request/geometry diagnostics |
| `app/src/main/java/de/ii/pdfsigner/ui/document/surface/Fr15TileLog.kt` | 86, 99 | FR15TileRender / FR15TileAudit debug hooks |

The sweep covered `android.util.Log` and `Log.[vdiewtf]` in `app/src/main`, `core`, `ui`, and `ink`. `core/pdfbox-shims/.../android/util/Log.kt` is test-only; test/androidTest and separate `ui-preview` logs are not shipped app call sites. Third-party library-internal logging cannot be rewritten in this scope and is a residual item, not silently claimed fixed.

### Minimal robust design

- Add one small app-owned `AppLog` wrapper using `de.ii.pdfsigner.BuildConfig.DEBUG`. Every listed call site routes through it; no direct production `Log.*` remains in these files. **No Proguard/R8/build dependency change.**
- Warning methods emit only when `BuildConfig.DEBUG`; release is a no-op. Messages passed by callers are fixed event codes plus non-sensitive numeric/class data. Throwable rendering is limited to `throwable.javaClass.name`, never `message`, `stackTrace`, URI, field name, document text, or parser strings. Prefer evaluating any verbose detail inside a debug-only lambda so release neither formats nor logs it.
- Remove URI and qualified-name interpolation at the call sites in all variants; debug retains useful stable event identity and exception class. Existing user-facing warning/export error state is not a log and remains functionally unchanged (no SF-09 text/encoding work).
- Gate both `Fr15TileLog.render` and `.audit` with `BuildConfig.DEBUG` inside the two thin emitters. Keep pure formatters unchanged so existing FR15 debug witnesses, tags and numeric fields continue to pass; release emits neither tag.
- Numeric tile request/page/geometry lines are not URI/field leaks, but their release emission is still disabled. The tile render catches and behaviour remain untouched.

### Witness strategy

- New `AppLog`/release-gating Robolectric tests run in **both debug and release unit variants**, using canary strings such as `content://private/Alice-contract.pdf`, `secretField`, and `attackerControlledParserToken`: debug contains only the approved stable event/class evidence and none of the canaries; release `ShadowLog` is empty.
- FR15 tests assert formatter output unchanged; existing debug `Fr15ProviderWitnessTest` and `Fr15SurfaceWitnessTest` prove hooks still emit. A release-variant emitter test proves zero `FR15TileRender`/`FR15TileAudit` entries.
- Static source witness inventories direct `Log.*` calls and fails if any remain in production app sources outside the single wrapper. It must parse code rather than count KDoc/test occurrences.
- Emulator/manual release witness: clear logcat; install the merged **release** APK; open a canary-named valid and malformed PDF, cause a safe field/open failure, render, save and share; capture the app PID's complete logcat. Assert none of the URI, display-name, field, target, or attacker parser canaries and no FR15 tags. Repeat on debug and prove FR15 tags/stable diagnostics remain. Logcat capture is evidence, not a substitute for unit tests.
- **Security invariant:** no app-authored release log contains document/target URIs, field names, exception messages, or parser-controlled text; FR15 hooks remain available only in debug. No R8 assumption.

### Gates and dependencies

- Unfiltered `:app:testDebugUnitTest` and `:app:testReleaseUnitTest`; `:app:assembleRelease`; existing FR15 suites. Integrate after SF-01 so its new failure paths use AppLog too. No visual review.

---

## 6. SF-07 — per-share isolation and staging lifecycle cleanup

**task_id:** `SF-07`  
**finding:** F-07  
**estimated complexity:** Low/medium, simple review.

### Exact files/seams and current evidence (including already-fixed cleanup)

- `app/src/main/java/de/ii/pdfsigner/saveshare/ShareSender.kt:54-58` stages directly as `cache/share/<name>.pdf`; `:66-68` recursively deletes the root.
- Chooser cleanup is **already present on current HEAD**, despite the audit's static wording: `PdfSignerApp.kt:173-175` (S07) and `:315-317` (S02) call `graph.onShareCompleted()`; `AppGraph.kt:724-730` delegates to `SaveShareEngine.clearStagedShares`; `SaveShareEngine.kt:90-91` calls `clearStaged`. Preserve these paths and update their tests for random directories; do not add a second competing cleanup mechanism.
- Missing cleanup remains cold/app start: `MainActivity.kt:28-55` currently performs no staging cleanup before intent handling/restore.
- `app/src/main/res/xml/file_paths.xml:8-11` has exactly one `<cache-path name="share" path="share/"/>`; keep it unchanged. Random child directories remain covered by this root.
- Tests: `SaveShareWitnessTest.kt:313-345` assumes a direct fixed file; `RExportWitnessTest.kt:309-343,450-465` likewise; `AppSessionWiringTest.kt:227-241` already witnesses chooser cleanup.

### Minimal robust design

- In `ShareSender.shareIntent`, create `cache/share/<cryptographically-random-UUID>/<sanitised-name>.pdf` using `UUID.randomUUID()` (122 random bits; no document-derived directory). Keep `ExportNaming` and `stageName` unchanged. Create only this child, write bytes, and pass the file to the existing FileProvider seam.
- Verify canonical containment (`staged.canonicalFile` under canonical share root + separator) before writing/resolving; fail closed on mkdir/write/containment errors. The returned grant remains one file URI with `FLAG_GRANT_READ_URI_PERMISSION`; never grant a directory or widen FileProvider XML.
- Keep `clearStaged()` deleting the entire private `cache/share/` root. Both chooser callbacks continue to invoke it on result (completed or cancelled).
- At process/app startup, before any hand-over or restore, call `ShareSender(applicationContext).clearStaged()` from `MainActivity.onCreate` (or exactly once in `AppGraph` construction; choose one and witness it). This handles process death/no chooser callback. Repeated configuration cleanup is harmless, but the once-per-process AppGraph init is preferred to avoid needless activity-level I/O.
- Do not clear at export start or while a chooser is active. Preserve Save as direct SAF (never staged), both Share entries, edited names and byte-for-byte payloads.

### Witnesses

- Two shares with identical names/bytes receive different random subdirectories and different content URIs; both canonical paths are beneath `cache/share/`, no staged file is directly at the old root level, and a directory listing from one child cannot see another share's bytes.
- FileProvider instrumentation on `emulator-5560` resolves the actual nested file URI, opens it through the grant, and verifies payload SHA-256; XML remains exactly one root cache path. Robolectric retains its injected URI factory and validates canonical paths/intents.
- Lifecycle: chooser result from each entry deletes the active and stale staged trees; cancellation does the same. Seed stale nested files, create a fresh graph/process, and assert startup cleanup removes them before open/restore. Simulate process death by recreating the graph rather than relying on actual process kill in unit tests.
- Save/SAF reSave never creates share files; share never arms pendingSave; edited filename survives as the leaf name; existing share/save regression matrix stays green.

### Security invariants, gates and dependencies

- No cross-share filename collision/overwrite; no stale staged copy survives chooser return or next process start; no URI escapes/canonical traversal; no new permission/export/provider scope; source/save semantics unchanged.
- **Task gates:** unfiltered `:app:testDebugUnitTest`, `:app:testReleaseUnitTest`, `:app:assembleDebugAndroidTest`; nested-path runtime witness in `:app:connectedDebugAndroidTest`.
- **Dependencies:** none; merge last and resolve the small AppGraph/test overlaps against SF-02/SF-06 without dropping existing callbacks.

---

## 7. Full unfiltered merged-tree gates

Run on the exact merged commit, sequentially at normal load, with `--offline --rerun-tasks --no-build-cache` for test execution evidence (do not accept `FROM-CACHE`). Preserve complete logs and result XML; no `--tests` filter for these gates:

```text
./gradlew --offline --rerun-tasks --no-build-cache \
  :core:test :font:test :freetext:test :session:test \
  :pdfbox:testDebugUnitTest :pdfbox:testReleaseUnitTest \
  :forms:testDebugUnitTest :forms:testReleaseUnitTest \
  :export:testDebugUnitTest :export:testReleaseUnitTest \
  :ui:testDebugUnitTest :ui:testReleaseUnitTest \
  :app:testDebugUnitTest :app:testReleaseUnitTest
./gradlew --offline --rerun-tasks --no-build-cache :app:frHarnessTest
./gradlew --offline :app:assembleDebug :app:assembleRelease \
  :app:assembleDebugAndroidTest :pdfbox:assembleDebugAndroidTest
```

If the composite ink task is resolvable from the root, also run the unfiltered `./gradlew --offline --rerun-tasks --no-build-cache :ink:test`; otherwise run the equivalent unfiltered `test` in the existing `ink` composite and record the exact invocation. No new lint/R8/dependency gate is invented in this scope. Any pre-existing failure must be demonstrated on the pinned baseline and reported honestly; it must not be hidden by filtering.

### Exclusive emulator sequence (`emulator-5560`)

1. Acquire/record the device lock and serial. Install merged debug/test APKs; run unfiltered `:app:connectedDebugAndroidTest` and `:pdfbox:connectedDebugAndroidTest` with `ANDROID_SERIAL=emulator-5560`. Include open/malformed-open, save/re-save, nested FileProvider, share and lifecycle witnesses.
2. On the same still-locked device, perform the release-logcat canary run and the concise A→B/no-overwrite + cold-restore/no-crash-loop smoke. Archive logcat, test XML, APK SHA-256 and merged commit SHA.
3. Only after every security result is green, uninstall/clean test state as required, shut down or explicitly release the device, and record lock release. **Then** R3 marketing production may acquire `emulator-5560`; no overlap or simultaneous adb/install/capture operations.

## 8. Exact acceptance evidence required

- **SF-01:** focused fail-before→green results; tiny-limit/lying-size/OOM/SOE/page-cap tests; real mixed-load ART open; failed restore followed by fresh-process proof of no auto-reopen; normal WIP restore proof; unchanged tile-cache tests; merged unfiltered gates green.
- **SF-02:** A→B test with TA sentinel SHA unchanged and no output stream opened; same-A cold reSave `"wt"` success; legacy/malformed/mismatch fail-closed matrix; picker cancellation/failure and `forgetWip` tests; release/debug suites green.
- **SF-06:** complete 12-call-site inventory accounted for (4 AppGraph + 1 DocumentOpener + 1 DocumentEngine + 1 SafSave + 3 PdfRendererTileSource + 2 Fr15TileLog); variant tests; direct-Log source audit; release logcat contains no canaries/FR15 tags while debug diagnostics still work.
- **SF-07:** same-name shares have distinct nested paths/URIs and identical expected payload hashes; actual FileProvider read on ART; chooser completed/cancelled and fresh-start cleanup evidence; save-vs-share matrix green; XML/provider scope unchanged.
- **Integration:** merged commit SHA, complete unfiltered command logs with `EXIT=0`, aggregate test counts with zero failures/errors, both APK SHA-256 values, emulator serial/results, and independent review verdicts for all four tasks. No claim that OOM recovery or third-party parser/log internals are guaranteed beyond these witnesses.

## 9. Risk register

| Risk | Severity / mitigation |
|---|---|
| Legitimate PDF >128 MiB or >1,000 pages now gets generic Corrupt UX | Medium; deliberate bounded policy, exact-boundary tests, document limitation, measure real corpus before changing caps. No new visual/string scope. |
| Mixed PdfBox API/scratch semantics differ in the Android port | Medium; compile against the pinned port, ART test, close/cleanup checks; no dependency substitution. |
| Catching OOM cannot guarantee process survival | High residual; bounded loading is primary control, Error mapping is best effort only, no absolute anti-crash claim. |
| Clearing persisted WIP before restored reopen loses WIP on failure/crash | Medium; intentional crash-loop breaker, one-shot in-memory candidate preserves normal success, witness and disclose trade-off. |
| Legacy save targets require one new picker action | Low; necessary safe migration; never infer ownership. |
| URI-string mismatch for same underlying document disables re-save | Low; fail-closed and user can explicitly save again; no risky normalisation. |
| AppLog misses library-internal logs or future direct Log call | Medium residual; current app call-site sweep + static guard; library logging explicitly outside this patch. |
| Startup/chooser deletion races an active recipient read | Low under single-activity serial share flow; cleanup remains at chooser return/start only, no cleanup while chooser active; instrumentation verifies recipient read before return. |
| Shared emulator corrupts security or marketing evidence | Medium; strict Waves 3→4 serial lock protocol above. |

## 10. OPEN_QUESTIONS (require evidence, not silent assumptions)

1. **Capacity/headroom:** On the target-class emulator/device, what are actual PdfBox heap/scratch peaks and available cache/storage for representative large valid PDFs under 32 MiB main + 256 MiB scratch? Measurement may tune caps only through a new scoped decision; tests must not allocate multi-GB fixtures.
2. **Corpus compatibility:** Does the operator's real document corpus contain files >128 MiB or >1,000 pages, or providers that do not report `OpenableColumns.SIZE`? Unknown-size providers remain supported through the streaming cap.
3. **Port behaviour:** Does pdfbox-android 2.0.27 reliably honour `setTempDir`, release scratch on every close/failure, and stay within mixed budgets for hostile object graphs? Compile + ART witnesses are required; comprehensive decompression-bomb/fuzz resistance is not claimed.
4. **Third-party logs:** Can the pinned PdfBox/PdfRenderer emit URI/parser-controlled messages independently of app call sites in the release smoke? Record any observed residual; do not respond with R8/dependency changes in this wave.
5. **Restore UX trade-off:** Is the intentional loss of persisted WIP when a restored document fails/crashes during reopen acceptable as the crash-loop breaker? This plan chooses safety per the operator instruction; product copy remains unchanged unless separately authorised.
6. **Pre-existing test baseline:** Are all listed debug/release unit and connected tasks green on `e641cda…` in a fresh worktree? Any baseline red must be recorded separately, not silently filtered or misattributed to these fixes.
