# Review — SF-01 bounded untrusted PDF intake (complex review seat)

- **Attempt:** R2-SF01-20261205140840 (UTC 2026-12-05T14:08:40Z)
- **Role:** complex review, fallback route `cortecs/deepseek-v4-pro-0813`; author != reviewer.
- **Target:** branch `sf-01-pdf-bounds`, worktree `wt/close-sf01`; base `e641cda`; five commits `91c12a6…4fcdecf` (tip `4fcdecf`).
- **Evidence:** read-only inspection of the full diff `e641cda..4fcdecf`, `reports/SF01_PDF_BOUNDS.md`, and the XML/gate logs under `wt/close-sf01/build/`. No Gradle run performed.

## Verdict: PASS

All F-01 requirements are met with correct, security-sound enforcement. Findings below are P3
(informational, pre-existing/out-of-scope) and do not require changes to this branch.

## Verification per requirement

1. **128 MiB enforced stream cap — no bypass, no overflow, exact boundary.**
   `BoundedInputStream.kt` (new) counts observed bytes; `count >= maxBytes` probes one further
   `delegate.read()` and returns EOF at exactly the cap, throws `IOException` on the first byte
   above (`BoundedInputStream.kt:36-44`, `56-66`). `read(buf,off,len)` clamps `allowed` to the
   remaining budget (no overflow; `remaining` is `Long`, `minOf`→`Int`). `skip()` returns 0
   (legitimate `InputStream` contract) so a skip/reset path cannot bypass the budget; `mark()/reset()`
   restore `count` to `markCount`, so re-reads cannot be double-counted in a way that opens a bypass
   (`BoundedInputStream.kt:68`, `74-80`). `available()` clamps to remaining. Correct.
   The production path no longer calls `readBytes`/`PDDocument.load(ByteArray)`; the only PDFBox load
   is `PDDocument.load(input, MemoryUsageSetting)` in `PdfDocumentLoader.kt:15`, guarded by a
   static source-inspection witness (`PdfBoxDocumentSourceTest.kt:292-303`).

2. **1,000-page cap.** `MAX_PAGES = 1_000` (`DocumentOpenLimits.kt:30`); enforced in
   `PdfBoxDocumentSource.openDocument` immediately after load, over-cap document `close()`d before
   throw (`PdfBoxDocumentSource.kt:97-101`); repeated defensively in `DocumentEngine.openBounded`
   before PFD open and MediaBox enumeration (`DocumentEngine.kt:136-138`). 1,001-page synthetic
   witness fails-before and is covered without large fixtures.

3. **PDFBox mixed 32 MiB RAM / 256 MiB scratch.** `PDFBOX_MAIN_MEMORY_BYTES = 32 MiB`,
   `PDFBOX_SCRATCH_BYTES = 256 MiB` (`DocumentOpenLimits.kt:33,36`); applied via
   `MemoryUsageSetting.setupMixed(...)` + `setTempDir(scratch)` (`PdfBoxDocumentSource.kt:153-160`).
   Scratch dir is `cacheDir/pdfbox-scratch` (`DocumentEngine.kt:100,184`), outside the sole
   FileProvider scope (`cache/share/`), so scratch files are never exposed via provider URIs. No
   cross-open deletion of a shared scratch dir (crash-stale files left to cache eviction) — a
   documented, safe trade-off.

4. **Metadata preflight before full parse.** `queryOpenableSize` reads `OpenableColumns.SIZE`
   before either resolver open (`DocumentEngine.kt:52-66,127-130`); `>`-cap returns Corrupt; unknown,
   absent, negative, malformed, or provider-thrown values fall through to the parser, so lying
   metadata cannot bypass `BoundedInputStream`.

5. **OOM/StackOverflowError → Corrupt without process death.** Mapped in
   `PdfBoxDocumentSource` (→`DocumentOpenException`, `:112-116`), `DocumentEngine` (`:165-175`, both
   close pfd/source and return `Outcome.Corrupt`), and `DocumentOpener` (`catch OutOfMemoryError`/
   `StackOverflowError` from `open` and `prepare` → `postFailure(…Corrupt)`). Fail-before evidence:
   `sf01_fail_before_pdfbox.log` (OOM/SOE escaped + 1,001-page loaded), `sf01_fail_before_app.log`.

