# Security Emulator Wave B2 — Save / Share / Restore

## Verdict

| Check | Verdict | Evidence |
|---|---|---|
| F-02 A→B save-target binding / no overwrite | **PASS** | B opened a new SAF create-document picker; A remained byte-identical. |
| F-07 Share | **PASS** | Android chooser showed `Sharing 1 file`, `B-signed.pdf`, and real targets (PDF Signer, Bluetooth, Print); app PID survived. |
| F-07 cold restore | **PASS** | After reboot, `MainActivity` restored `B.pdf`, `Page 1 of 1`; PID 1589 was stable across the observation window. |
| Release log assertions | **PASS** | No requested filename, URI, FR15, or canary token in either release-PID log; no crash diagnostic. |

- **Attempt:** `WAVEB2-20261205T175549Z-1401218`
- **Device:** `emulator-5560` only; no app force-stop and no R3 screenshots.
- **Start / finish:** 2026-12-05 17:55:49 UTC / 2026-12-05 18:03:37 UTC.
- **Installed release:** `de.ii.pdfsigner` 0.1.0 (versionCode 1), min/target SDK 37.
- **APK:** `reports/security_wave/canary/app-release-canary.apk`.
- **Installed and local APK SHA-256:** `e8c40d6107c98a21354f2fd5c0bdd47458aa4f17aa978682c6d9d00383e6aa74` (identical). See `release_build_identity.txt`.

## Commands and navigation

Environment for every command:

```sh
export ANDROID_HOME=/opt/android-sdk
export PATH=/opt/android-sdk/platform-tools:/opt/android-sdk/emulator:$PATH
export ANDROID_SERIAL=emulator-5560
```

Setup and launches (full output in `00_setup_launch_A.log` and `B_launch.log`):

```sh
adb -s emulator-5560 shell getprop sys.boot_completed   # 1 before testing
adb -s emulator-5560 push reports/security_wave/canary/Alice-contract.pdf /data/local/tmp/A.pdf
adb -s emulator-5560 push reports/security_wave/canary/Alice-contract.pdf /data/local/tmp/B.pdf
adb -s emulator-5560 shell chmod 644 /data/local/tmp/A.pdf /data/local/tmp/B.pdf
adb -s emulator-5560 logcat -c
adb -s emulator-5560 shell am start -a android.intent.action.VIEW \
  -d file:///data/local/tmp/A.pdf -n de.ii.pdfsigner/.MainActivity
# after A save:
adb -s emulator-5560 shell am start -a android.intent.action.VIEW \
  -d file:///data/local/tmp/B.pdf -n de.ii.pdfsigner/.MainActivity
```

Both source files were 865 bytes, SHA-256
`2ae5e6d10f61ca85e95cae778fac11e726e1c9418b87ea229866290d0bc13181`.

All taps were resolved from a fresh `uiautomator` dump by `ui_evidence.py`; no coordinate was assumed without a dump. The signature canvas was `[72,1094][1164,1634]` in the dumps. One stroke was entered with:

```sh
adb -s emulator-5560 shell input swipe 250 1400 850 1250 500
```

For each document the dump-driven route was:

```text
Sign -> one stroke -> Place on page -> Done
     -> More options -> Export / Share… -> Save
```

B first required `Capture new` because A's signature had been saved for reuse. In each SAF picker the filename field was tapped, then:

```sh
adb -s emulator-5560 shell input keycombination 113 29  # Ctrl+A
adb -s emulator-5560 shell input text A-target.pdf       # B: B-target.pdf
# tap the node whose text is SAVE
```

Representative evidence files:

- A: `A_sign_dialog.xml`, `A_after_stroke.xml`, `A_after_place.xml`, `A_after_done.xml`, `A_export_share.xml`, `A_saf_picker.xml`, `A_saf_filename_set.xml`, `A_after_save.xml`.
- B: `B_initial.xml`, `B_capture_new.xml`, `B_after_place.xml`, `B_after_done.xml`, `B_export_share.xml`, `B_save_attempt.xml`, `B_saf_filename_set.xml`, `B_after_save.xml`.
- Full commands, timestamps and resolved bounds/centres are in the adjacent `*.log` files.

## Timestamped results

| UTC | Event | Evidence |
|---|---|---|
| 17:55:49 | Wave B2 start line appended to `docs/SESSION_LOG.md` | attempt ID above |
| 17:56:05 | A launched by file VIEW intent | `00_setup_launch_A.log` |
| 17:56:39 | Pre-existing System UI crash dialog dismissed using dump-derived `Close app` centre | `A_sysui_recovery.log` |
| 17:57:02–17:57:17 | A signed, placed, Done | `A_draw_place.log`, `A_done.log` |
| 17:57:53 | A SAF create-document picker reached | `A_saf_picker.xml` |
| 17:58:28 | `/sdcard/Download/A-target.pdf` written | `A_target_after_save.txt` |
| 17:58:43 | B launched by file VIEW intent | `B_launch.log`, title `B.pdf` in `B_initial.xml` |
| 17:59:24–17:59:28 | **B Save opened SAF again** | `B_save_attempt.xml` |
| 17:59:51 | `/sdcard/Download/B-target.pdf` written; A re-hashed | `B_save_confirm.log` |
| 18:00:05 | Top-bar content-description `Share` tapped | `share_open.log`, `share_chooser.xml` |
| 18:00:22 | Share chooser screenshot | `share_chooser.png` |
| 18:00:31 | Chooser dismissed with Back; PID 2958 survived | `share_dismiss.log` |
| 18:00:37 | Save/share release-PID log captured | `release_save_share_pid2958.logcat.txt` |
| 18:00:43 | Reboot started | `cold_restore_reboot.log` |
| 18:02:44 | `sys.boot_completed=1` observed twice | `cold_restore_reboot.log` |
| 18:02:48–18:03:03 | MainActivity restored B; stable PID 1589; restore log captured | `restore_initial.xml`, `restore_stable.xml`, `release_restore_pid1589.logcat.txt` |
| 18:03:30 | A re-pulled and compared byte-for-byte with its post-A-save copy | `A_target_byte_identity.txt` |

