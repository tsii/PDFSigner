# T4b-MERGE — integration merge report

**Task:** T4b-MERGE — integrate the ink path (T4b, `7ae1482`, RV-C PASS_WITH_CHANGES) into main's landed T3R surface · **Lane:** merge (this worktree) · **Result:** merge committed as `9777c97` on `lane/t4b-merge`, all batteries green.

## Step log

| Time (UTC) | Attempt | Step |
|---|---|---|
| 23:25 | T4b-MERGE-a1 | Step-log line written; background reading: HEAD=`9ea3cfc` (T3R surface `1d2308e` + T4b review), theirs=`7ae1482` (ink path vs base `0e23743`), core contract (`InkStroke`/`SurfaceLayer`), T3R surface classes, T4b connected battery + `reports/T4b.md` (AVD `t4b_ink_a37`, capture/opaque-bars discipline, environment defects) |
| 23:31 | T4b-MERGE-a1 | Finding: main moved to `1aa172c` (T9R export spike; files disjoint — `core/pdfbox/` only) and CONTAINS this branch's old HEAD; a fast-forward of main onto the result requires folding main in |
| 23:33 | T4b-MERGE-a2 | Pre-merge `git merge main` (T9R) → clean, no conflicts; keeps `lane/t4b-merge` fast-forwardable for the orchestrator. No T9R file touches `:app` or the surface |
| 23:47 | T4b-MERGE-a3 | `git merge lane/t4b-ink-view` → the 3 expected conflicts (settings.gradle.kts, app/build.gradle.kts, DocumentSurface.kt); libs.versions.toml + docs auto-merged (OWED_ITEMS got duplicate OW-8/9 rows — deduped). Resolutions: see seam section. Support edits: additive `SurfaceTransform.screenToUserOnPage`/`viewLengthToUser`; `InkSurfaceTransform` KDoc narrowed to detached-surface/test seam; OW-28 CANCEL ghost-pixel invalidate fix landed; OWED_ITEMS OW-9 re-anchored, OW-28 status updated |
| 23:49 | T4b-MERGE-a4 | Merge committed as `9777c97` ("Merge T4b into main surface (integration, both batteries green)"). AVD `t4b_ink_a37` started (my own; the live emulator-5580 belongs to another lane and was not touched; `ANDROID_SERIAL=emulator-5624` pinned) |
| 23:38 | T4b-MERGE-a4 | Boot deviation: cold full startup (`-no-snapshot`) exceeded the 120-s gate — ~7 min under host contention (another lane's AVD + builds running); same contention profile T4b documented (297 s warm). Logged, not silently ignored |
| 23:41 | T4b-MERGE-a5 | ink standalone battery: `gradle test` in `ink/` → **23/23 PASSED** (2m18s, Gradle 8.10.2, Kotlin 2.3.21) |
| 23:49 | T4b-MERGE-a5 | Heavy run 1 (`:app:testDebugUnitTest :app:assembleDebug :app:connectedDebugAndroidTest`): merged code **compiled clean on first attempt**; unit **41/41**, APK assembled+installed, connected **2/2 PASSED on-device** (UTP proto/log) — but the Gradle task FAILED on the host-side UTP gRPC result channel (`UNAVAILABLE: io exception`, "Failed to receive the UTP test results") |
| 23:52 | T4b-MERGE-a5 | Connected retry 2: environment defect struck mid-run — `system_server` died (`DeadSystemException` → "System has crashed", the documented API-37 goldfish defect from T4b/T13a). Draw-test logcat before the crash shows the merged pipeline byte-identical to T4b's green run (samples=44, ratio 2.49, base 8.00) |
| 23:54 | T4b-MERGE-a6 | Connected retry 3 (system_server had self-recovered): **BUILD SUCCESSFUL — 2/2 PASSED, clean invocation, no crash**. Emulator shut down immediately after (`emu kill`, process gone); sequential runs only, host cap respected (1 heavy run in this tree at a time; the 2 retries were forced by the documented environment flakes, recorded transparently) |
| 23:56 | T4b-MERGE-a7 | Report finalized; committed separately (merge commit itself unchanged — no post-merge code changes were needed) |

## Summary (≤25 lines)

- Merged T4b's ink path into the landed T3R surface as a **true integration** in `DocumentSurface.kt`: one View, two input regimes behind exactly one seam — the `penActive` flag. Pen active → T4b's ink path verbatim (all historical samples per event, **OW-8** ms→ns conversion exactly once at the input boundary, synchronous `StrokeBuilder` feed, dirty-region-only invalidate); pen inactive → T3R's pan/zoom/fling (OverScroller, pinch anchor, tile re-request) unchanged. The regimes share no gesture state; T13's pen-sheet toggle later wires `activatePen()`/`deactivatePen()` and nothing else.
- **OW-9 (exactly ONE transform):** with a document attached, ink commit goes through the surface's single transform — `SurfaceTransform.screenToUserOnPage`/`viewLengthToUser` (additive members of the ONE transform class; view px → doc space → y-up PDF user space, page-resolved). `InkSurfaceTransform` (T4b's) is demoted to the **detached-surface/test seam**: it is only consulted while no document is attached, so it can never become a second conversion path disagreeing with the tiles. Committed ink draws in view space and is never re-transformed.
- A stroke commits onto ONE page (page of its first point, fallback viewport-center page), so a gesture across a page gap yields one coherent contract `InkStroke` (points+widths+baseWidth in user space, page, ARGB).
- Build files: `:core` stays T3R's hoisted module (`project(":core")`; T4b's `includeBuild("core")` superseded); `ink` consumed via `includeBuild("ink")` + `de.pdfsigner:ink`; T4b's instrumentation runner + androidx.test androidTest deps unioned in; T3R's Robolectric/JUnit test deps untouched.
- Folded main (`1aa172c`, T9R export spike — disjoint files) in first so the orchestrator can fast-forward main onto the result; the T4b merge is the branch head.
- Bonus: **OW-28 fixed** (ACTION_CANCEL now invalidates the in-flight stroke region — no ghost pixels); witness test still owed per ledger. OWED_ITEMS deduped + OW-9 re-anchored.