6. **PFD/source cleanup on every path.** `openBounded` closes both via `runCatching` in the
   `Exception`, `OutOfMemoryError`, and `StackOverflowError` branches (`DocumentEngine.kt:153-175`);
   `PdfBoxDocumentSource` closes `parsed` on every failure branch (`:107-116`).

7. **One-shot restore disarm before reopen.** `AppGraph.restoreOnLaunch()` moves `pendingRestore`→
   `restoreInFlight`, nulls `pendingRestore`, calls `sessionStore.clear()`, then `startOpen`;
   failure/`onFailedOpen`, explicit/superseding open, release, forget, and mismatched URI all discard
   the candidate (`AppGraph.kt` diff). Process death mid-open leaves no armed restore.

8. **No URI/parser-message logging in new code.** New messages are generic
   (`"Cannot read document"`, `"document exceeds configured byte limit"`), cause retained in-process
   only for Missing/Corrupt classification (`PdfBoxDocumentSource.kt:111`; `DocumentEngine.kt:128,157,168,173`).

9. **Caps documented as policy, not measurement.** `reports/SF01_PDF_BOUNDS.md` states limits are
   "policy choices from the plan, not device measurements"; OPEN_QUESTIONS defers device validation to
   the emulator wave. Honest and correctly scoped.

10. **FR-15 tile bounds unchanged.** `TileCache.DEFAULT_MAX_BYTES` (128 MiB) and provider cache
    (32 MiB) untouched — not in the diff.

## Gate evidence (XML parsed, not console)

| Gate | XML | Failures |
|---|---|---|
| `:pdfbox:testDebugUnitTest` | 7 suites, 51 tests | 0 |
| `:pdfbox:testReleaseUnitTest` | 7 suites, 51 tests | 0 |
| `:app:testDebugUnitTest` | 50 suites, 338 tests, EXIT 0 | 0 |
| `:app:testReleaseUnitTest` | 52 suites, 345 tests, EXIT 1 | 1 |

The single release failure is `Fr78910HarnessTest > FR-10 …` at `Fr78910HarnessTest.kt:746`
(scale remained 1.0), verified against the XML. Baseline claim **confirmed**: unmodified `e641cda`
full unfiltered release run shows `332 tests, 3 failed`, all `FR10HandleResizeWitnessTest.kt:403/445/487`
(`sf01_baseline_app_release.log`), and the isolated `Fr78910` class passes
(`sf01_fr78910_release_rerun.log`, EXIT 0). The remaining FR-10 release-suite failure is the known
order-dependent gesture witness also seen in SF-02/SF-06A/SF-07, unrelated to SF-01: no FR-7/8/9/10,
gesture, handle, resize, or placement file is in the diff (`git diff --name-only` confirmed) and no
`--tests` filter or Gradle test-filter config exists. All new SF-01 witness classes (incl.
`PdfBoxDocumentSourceTest`, `DocumentEngineOutcomeTest`, `DocumentOpenerTest`,
`SF01RestoreDisarmWitnessTest`, `RWipRestoreWitnessTest`) are green in both debug and release.

## Findings

- **P3 (informational, pre-existing/out-of-scope).** `DocumentEngine.kt:157` still logs
  `"cannot open document $androidUri: ${e.message}"`, and the PFD-open failure path
  `FileNotFoundException("not seekable: $androidUri")` (`DocumentEngine.kt:140`) leaks the URI into
  that log line. These lines are unchanged from `e641cda` (context lines in the diff) and predate
  SF-01; the SF-01 intake exception text itself is already clean. Not a blocker for this lane; track
  as a separate hygiene item if URI-in-logs is a requirement.
- **P3 (documented trade-off).** Crash-stale `pdfbox-scratch` files are left to OS cache eviction
  (no cross-open cleanup); safe and documented, no action required for F-01.