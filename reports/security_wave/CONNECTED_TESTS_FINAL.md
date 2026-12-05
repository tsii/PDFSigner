# Security Wave A — final connected instrumentation (emulator-5560)

**Date:** 2026-12-05 · **Merged code:** main (SF-01/06/02/07 + F2 + Ink band fix) · **Device:** emulator-5560, AVD acc3_a37, native 1236×2748 / density 480, API 37.

## Result

| Suite | Result |
|---|---|
| `:app:connectedDebugAndroidTest` | **EXIT 0 — 9/9 passed** |
| `:pdfbox:connectedDebugAndroidTest` | **EXIT 0 — 4/4 passed** |

App classes: InkSurfaceInstrumentedTest 2, ShareFileProviderInstrumentedTest 1, MainActivityMultipageWitnessTest 2, Fr15NativeCanaryInstrumentedTest 1, RealTileSourceInstrumentedTest 3. The SF-07 nested FileProvider payload/read-back witness passed.

Logs: `app_connected_final.log`, `pdfbox_connected_final.log`; UTP/XML under `app/build/outputs/androidTest-results/connected/` and `pdfbox/build/outputs/androidTest-results/connected/`. APK hashes in `APK_SHA256SUMS_FINAL.txt`.

## Environment stabilisation (not product code)

The stock emulator image crashed `system_server` in `TaskSnapshotConvertUtil`/`GoldfishMapper` (`hasReadColorBufferDma`) when activities closed. This is the same goldfish readback defect documented in `reports/T4b.md`. Mitigations applied to the AVD only:

1. `acc3_a37` RAM 1536 MiB -> 4096 MiB, data partition 800 MiB -> 2 GiB (matching the stable T4b profile).
2. Emulator started with `-feature -GLDMA -feature -GLDMA2`.
3. Persistent test-environment framework resource change: `config_disableTaskSnapshots=false` -> `true` in `/system/framework/framework-res.apk` (rebuilt with apktool 3.0.3, signed with the AOSP test platform key, pushed via `-writable-system`/`adb remount`). Verified effective with `cmd overlay lookup android android:bool/config_disableTaskSnapshots` = true after reboot. This affects only the disposable emulator's window snapshots, not the app under test.
4. AVD restored to native 1236×2748 / 480 before the final run.

The initial InkSurface failure was a stale test band, not a product regression: FR-6 set the production max width ratio to 1.90, while the test still allowed 1.65. The identical `width 15.2 outside band [2.4, 13.2]` failure was reproduced on pristine e641cda. Test-only fix `de24fc2` (merged as `c576f5f`) derives the band from `Fr6ExpressiveCurve`; review PASS.

## Artifacts

- `APK_SHA256SUMS_FINAL.txt`
- `app_connected_final.log`, `pdfbox_connected_final.log`
- Earlier failure/triage logs retained for honesty: `app_connectedDebugAndroidTest.log`, `app_failure_logcat*.log`, `rerun_isolated.log`, `app_connected_t4bprofile*.log`, `app_connected_overlay.log`, `am_instrument_full.log`, baseline log in `/tmp/sf07-baseline-e641cda/build/baseline_ink_connected.log`.
