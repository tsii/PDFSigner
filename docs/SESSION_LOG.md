# Session Log — toolchain installs and environment changes

Project language: English. Every tool install / environment change is logged here (AGENTS.md convention).
Times are UTC. Container is disposable; nothing outside the container is changed.

## Environment found (pre-existing, not installed in this session)

| Item | Value | Evidence |
|---|---|---|
| JDK | OpenJDK 17.0.20.1 (`/usr/bin/java`, Debian `17.0.20.1+1-1-deb12u1`); JDK 21 also present under `/usr/lib/jvm` | `java -version` 2026-11-29 21:27 |
| Gradle (system) | 8.10.2 at `/usr/local/bin/gradle` | `gradle --version` |
| Gradle wrapper distributions cached | 8.10.2, 9.5.1, 9.9.1 (`~/.gradle/wrapper/dists`) | directory listing |
| Gradle dependency cache | AGP 8.5.2–8.13.2, Kotlin GP 1.9.24–2.4.21, Compose BOMs 2024.10.01/2025.12.01/2026.09.00 (cache listing; not scanned further — Rule 14) | `~/.gradle/caches/modules-2` |
| Android SDK | `/opt/android-sdk` (owned by `dev`, writable); platforms android-35, android-36; build-tools 34.0.0, 35.0.0; cmdline-tools `latest`; platform-tools 37.0.1; licenses accepted | `sdkmanager --list_installed` |
| `ANDROID_HOME` | not set globally → `local.properties` (`sdk.dir=/opt/android-sdk`, git-ignored) is required for a clean checkout build, or export `ANDROID_HOME=/opt/android-sdk` | `env` |

## 2026-11-29 — T1 scaffold (lane/t1-scaffold)

