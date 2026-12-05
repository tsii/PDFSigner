# Review SF-06B2 — remaining direct-log migration to AppLog

- Attempt ID: SF-06B2-REVIEW-20261205T143535Z
- Reviewer seat: COMPLEX REVIEW (R2 fallback `cortecs/deepseek-v4-pro-0813`)
- Target: branch `sf-06-log-redaction`, worktree `wt/close-sf06`, commit `28bc44d`
  (on top of reviewed SF-06A `51ce2c4` + SF-06B1 `958a1cf`). Diff of `28bc44d` only.
- Scope files: Fr15TileLog.kt, PdfRendererTileSource.kt, AppLog.kt, AppLogTest.kt,
  NoDirectLogSourceTest.kt, SESSION_LOG.md.

## Verdict: PASS

No blocking findings. All binding requirements are met; one non-blocking P3 note below.

## Findings

### P3 (informational) — release-unit XML predates the lazy-info test
`app/src/main/java/de/ii/pdfsigner/applog/AppLogTest.kt:66` adds a 4th test
(`lazy info is evaluated in debug and not evaluated or emitted in release`) whose
release branch asserts non-evaluation/non-emission. The existing release-variant
result XML (`app/build/test-results/testReleaseUnitTest/TEST-de.ii.pdfsigner.applog.AppLogTest.xml`,
timestamp 12:20:03Z, `tests="3"`) predates this test and therefore does not yet
record the release-branch coverage of the new `i(tag, detail)` overload. Source
gating is correct (`if (BuildConfig.DEBUG)`), so this is deferred to the "full
merged gates" step that follows; flagged for completeness only, not blocking.

## Verification evidence

- **FR15 tags / field spec unchanged.** The diff touches only the import and the
  two emitter bodies in Fr15TileLog.kt; `renderLine` and `auditLine` (the binding
  field spec), `RENDER_TAG = "FR15TileRender"` and `AUDIT_TAG = "FR15TileAudit"`
  are byte-identical to the reviewed base. Emitters now call
  `AppLog.i(RENDER_TAG) { renderLine(...) }` / `AppLog.i(AUDIT_TAG) { auditLine(...) }`,
  preserving tag and every field.
- **Lazy `i` overload is debug-gated.** `AppLog.kt:50-54` —
  `fun i(tag: String = DEFAULT_TAG, detail: () -> String)` wraps `detail()` in
  `if (BuildConfig.DEBUG)`. Release neither evaluates nor emits.
- **PdfRendererTileSource migration.** `AppLog.w(TAG, "tile_render_failed", t)` /
  `"render_task_failed"` (fixed codes, `withClass` strips throwable message; no
  `e.message`); renderer-space mismatch moved to numeric-only lazy detail
  `AppLog.d(TAG) { "renderer_space_mismatch page=… rendererPt=… mediaBoxPt=…" }`
  (line 296). No URI or `.message` anywhere (rg-verified).
- **NoDirectLogSourceTest.** Strips line/block comments, strings (with escapes),
  chars, and Kotlin raw strings (`"""`) while preserving offsets/newlines for
  `file:line` reporting; scans `app/src/main/java` from either project or module
  cwd (`findSourceRoot`); whitelists only `de/ii/pdfsigner/applog/AppLog.kt`;
  forbids `(?<![\w$])Log\.[vdiwe]\(`, `import android.util.Log`, and any
  `android.util.Log` reference. Fully-qualified `android.util.Log.x` is caught by
  the same lookbehind (`.` is not `[\w$]`); `AppLog.x` is correctly not a violation.
  Deterministic (sorted walk) and fast (small tree, plain file reads).
- **Gate evidence.** Debug test XML (all `failures="0" errors="0"`):
  Fr15TileLogTest 3, Fr15ProviderWitnessTest 9, Fr15SurfaceWitnessTest 13,
  AppLogTest 4, NoDirectLogSourceTest 1 = **30/30 PASS** (timestamps 14:33:48Z,
  post-B2). `rg '(?<![\w$])Log\.[vdiwe]\s*\(' app/src/main/java --glob '!**/AppLog.kt'`
  → CLEAN; no `import android.util.Log` / `android.util.Log` outside AppLog.kt.
  Remaining app/src/main logging is exclusively `AppLog.*` (DocumentOpener,
  AppGraph, DocumentEngine, SafSave, Fr15TileLog, PdfRendererTileSource) and the
  sole permitted `android.util.Log` use is inside AppLog.kt.

## Regular pointer
Amend the SESSION_LOG.md entry (currently a B2 "started" line) to a "completed"
line during the follow-up merge gates, as the lane already does for prior attempts.