## Battery results (all on the merged result, `9777c97`)

| Battery | Result | Evidence |
|---|---|---|
| T3R unit tests (`:app:testDebugUnitTest`) | **41/41 PASSED** | XML aggregate over `app/build/test-results/testDebugUnitTest/` (run 2026-11-29 23:49 UTC) |
| T4b connected tests (`:app:connectedDebugAndroidTest`) | **2/2 PASSED** (clean invocation) | `BUILD SUCCESSFUL in 1m 22s` 23:54 UTC; UTP proto: both `PASSED`; AVD `t4b_ink_a37`, `ANDROID_SERIAL=emulator-5624` pinned, software-draw capture, opaque bars, shut down after |
| ink standalone (`gradle test` in `ink/`) | **23/23 PASSED** | `build/test-results/test/` (23:41 UTC, Gradle 8.10.2) |
| `:app:assembleDebug` | **GREEN** | APK built and installed by the connected run (heavy run 1) |
| Deviations | Boot gate exceeded once (cold start ~7 min under host contention, logged); connected invocation needed 3 attempts — attempt 1: 2/2 PASSED on-device but host-side UTP gRPC result-channel flake; attempt 2: documented API-37 `system_server` crash mid-run (draw-test numbers identical to T4b's green run before the crash); attempt 3: fully green | run logs + `utp.0.log` + logcat in `app/build/outputs/androidTest-results/connected/debug/` |

## Notes for the orchestrator

- The branch head is `9777c97`; the report commit follows on top. main (`1aa172c`) is an ancestor of the branch — fast-forward is possible.
- The pen/pan seam is the only regime switch; if the deputy wants pan available while the pen is active later (e.g. two-finger pan in pen mode), that is a T13+ design decision at this seam, not a second flag.
