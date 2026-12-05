# SF-01 — Bounded untrusted PDF intake

**Finding:** F-01 (unbounded in-memory load/parse of an untrusted PDF).  
**Branch/base:** `sf-01-pdf-bounds` / `e641cda`.  
**Implementation lane:** attempt 2, retry of aborted `exec-812ac923`; non-visual route.  
**Scope discipline:** no UI/UX change, dependency or build-file change, R8 change, R3/fastlane
change, emulator run, or merge.

## Result

The production intake path no longer copies the source into a heap byte array. It applies an
enforced streaming byte ceiling, loads PDFBox with a finite mixed memory/scratch budget, refuses
excessive page counts before the app enumerates MediaBoxes, maps the expected resource failures to
the existing Corrupt outcome, and consumes the automatic restore one-shot before reopening a
persisted document.

## Hard limits

`core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/DocumentOpenLimits.kt` is the single immutable
policy value. Production defaults are used by the app and by source construction.

| Constant | Value | Boundary behaviour |
|---|---:|---|
| `MAX_DOCUMENT_BYTES` | 134,217,728 (128 MiB) | Exactly the cap is accepted; the first observed byte above it fails. |
| `MAX_PAGES` | 1,000 | 1,000 pages is accepted; 1,001 is refused and closed. |
| `PDFBOX_MAIN_MEMORY_BYTES` | 33,554,432 (32 MiB) | PDFBox mixed-cache main-memory ceiling. |
| `PDFBOX_SCRATCH_BYTES` | 268,435,456 (256 MiB) | PDFBox scratch ceiling, 2x the source cap; not pre-allocated. |

These are policy choices from the plan, not device measurements. The existing FR-15 tile bounds
were not touched: `TileCache.DEFAULT_MAX_BYTES` remains 128 MiB and the provider cache remains
32 MiB.

## Design

### Enforced streaming bound and bounded PDFBox load

- `BoundedInputStream.kt` counts bytes observed by the parser. It permits exact-limit EOF and
  throws `IOException` on the first byte above the cap. `skip()` returns zero so a skip/reset path
  cannot bypass the budget; mark/reset tracks the counted position.
- `PdfBoxDocumentSource.kt` no longer calls `readBytes` or `PDDocument.load(ByteArray)`. It passes
  the bounded stream to `PDDocument.load(InputStream, MemoryUsageSetting)` through the narrow
  `PdfDocumentLoader` seam.
- `PdfDocumentLoader.kt` is the production loader; the test seam lets witnesses inspect the actual
  `MemoryUsageSetting` and prove over-cap document closure without allocating large fixtures.
- `DocumentEngine` injects `File(cacheDir, "pdfbox-scratch")`. This is outside the sole
  FileProvider scope (`cache/share/`). PDFBox-owned scratch files are closed with the document.
  No cross-open startup deletion is attempted, because deleting a shared scratch directory while
  another open is active would be unsafe; crash-stale files are left to cache eviction.
- Direct non-app construction without an explicit scratch directory still uses PDFBox's default
  temp location, but with the same finite memory/scratch limits and source byte/page caps.

### Metadata preflight is only an optimisation

`DocumentEngine.queryOpenableSize` reads `OpenableColumns.SIZE` before creating the source:

- known `size > MAX_DOCUMENT_BYTES` returns Corrupt before either `openInputStream` or
  `openFileDescriptor` is called;
- unknown, absent, negative, malformed, or provider-failing metadata falls through to the parser;
- zero and the exact cap are not treated as over-limit;
- lying metadata cannot bypass `BoundedInputStream`.

The stream remains the security boundary. No multi-GB test fixture is allocated.

### Page cap and failure mapping

`PdfBoxDocumentSource` checks `PDDocument.numberOfPages` immediately after load, closes an
over-cap document, and throws `DocumentOpenException`. `DocumentEngine` repeats the defensive
check before PFD opening and before `0 until pageCount` MediaBox enumeration.

Failure handling is:

- stream/parse `IOException`, byte-limit failure, `OutOfMemoryError`, and `StackOverflowError`
  become `DocumentOpenException` with generic text. The cause is retained for in-process
  classification, but neither URI nor parser-controlled message is embedded;
- `DocumentEngine` closes fresh source/PFD resources on every failure and maps OOM/SOE to
  `Outcome.Corrupt`; an existing `FileNotFoundException`/`SecurityException` cause still maps to
  `Outcome.Missing`;
- `DocumentOpener` maps OOM/SOE escaping either the injected open or `prepare` to Corrupt through
  the same token-checked failure path as an Exception, so a stale result cannot be delivered.

The existing generic Corrupt/Missing UI and all strings are unchanged.

### One-shot crash-loop disarm

`AppGraph.restoreOnLaunch()` now performs the state transition before `opener.open`:

1. take `pendingRestore` into `restoreInFlight`;
2. set `pendingRestore = null`;
3. call `sessionStore.clear()` before parser work;
4. start the automatic open.

A matching successful `onOpened` applies the in-flight WIP through the existing `applyWip` path
and then normal commits persist a fresh session. A failed open, explicit/superseding user open,
release, forget, or mismatched URI discards the candidate. A process death during the automatic
open therefore starts with no automatic reopen armed.

The deliberate trade-off is that a crash/failure after the one-shot disarm sacrifices that WIP;
there is no second persistent copy that could recreate the crash loop.

## Witnesses and fail-before evidence

Focused fail-before runs were made against the unmodified implementation before the production
changes:

| Log | Result on baseline |
|---|---|
| `build/sf01_fail_before_pdfbox.log` | 11 tests, 2 failed: OOM/SOE escaped instead of mapping; 1,001-page PDF loaded instead of being refused. |
| `build/sf01_fail_before_app.log` | 4 tests, 2 failed: oversized metadata still opened the stream; failed restore left `session.pss` armed. |

The same witnesses are green after the change. Coverage includes:

- `PdfBoxDocumentSourceTest` (17 tests): production constant values, mixed-memory settings and
  scratch directory reaching the loader, exact 16-byte stream boundary, exact real-PDF byte cap,
  non-PDF/mixed-load regression, OOM/SOE from opener and loader, real two-page/three-page cap
  boundary, over-cap close, 1,001-page synthetic cap, and source inspection for the absence of
  `.readBytes()` / `PDDocument.load(` in the production open path;
- `DocumentEngineOutcomeTest` (8 tests): oversized metadata with zero stream/PFD opens,
  unknown/negative/zero/exact-cap metadata policy, lying metadata against a small stream cap,
  page cap before PFD open, OOM/SOE at parser stream and PFD open, plus existing Missing/Corrupt
  classification;
- `DocumentOpenerTest` (8 tests): OOM/SOE from open and prepare map to Corrupt, and a stale
  resource-error outcome cannot overwrite the newest open;
- `SF01RestoreDisarmWitnessTest` (3 tests): failed restore is one-shot, simulated process death
  after disarm sees empty storage, and an explicit other document supersedes the candidate;
- `RWipRestoreWitnessTest` W1-W5 (5 tests): existing warm/cold/isolation/forget semantics plus
  the real `restoreOnLaunch` path applying field/free-text/ink WIP after disarm.

All fixtures are small synthetic PDFs or existing small fixture files; no multi-GB allocation is
used.

## Gate evidence

All Gradle runs used `--offline` and were executed one at a time. XML result files were parsed
after the runs rather than relying on console output.

| Gate | EXIT | XML verification | Log |
|---|---:|---|---|
| `:pdfbox:testDebugUnitTest` (unfiltered) | 0 | 7 suites, 51 tests, 0 failures/errors | `build/sf01_pdfbox_debug_final.log` |
| `:pdfbox:testReleaseUnitTest` (unfiltered) | 0 | 7 suites, 51 tests, 0 failures/errors | `build/sf01_pdfbox_release_final2.log` |
| `:app:testDebugUnitTest` (unfiltered) | 0 | 50 suites, 338 tests, 0 failures/errors | `build/sf01_app_debug_final3.log` |
| `:app:testReleaseUnitTest` (unfiltered) | 1 | 52 suites, 345 tests, 1 failure (see OPEN_QUESTIONS) | `build/sf01_app_release_final.log` |

The new SF-01 test classes are present in both app variants' XML results with zero failures.
The release gate's only failure is an unrelated pre-existing order-dependent Compose gesture
witness:

- this branch: `Fr78910HarnessTest` only, `Fr78910HarnessTest.kt:746`, scale remained 1.0;
- the same test class passes in isolation: `build/sf01_fr78910_release_rerun.log` (EXIT 0);
- unmodified base `e641cda`, full unfiltered `:app:testReleaseUnitTest`:
  `build/sf01_baseline_app_release.log` (EXIT 1, 332 tests, 3 failures, all in
  `FR10HandleResizeWitnessTest`), proving the release-suite order dependence predates SF-01.

## OPEN_QUESTIONS

1. **Release-suite order dependence (not SF-01):** the unfiltered app release suite is red on the
   unmodified base as well as on this branch, with different gesture classes failing depending on
   test order. This lane did not modify those out-of-scope tests. A separate test-isolation lane or
   a quiet integration-gate rerun must decide whether this is release-blocking. All SF-01 witnesses
   are green in debug and release.
2. **ART/device validation and headroom:** the plan's real mixed-load ART open, generic-error UX,
   and cache/headroom checks remain for the later serial emulator wave. The caps are not presented
   as comprehensive parser-bomb prevention or as measured device limits.
