# R-WIP-RESTORE — T14R F1 repair (WIP loss on warm same-URI re-open, D-F6 class)

Base: `8b2be2c` ("chain state: T14R continuation phase (F1/F2 booked); wake arming"),
branch `lane/r-wip-restore`, worktree `wt/rwip`. No merge (orchestrator merges).

## Steps

1. [x] Verified root cause statically in `app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt`:
   - `releaseDocument()` (line 459) closes the in-memory engines but leaves
     `session.pss` on storage (D-F6 by design).
   - `pendingRestore` (line 234) is armed ONLY in `init` (line 249) and consumed once in
     `onOpened` (line 346). After release + a WARM ACTION_VIEW of the SAME uri,
     `pendingRestore` is null → `onOpened` (line 342-345) applies no WIP → the next
     `rebuildDocState()` → `saveSession()` (line 1297) rewrites `session.pss` without
     the WIP. Matches the on-device F1 observation (free text lost).
2. [x] Repair in `releaseDocument()`: re-arm `pendingRestore` from the persisted store
   before going Empty (deputy ruling exec-d6b7dab2; cold-launch parity for warm
   same-URI opens; releaseDocument must NOT discard the WIP).
   - API adaptation (documented deviation from the ruling's literal snippet): the
     ruling sketched `sessionStore.load() as? LoadResult.Loaded`, but the frozen-contract
     `load()` returns `SessionState?` (legacy null bridge). Implemented with the
     primary API `loadResult()` (`core/session/.../SessionStoreImpl.kt:63`), mirroring
     the init block exactly — including `UnreadableVersion → sessionNotice`
     (refuse + inform, OW-6), instead of conflating it with Empty.
   - `forgetWip()` (line 472) verified: calls `sessionStore.clear()` + deletes
     `save_target.txt` + nulls `pendingRestore`. With the store cleared, the re-arm in
     `releaseDocument()` loads `Empty` → stages nothing → the forget flow still wins
     (no production caller yet; export-forget flow will call it while the doc is open,
     i.e. BEFORE release — the re-arm-after-clear case is what W4 pins).
   - Note on corrupt bytes: `loadResult()` throws `SessionFormatException` on a corrupt
     store — identical to the existing `init` behavior (line 248), so no new crash
     surface is introduced. F2 (transient Corrupt) stays booked separately, untouched.
3. [x] Witnesses `app/src/test/java/de/ii/pdfsigner/RWipRestoreWitnessTest.kt`
   (Robolectric, app tier, Ow89/R1Wire/AppSessionWiring patterns: injectSessionForTesting
   + real PdfBox engine document + NoTiles seam):
   - W1 `W1 warm same-URI re-open restores the WIP (F1)` — free text + ink → backAction
     (release path) → warm re-open SAME uri → both restored; session.pss byte-identical
     across the release and still carrying the WIP after the re-open's rewrite.
   - W2 `W2 warm re-open of a DIFFERENT uri applies nothing (isolation)` — WIP for uri A
     (form.pdf) → release → warm open of uri B (multipage.pdf) → nothing of A applied;
     store re-keyed to B with an empty WIP.
   - W3 `W3 cold-launch parity path unchanged` — release → fresh AppGraph construction
     (init re-arm path) → re-open same uri → WIP restored (pins that the repair did not
     regress the cold path).
   - W4 `W4 forgetWip wins over the re-arm (export-forget)` — free text → forgetWip →
     release (re-arm loads Empty) → re-open SAME uri → nothing restored.
   - Tier note (documented): the production `openDocument` cannot reach Opened at the
     Robolectric tier (no platform PdfRenderer); `injectSessionForTesting` drives the
     SAME `onOpened` (T13 seam), which is where the F1 consume/apply logic lives.
4. [x] Full battery green (fresh `--rerun-tasks` on :app after one transient):
   `:app:testDebugUnitTest` 205/205, `:ui:testDebugUnitTest` 17/17, `:ink:test` 23/23,
   `:core:test` NO-SOURCE in the root tree (core/core has main only — the 241 baseline
   is app+ui+ink; 241 + 4 new = 245 total). `:app:assembleDebug` BUILD SUCCESSFUL
   (app-debug.apk rebuilt).
   - Flake account (evidence, not a guess): the first full-battery run showed ONE
     failure in `Ow89RecreationGuardWitnessTest` scenario A ("Empty -> Loading",
     5 s awaitState deadline). Reproduced nowhere else: green in isolation ×2, paired
     with RWipRestore ×2 (incl. --rerun-tasks), full battery ×2, and at BASE (stash
     verified clean via git status). Scenario A never touches releaseDocument — the
     repair is mechanistically irrelevant to it; the failure is the documented
     awaitState/Loading-transient race class (docs/ADVISORY_LOG.md entry re
     exec-39bcaa64, R1Wire "Loading is a ~40-260 ms transient the first poll must WIN").
   - Defect reproduction evidence: with the repair stashed (git stash push of
     AppGraph.kt only), W1 FAILS at the restored-WIP assertion; restored → passes.
5. [x] Committed (explicit paths only: AppGraph.kt, RWipRestoreWitnessTest.kt,
   reports/R_WIP_RESTORE.md). Branch tip = the pinned SHA in the lane's final report.
   No merge — orchestrator reviews and merges.