## A→B no-overwrite result

**PASS.** B did not silently reuse A's bound target. `B_save_attempt.xml` shows the SAF `Downloads` create-document UI, the existing `A-target.pdf` entry, filename `B-signed.pdf`, and the `SAVE` button. This is the expected picker path for a document with no bound target.

| File | Size | SHA-256 |
|---|---:|---|
| `/sdcard/Download/A-target.pdf` immediately after A save | 3679 | `57e38bda7e2479878852ce908d174d58d2d166daf2e67302dbae11bb81754caf` |
| `/sdcard/Download/B-target.pdf` after B save | 3709 | `769cd2e7c1fd1650048321704a08676b28746925adfece595d07382655ddc9f9` |
| `/sdcard/Download/A-target.pdf` after B save | 3679 | `57e38bda7e2479878852ce908d174d58d2d166daf2e67302dbae11bb81754caf` |
| `/sdcard/Download/A-target.pdf` after cold restore | 3679 | `57e38bda7e2479878852ce908d174d58d2d166daf2e67302dbae11bb81754caf` |

Local copies are `A-target.saved.pdf`, `B-target.saved.pdf`, and `A-target.after-B-and-restore.pdf`. `cmp -s` between the first and last exited **0**, proving byte identity, not merely equal file size.

## Share and cold-restore result

**Share PASS.** `share_chooser.xml` contains `Sharing 1 file`, `B-signed.pdf`, `PDF Signer`, `Bluetooth`, and `Print`. `share_chooser.png` is the corresponding screenshot. The release PID was 2958 before opening the chooser and after Back. No crash line was found.

**Cold restore PASS.** `cold_restore_reboot.log` records the reboot and two consecutive `sys.boot_completed=1` checks. The exact launch was:

```sh
adb -s emulator-5560 shell am start -n de.ii.pdfsigner/.MainActivity
```

After five seconds, `restore_initial.xml` showed `B.pdf` and `Page 1 of 1`. A second dump three seconds later (`restore_stable.xml`) was still in the same document and `pidof de.ii.pdfsigner` remained 1589. Screenshot: `restore_initial.png`.

## Release log assertions

Captured logs:

- Save/share: `release_save_share_pid2958.logcat.txt` (124 lines).
- Cold restore: `release_restore_pid1589.logcat.txt` (62 lines).
- Combined input for assertions: `release_combined.logcat.txt` (186 lines).

Method: `grep -nF -- TOKEN release_combined.logcat.txt`; exit 1 with empty output is the expected absence result. Full commands/results are in `log_token_grep.txt` and `log_assertions.summary.txt`.

| Token | Matches |
|---|---:|
| `A.pdf` | 0 |
| `B.pdf` | 0 |
| `A-target.pdf` | 0 |
| `B-target.pdf` | 0 |
| `content://` | 0 |
| `file://` | 0 |
| `FR15TileRender` | 0 |
| `FR15TileAudit` | 0 |
| `secretField` | 0 |
| `attackerControlledParserToken` | 0 |

`release_crash_grep.txt` is empty: no `FATAL EXCEPTION`, `AndroidRuntime`, or `am_crash` line in the release-PID logs.

Third-party/platform lines were separated into `third_party_runtime_lines.log`, with counts in `third_party_summary.txt`. They are Android runtime/graphics/IME/ProfileInstaller messages plus PdfBox-Android font/parser informational warnings (for example fallback fonts and HWUI/libc emulator messages). None contains any asserted filename, URI, FR15, or canary token.

## Environmental notes

- Before the app became visible, emulator-5560 showed a `System UI keeps stopping` dialog (`A_initial.xml`). `Close app` was tapped from its dumped bounds; this dismissed the system dialog, not a force-stop of PDF Signer. PDF Signer then ran normally with stable PID 2958 through save/share.
- The guest `screencap` binary failed with the emulator graphics assertion `!rcEnc->featureInfo()->hasReadColorBufferDma`. The failed 72-byte diagnostic was preserved as `A_initial.screencap_failure.txt`, not represented as a screenshot. Valid screenshots were instead captured with `adb -s emulator-5560 emu screenrecord screenshot ...`; see `share_screenshot.log` and the two PNGs.
- No product or test source was modified. All artifacts remain uncommitted under `reports/security_wave/smoke/`.
