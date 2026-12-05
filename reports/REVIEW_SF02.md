# SF-02 Complex Review — Verdict

**Attempt:** `SF02-REVIEW-20261205T111019Z` (start 2026-12-05T11:10:19 UTC)
**Route:** cortecs/deepseek-v4-pro-0813 (R2 fallback after two 402s on my/China-Deepseek-v4-pro)
**Target:** `cd16718` on `sf-02-save-target` (worktree `wt/close-sf02`), base `e641cda`
**Role:** complex code/plan review; author != reviewer; independent seat.

## Verdict: PASS

No P0/P1/P2 findings. One P3 (informational) noted below.

## Verification (evidence inspected on the worktree checkout)

Security invariants — all hold:
- **Exact-URI binding, no canonicalisation:** `SaveTargetStore.load` returns a target
  only on exact `String` equality of `documentUri` (`SaveTargetStore.kt`); the
  `spelled = "content://docs/./A.pdf"` mismatch test pins no normalisation.
- **No legacy bare-target restore:** `readRecord` requires valid JSON, `version` a
  literal `Int` `1`, both fields non-empty `String`; a bare URI fails `JSONObject`
  parse → null. Migration test pins "ignored + left untouched until explicit save".
- **No URI logging of document URI:** `AppGraph.onOpened` failure branch logs only
  `e.javaClass.name`; the store never logs.
- **Atomic/versioned write:** temp + `renameTo` in same directory; failed-write test
  (dir-as-`.tmp` blocker) proves prior record survives and the failure surfaces.
- **onOpened clears prior target:** `saveShare = null` → build engine →
  `engine.clearSavedTarget()` → conditional restore (`AppGraph.kt:399-415`).
- **A->B overwrite witness is genuine:** `reSave` throws `IllegalStateException`
  (`error(...)`) *before* any `openOutputStream` (`SafSave.reSave`); the test clears
  `openedModes`, asserts no write mode on `/a-target` AND byte-for-byte sentinel
  equality — output stream + sentinel both covered.
- **save/reSave semantics unchanged:** `writeTruncating` still uses `"wt"`; same-URI
  re-save test pins `"wt"` reopen and truncation.
- Cold/warm/process-death paths are each separately witnessed (`SaveTargetBindingWitnessTest`
  5 tests), plus `SaveTargetStoreTest` 6, and non-weakening updates to
  `RExportWitnessTest` / `AppSessionWiringTest`.

Gate evidence — independent of the lane's report:
- `build/sf02_app_debug.log` (336 tests), `build/sf02_app_release.log` (343 tests, 1 fail),
  `build/sf02_app_frHarness.log`, `build/sf02_xml_verify.log` all present.
- Baseline claim confirmed: `sf02_baseline_app_release_full.log` shows `332 tests completed,
  1 failed`, the **same single** `Fr78910HarnessTest > FR-10` failure; ran in a separate
  clean worktree (`/tmp/sf02-baseline`). Not hidden filtering — honestly disclosed.

## P3 (informational — no action required for F-02)
- `SafSave.save` still logs the SAF target URI on `takePersistableUriPermission`
  refusal (`SafSave.kt` ~L79). This is pre-existing (OW-77), is the destination URI
  (not the source document), and is out of F-02 scope — noted for completeness.