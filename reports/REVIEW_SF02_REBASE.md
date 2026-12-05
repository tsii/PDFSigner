# REVIEW — SF-02 REBASE DELTA

**Attempt:** `REVIEW_SF02_REBASE-20261205151510` (2026-12-05 15:15:10 UTC)
**Reviewer seat:** Complex review (R2 fallback `cortecs/deepseek-v4-pro-0813`; author != reviewer)
**Scope:** Rebase delta of `sf-02-save-target` onto merged `main` `b901dac` (SF-01 + SF-06).
**Commits under review:** rebased `95ba531` (original reviewed `cd16718`, PASS — reports/REVIEW_SF02.md).

## Verdict: PASS

No findings. SF-02 semantics are byte-for-byte intact across the rebase; the single
conflict in `AppGraph.kt` was resolved correctly, and both SF-01 and SF-06 behaviour
carried through unchanged. Focused post-rebase debug tests are `EXIT=0`.

## Evidence

### 1. Rebase delta (b901dac..95ba531)

`git diff b901dac..95ba531` touches 9 files (+785/−25): `SafSave.kt` (+`clearSavedTarget`),
`SaveShareEngine.kt` (+`clearSavedTarget`), new `SaveTargetStore.kt` (113 lines),
`AppGraph.kt` (+45/−<sf02>, SF-02 block), plus the four witness test files and
`reports/SF02_SAVE_TARGET.md`. This matches the original PASS review exactly.

### 2. Conflict resolution — AppGraph.kt (the reviewed risk)

Verified the restore block in the rebased file (line 423–440):

```kotlin
saveShare = null
val engine = buildSaveShareEngine(uri)
saveShare = engine
engine.clearSavedTarget()
saveTargetStore.load(uri.toString())?.let { saved ->
    try {
        engine.restoreSavedTarget(saved)
    } catch (e: Exception) {
        AppLog.w("AppGraph", "persisted_save_target_unreadable", e)
    }
}
```

- **Clear engine/target before restore:** `saveShare = null`, then `engine.clearSavedTarget()`
  before any `restoreSavedTarget` — intact.
- **Load only exact document URI:** `saveTargetStore.load(uri.toString())` returns non-null
  only on an exact `String` match (store `load()` compares `record.documentUri == documentUri`).
- **No legacy bare target:** `load()` returns null for bare-URI/legacy/malformed records;
  the bare-target `readText()` path is gone. `forgetWip` and `saveSession` use the store
  (`saveTargetStore.clear()` / `clearFor(...)`) instead of `saveTargetFile` — intact.
- **Failure log via AppLog, not Log:** line 440 is
  `AppLog.w("AppGraph", "persisted_save_target_unreadable", e)`. A grep of the whole file
  shows zero `android.util.Log`/direct `Log.` call sites; the only `Log` matches are the four
  `AppLog.w(...)` calls.

### 3. SF-01 / SF-06 behaviour intact

`git diff cd16718 95ba531 -- app/.../AppGraph.kt` shows the rebase introduced ONLY the
SF-01 (`restoreInFlight` one-shot, `openOutcome` seam, `startOpen`/`restoreOnLaunch` split)
and SF-06 (direct `Log` → `AppLog.w` with `<tag>,<message>,<e>` idiom across all four call
sites) content. `git diff cd16718 95ba531 -- SaveTargetStore.kt` is empty — the store is
unmodified. No SF-02 line was altered by the rebase.

### 4. Gate — focused debug tests after rebase

`build/sf02_rebase_tests.sh` runs exactly the four named classes:

```
:app:testDebugUnitTest
  --tests de.ii.pdfsigner.SaveTargetBindingWitnessTest
  --tests de.ii.pdfsigner.saveshare.SaveTargetStoreTest
  --tests de.ii.pdfsigner.ui.app.AppSessionWiringTest
  --tests de.ii.pdfsigner.RExportWitnessTest
```

- `build/sf02_rebase_tests.out`: `EXIT=0` / `DONE`.
- `build/sf02_rebase_tests.log`: `> Task :app:testDebugUnitTest` then `BUILD SUCCESSFUL in 4m 56s`;
  no `No tests found` error, so all four classes matched and passed.
- Supplemental `build/sf02_xml_verify.log`: `SaveTargetStoreTest` 6/0, `SaveTargetBindingWitnessTest` 5/0,
  `AppSessionWiringTest` 6/0, `RExportWitnessTest` 7/0 — all 0 failures/errors.

## Findings

None (P0/P1/P2/P3).