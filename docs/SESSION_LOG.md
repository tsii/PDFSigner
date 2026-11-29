# Session log — toolchain / environment actions

| UTC | Lane | Action | Evidence |
|---|---|---|---|
| 2026-11-29 22:19 | T13a (wt/ui, lane/t13a-chrome) | First build in this worktree resolved the `com.android.library:com.android.library.gradle.plugin:8.13.2` marker ONLINE (not in the offline Gradle cache; only the application marker 8.5.2/8.13.2 was). dl.google.com reachable (HTTP 200). All other artifacts came from the cache. | reports/T13a.md step log 22:19Z |
| 2026-11-29 22:31 | T13a | Created AVD `t13a_ui_a37` (pixel_7, system-images;android-37.0;default;x86_64, 2 GB) for self-check renders; emulator 37.2.12.0 headless (`-no-window -gpu swangle`). Not deleted; no build impact. | reports/T13a.md "Emulator findings" |
| 2026-11-29 23:12 | T13a | Emulator instance killed (own process only); AVD settings reset (wm size/density, font scale, policy_control, SystemUI re-enabled). | — |