| Time | Action | Details / verification |
|---|---|---|
| 21:27 | Toolchain inventory | See "Environment found". Network to `dl.google.com` and `services.gradle.org` reachable (HTTP 200). |
| 21:27 | Evidence: current stable Android API | Parsed `https://dl.google.com/android/repository/repository2-3.xml`: `platforms;android-37.2` rev 2, `channel=stable`, not obsolete ("Android SDK Platform 37.2"); `build-tools;37.0.0` stable (repository2-1.xml). Beta packages 37.2-beta1..3 are listed under the stable channel too but carry "beta" in their display names — not used. |
| 21:28 | **Installed** Android SDK Platform 37.2 | `sdkmanager --sdk_root=/opt/android-sdk --channel=0 "platforms;android-37.2"` → `/opt/android-sdk/platforms/android-37.2` (14 MB; `AndroidVersion.ApiLevel=37.2`, `ExtensionLevel=24`, `IsBaseSdk=true`, Pkg.Revision=2). |
| 21:28 | **Installed** Android SDK Build-Tools 37.0.0 | same sdkmanager call → `/opt/android-sdk/build-tools/37.0.0` (130 MB). Pinned via `buildToolsVersion = "37.0.0"` in `app/build.gradle.kts`. |
| 21:28 | Observation | cmdline-tools `latest` prints "This version only understands SDK XML versions up to 3 but an SDK XML file of version 4 was encountered" — harmless for the install; AGP 8.13.2 parsed the platform fine (build green). |
| 21:35 | **Generated** Gradle wrapper | `gradle wrapper --gradle-version 9.5.1 --distribution-type bin` run from the project root with the cached 9.5.1 distribution (system Gradle 8.10.2 cannot evaluate AGP 8.13.2 scripts). `gradle-wrapper.jar` sha256 `497c8c2a…a9c7` == official `gradle/gradle` v9.5.1 tag artifact. No wrapper search performed. |
| 21:36–21:41 | Build attempt 1 (failed, kept as evidence) | BOM 2026.09.00 → `:app:checkDebugAarMetadata`: Compose 1.12.1 artifacts "require Android Gradle plugin 9.1.0 or higher". Side effect: Compose 1.12.1 artifacts were downloaded into the Gradle cache (remain cached, unused). |
| 21:41–21:43 | Build attempt 2 (failed) | BOM 2025.12.01; `:app:extractDebugSupportedLocales`: `generateLocaleConfig = true` needs `res/resources.properties` → added (`unqualifiedResLocale=en`). |
| 21:43–21:48 | Build attempt 3 — **`./gradlew assembleDebug` GREEN** | 39 tasks, 5m15s. Warnings (documented, not errors): AGP 8.13.2 "tested up to compileSdk 36" (suppressible via `android.suppressUnsupportedCompileSdk=37.2`, deliberately not suppressed); D8 "API level of 37 is not supported by this compiler" ×17; AGP uses Gradle features deprecated for Gradle 10. |
| 21:49 | Verification | Merged manifest `app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml`: no `android.permission.INTERNET`, no dangerous permissions; `aapt2 dump permissions` confirms. See `reports/T1.md`. |
| 21:53–21:55 | Commit + hand-back hygiene | "T1: scaffold" committed; scratch-repo test (git blocks merges over untracked / locally modified files of the same path, even byte-identical). `main` already tracked `reports/T1.md` (the 21:26 stub was swept into the orchestrator's bookkeeping commits), so the branch carries the final report and this log stays **untracked in root only** (merge-safe). Root checkout handed back to `main` at 22:02. |
| 21:55–21:57 | **Clean-checkout build GREEN** | `git clone --branch lane/t1-scaffold` → `/tmp/t1-clean`; `ANDROID_HOME=/opt/android-sdk ./gradlew assembleDebug` (no `local.properties`) → BUILD SUCCESSFUL in 2m16s; APK sha256 identical to the root build (`5d14d801…f1c04`) → reproducible. Pinned copy moved out of root to `/tmp/t1-clean/artifacts/t1/app-debug.apk(.sha256)` (no `.gitignore` on `main` yet). |
| — | Rule 14 note | The harness observed and killed a stray `find / -name gradle-wrapper.jar` during this session. No filesystem/cache/build-directory scans are performed for the remainder of the task; only targeted reads of known paths. |

Not done in T1 (out of scope): no emulator, no system image, no PDF library.
- 2026-11-29 ~23:55 UTC — Installed `fonts-roboto` via apt (installed by the ACC pass seat so master rasters use the specified font; logged here per project convention by the orchestrator).

## T4b session (2026-11-29 22:11–23:15 UTC, lane/t4b-ink-view)

| Time (UTC) | Item | Evidence |
|---|---|---|
| 22:13 | **Installed** Android system image `system-images;android-37.0;default;x86_64` (rev 6) | `sdkmanager --channel=0` → `/opt/android-sdk/system-images/android-37.0/default/x86_64`; first API-37 image on this host (app minSdk 37 needs it). Cold AVD data-partition creation made the very first boot exceed the R15 gate (168 s); warm boots: 297 s under multi-emulator host contention (2 GB), **72 s compliant** after raising `hw.ramSize` to 4096. |
| 22:14 | Created AVD `t4b_ink_a37` (pixel_7 profile, 4096 MB) | `avdmanager create avd`; emulator flags: `-no-window -gpu swiftshader_indirect -no-audio -no-boot-anim -no-snapshot`; one AVD only, shut down when idle. |
| 22:25–23:14 | **One heavy build** `./gradlew connectedDebugAndroidTest` (first green compile 3m30s; later runs incremental, 38s–2m34s) | Composite builds `includeBuild("core")` + `includeBuild("ink")` resolve cleanly; ink Kotlin bumped 2.0.21 → 2.3.21 (metadata compatibility with the app compiler; no ink source/math change). |
| 23:11–23:14 | **Both instrumented tests GREEN** | draw test: passed in 2 connected runs (XML) + solo `am instrument` "OK (1 test)"; frame test: passed in 1 connected run (XML) + solo "OK (1 test)". |
| 23:12 | Environment defect documented (not app code): API-37 emulator `system_server` SIGABRT in `TaskSnapshotPer` thread → `GoldfishMapper::readFromHost` (gralloc readback at activity-close snapshots) — flaky, kills combined invocations at teardown; reproduced with 2 GB and 4 GB RAM; crash trace captured in logcat (`-b crash`). | Workarounds tried: `FLAG_SECURE` (ineffective), 4 GB guest RAM (no fix), method ordering (mitigates). Per-method runs are clean. |


## T13a lane (2026-11-29, wt/ui — from the lane's own session log)

# Session log — toolchain / environment actions

| UTC | Lane | Action | Evidence |
|---|---|---|---|
| 2026-11-29 22:19 | T13a (wt/ui, lane/t13a-chrome) | First build in this worktree resolved the `com.android.library:com.android.library.gradle.plugin:8.13.2` marker ONLINE (not in the offline Gradle cache; only the application marker 8.5.2/8.13.2 was). dl.google.com reachable (HTTP 200). All other artifacts came from the cache. | reports/T13a.md step log 22:19Z |
| 2026-11-29 22:31 | T13a | Created AVD `t13a_ui_a37` (pixel_7, system-images;android-37.0;default;x86_64, 2 GB) for self-check renders; emulator 37.2.12.0 headless (`-no-window -gpu swangle`). Not deleted; no build impact. | reports/T13a.md "Emulator findings" |
| 2026-11-29 23:12 | T13a | Emulator instance killed (own process only); AVD settings reset (wm size/density, font scale, policy_control, SystemUI re-enabled). | — |
| 2026-12-01T21:29:17Z (source: clock) | Registry fix: added China-GLM5.4 back to ~/.pi/agent/models.json (backup kept; gateway 172.28.8.10:9000 serves it — /v1/models lists 70 incl. China-GLM5.4; API smoke SMOKE-OK-GLM54; harness spawn probe HARNESS-SPAWN-OK-GLM54). Cause: the models refresh during the hardware upgrade dropped the local entry while the gateway kept serving it. |
| 2026-12-01T21:30:45Z (source: clock) | pi provider config "my" synced with the gateway (client instruction: all models, maximal ctx windows): 70 models now registered — 8 added (incl. China-Deepseek-v4-pro, China-Deepseek-flash, gpt-6.2-astra/sol, work-anthropic-claude-*), 62 raised to the gateway's maximal caps (Deepseek 1M/393k, GPT-6 922k/128k, Claude 200k/64k, GLM-5.3 1M). EXCEPTION: work-zai-org-glm-5.3-verda kept at the BINDING 262,144 cap (AGENTS.md model mapping). Backups: models.json.bak-pre70. |
| 2026-12-04T04:28:00Z (source: clock) | F6 (wt/f6fix, attempt 2cb7938b) | Fresh-worktree battery prerequisites: copied the git-ignored `local.properties` (sdk.dir=/opt/android-sdk) from the main checkout; first `:app:testDebugUnitTest` failed 114/311 on ONE cause (`run tools/pdfbox_port_assets.sh first` — git-ignored pdfbox port assets absent). Fixed offline: copied the pinned AAR `artifacts/cache/pdfbox-android-2.0.27.0.aar` (sha256 30277f87…d88c7) from the main checkout and ran the idempotent `tools/pdfbox_port_assets.sh` (no download; 113 asset files). Re-run green 311/311. JVM-module gates (`--rerun-tasks --no-build-cache`) to avoid FROM-CACHE results. | reports/F6_FIX.md, build/fix6_app_envfail.log |
| 2026-12-04T05:03:10Z (source: clock) | FR-17 IMPL (wt/fr17, branch fr17-auto-place, attempt 997eed70) | START: FR-17 implementation lane (visual route). Worktree freshly created from main @ 6a6f006 (verified `git log -1`: 6a6f00689842f88c56147fc3a4e6a351a632ce51). Scope: "Place on page" auto-places the signature centred in the bottom third of the current page without a page tap; past-tense copy unchanged; S04b handles stay. Gates to build/fr17_*.log. | this line; build/fr17_*.log (follow) |
| 2026-12-04T05:51:08Z (source: clock) | FR-17 IMPL (wt/fr17, attempt 997eed70) | DONE (implementation + witnesses; review pending): "Place on page" now inserts the stored/captured signature at once — centred in the bottom third of the page the viewport shows (anchor = page middle x, bottom + height/6; `insertAuto` → the unchanged `insertAt` path; no page tap; S04b handles state unchanged; no-geometry fallback keeps the tap insert). 13 new tests (4 RED→GREEN graph-level, math, handles), 5 position-dependent witness helpers moved to the tap-to-insert test seam. Full offline battery on the final tree ALL GREEN: ui 56/0, app 324/0 (baseline 311/0), frHarness 7/0, forms 32+32/0, export 11+11/0, session 43/0, assembleDebug EXIT 0 (apk sha256 703ac9a4…e73f). Harness finding (pre-existing, routed): the shared Robolectric JVM delivers Compose recomposition frames to the FIRST composing class only — Fr10HandleResizeWitnessTest depends on its class order; FR-17 witness composes nothing by design. Flagged for decision: auto-placed signature can be below the fold in landscape / zoomed views (page-relative per the brief; no viewport code touched). | reports/FR17_AUTO_PLACE.md, build/fr17_*.log |
| 2026-12-04T05:51:23Z (source: clock) | FR-17 IMPL (wt/fr17, attempt 997eed70) | Fresh-worktree prerequisites (as in F6): copied the git-ignored `local.properties` (sdk.dir=/opt/android-sdk) and the pinned `artifacts/cache/pdfbox-android-2.0.27.0.aar` (sha256 30277f87…d88c7) from the main checkout, ran the idempotent `tools/pdfbox_port_assets.sh` (113 asset files, no download). No toolchain installs. | build/fr17_baseline_app.log (pristine tree 311/0) |
- 2026-12-04 10:5x UTC (orchestrator): pi config update per client routing R32/§12 — added `cortecs/kimi-k3.1-pro` to ~/.pi/agent/models.json (OpenRouter-outage fallback seat; live catalog verified against api.cortecs.ai; ctx 1048576, maxTokens 64000 conservative). Backup: models.json.bak-add-cortecs-kimi-k31-*. All other routed roles resolve: my/* explicit, openrouter (kimi-k3.1-pro, muse-spark-1.3) via built-in store.
- 2026-12-04 11:0x UTC (orchestrator): pi context windows maximized per operator instruction (models.json + models.local.json, 55 entries -> 1048576; exceptions: claude-* kept at 200000 Anthropic cap, gpt-5.x/6.x/codex kept at 922000 gateway cap, bge-m3 embeddings kept 8192 (architecture), gpt-image untouched, small qwen-4b/gemma kept 262144; work-zai-org-glm-5.3-verda set to 262144 = AGENTS.md binding ctx cap, previous 1000000 had exceeded it). Backups: *.bak-ctxmax-all-20261204T*.
