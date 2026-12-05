# REVIEW — SF-06B1 (direct Log → AppLog migration)

- **Reviewer seat:** R2 complex review (route `cortecs/deepseek-v4-pro-0813`; author ≠ reviewer)
- **Attempt ID:** R2-SF06B1-1796480570
- **UTC:** 2026-12-05T14:22:50Z
- **Target:** branch `sf-06-log-redaction`, commit `958a1cf` (worktree `wt/close-sf06`), on top of SF-06A (`059f3cf`/`9bba8e7`/`51ce2c4`) and merged SF-01 (`d051bbb`).
- **Scope:** diff of `958a1cf` only — migrate every direct `Log` call in `AppGraph.kt`, `DocumentOpener.kt`, `DocumentEngine.kt`, `SafSave.kt` to `AppLog`. No other production files.

## VERDICT: PASS

## Evidence

**Files touched (git show --stat 958a1cf):** exactly the 4 in-scope production files + `docs/SESSION_LOG.md`. No out-of-scope production changes.

**Call-site census:** `rg "AppLog\.w("` over the four files → **14** sites, matching the expected original-seven + SF-01 fixed-message set:

| File | Sites | Event codes |
|---|---|---|
| SafSave.kt:85 | 1 | `persistable_permission_refused` |
| AppGraph.kt:431,714,757,1457 | 4 | `persisted_save_target_unreadable`, `export_failed`, `save_failed`, `fill_refused` |
| DocumentOpener.kt:58,62,73,77,81 | 5 | `document_open_exhausted_{memory,stack}`, `document_preparation_failed`, `document_preparation_exhausted_{memory,stack}` |
| DocumentEngine.kt:129,158,169,174 | 4 | `document_exceeds_configured_byte_limit`, `document_open_failed`, `document_open_exhausted_{memory,stack}` |

**Direct Log removal (rg on 4 files):**
- `android\.util\.Log` (import or qualified): **0 matches** (exit 1).
- bare `[^p]Log\.(w|e|d|i|v)\(`: **0 matches** (exit 1).
- All prior `import android.util.Log` replaced with `import de.ii.pdfsigner.applog.AppLog`.

**Redaction requirements met:**
- All 14 event codes are fixed snake_case, no dynamic interpolation, no URI/display-name/field-name/parser-text.
- Every `AppLog.w` passes throwable (class-only via `withClass` → `throwable.javaClass.name`); `AppLog.kt` renders no `.message` (verified in source, unchanged in this commit). `DocumentEngine.kt:129` passes explicit `null` (no exception context there) — acceptable.
- `withClass`/release gate: `AppLog` emits only under `BuildConfig.DEBUG`; release silent. Event identity preserved in debug.

**Tags preserved:** `SafSave` (`const val TAG="SafSave"`), `DocumentOpener` (`"DocumentOpener"`), `DocumentEngine` (`"DocumentEngine"`), AppGraph literal `"AppGraph"` — unchanged.

**Behavior unchanged except logging:** only log statements and imports differ. `exportWarnings = listOf("export_failed:${e.message}")` / `save_failed:${e.message}` remain — these are user-facing S07 warning-state strings (pre-existing SF-01), not logcat output, correctly out of scope.

**No AppLog API change:** `AppLog.kt` not in `958a1cf` diff (git show --stat confirms).

**Gates (existing evidence, no gradle run):**
- `:app:compileDebugKotlin` PASS — recorded SESSION_LOG 14:21:14Z; test XML generation implies successful compile.
- `testDebugUnitTest/TEST-de.ii.pdfsigner.ui.app.DocumentOpenerTest.xml` → `tests="8" failures="0" errors="0"` (timestamp 14:21:03Z).
- `testDebugUnitTest/TEST-de.ii.pdfsigner.ui.app.DocumentEngineOutcomeTest.xml` → `tests="8" failures="0" errors="0"`; FQCN `de.ii.pdfsigner.ui.app.DocumentEngineOutcomeTest` ✓.

## Findings

- **P0:** none
- **P1:** none
- **P2:** none
- **P3:** none (note only: `DocumentEngine.kt:129` passes explicit `null` throwable though it is the default — stylistic, not a defect)

Full merged-gate validation remains pending B2 per scope.