# Release Logcat Canary — Security Emulator Wave B1

- **Attempt:** `wave-b1-canary-20261205T175058Z`
- **Evidence window:** 2026-12-05 17:50:58–17:54:01 UTC
- **Device:** `emulator-5560` only; `sys.boot_completed=1`; ADB state `device`.
- **Working directory:** `reports/security_wave/canary/`.
- **Overall security result:** **PASS**. No forbidden canary or release-diagnostic string occurred in any release PID log, the malformed file produced the generic error UX without a crash, and the debug control preserved both required diagnostics.

## Scope and constraints

Only `adb -s emulator-5560` was used. No other device was targeted, the app was never force-stopped, and no product or test source was modified. No R3 screenshot activity occurred; only the two requested canary screenshots were captured. All artifacts remain uncommitted.

| Canary / control | Result | Evidence |
|---|---|---|
| Valid release AcroForm | **PASS** | PID 2603; document opened as `Alice-contract.pdf`, page 1 of 1; zero forbidden literals in `release_valid_logcat.txt`. |
| Malformed release parser input | **PASS** | PID 2603; generic dialog: “Could not open the document” / “The file is not a readable PDF. It may be damaged.”; no crash markers; zero forbidden literals. |
| Release field interaction | **NOT TRIGGERED — log assertion PASS** | The valid page and mapped field coordinate were exercised, but no editable field was exposed (`EditText=0`, focused nodes=0). `CanaryText` was therefore **not** entered; no field failure is claimed. `release_field_logcat.txt` has zero forbidden literals. |
| Debug diagnostics control | **PASS** | PID 2788; 12 `FR15TileRender` lines and one `FR15TileAudit` line; all canary URI/field/parser literals absent. |
| Final signed-release reinstall | **PASS** | `Success` in `release_reinstall.txt` at 17:54:00–17:54:01 UTC. |

## Environment

```bash
export ANDROID_HOME=/opt/android-sdk
export PATH=/opt/android-sdk/platform-tools:/opt/android-sdk/emulator:$PATH
export ANDROID_SERIAL=emulator-5560
adb -s emulator-5560 shell getprop sys.boot_completed   # 1
```

Python fixture generation used pypdf 7.2.0. The release APK was signed and verified with `/opt/android-sdk/build-tools/37.0.0/apksigner` (APK Signature Scheme v3).

## 1. Fixtures

`create_fixtures.py` creates and validates the requested structures:

- `Alice-contract.pdf`: one 612×792 page; merged AcroForm field/widget dictionary with `/FT /Tx`, `/T (secretField)`, `/Rect [72 650 300 690]`, `/F 4`; the same indirect object is in page `/Annots` and `/AcroForm /Fields`.
- `attackerControlledParserToken.pdf`: deliberately malformed bytes containing both marker strings.

```bash
python3 reports/security_wave/canary/create_fixtures.py
adb -s emulator-5560 push reports/security_wave/canary/Alice-contract.pdf /data/local/tmp/Alice-contract.pdf
adb -s emulator-5560 push reports/security_wave/canary/attackerControlledParserToken.pdf /data/local/tmp/attackerControlledParserToken.pdf
adb -s emulator-5560 shell chmod 644 /data/local/tmp/Alice-contract.pdf /data/local/tmp/attackerControlledParserToken.pdf
```

Both device files were verified as world-readable (`-rw-r--r--`, 865 and 132 bytes).

| Fixture | SHA-256 |
|---|---|
| `Alice-contract.pdf` | `2ae5e6d10f61ca85e95cae778fac11e726e1c9418b87ea229866290d0bc13181` |
| `attackerControlledParserToken.pdf` | `2b4ff8dc315834346037d7069c5057f95c7525ccc7ca923d7709df292ffbfa37` |

## 2. APK signing, installation, and hashes

```bash
/opt/android-sdk/build-tools/37.0.0/apksigner sign \
  --ks /home/dev/.android/debug.keystore --ks-pass pass:android \
  --out reports/security_wave/canary/app-release-canary.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk
/opt/android-sdk/build-tools/37.0.0/apksigner verify --verbose \
  reports/security_wave/canary/app-release-canary.apk
adb -s emulator-5560 install -r reports/security_wave/canary/app-release-canary.apk
```

| APK | SHA-256 |
|---|---|
| `app/build/outputs/apk/release/app-release-unsigned.apk` | `27920ee6d8169a1c66bb7535c621dd117713e738fe8a6253e7e97a93312d333a` |
| `reports/security_wave/canary/app-release-canary.apk` (signed) | `e8c40d6107c98a21354f2fd5c0bdd47458aa4f17aa978682c6d9d00383e6aa74` |
| `app/build/outputs/apk/debug/app-debug.apk` | `1a109ba7b0419337e80430eef6a593bb30bc96f82b2ab71cc3782c17c8804096` |

## 3. Commands and timeline

All timestamps below are host UTC. For each launch, logcat was cleared first, the listed `am start` command was run, and capture followed after the stated wait.

| UTC | Action |
|---|---|
| 17:50:58 | Wave B1 start appended to `docs/SESSION_LOG.md`. |
| 17:51:28 | Fixtures generated, validated, pushed, and permission-checked. |
| 17:51:40 / 17:51:41 | Release APK signed / installed. |
| 17:51:47 | Valid release canary launched; five-second wait. |
| 17:51:55 | Valid UI dump and PID log captured; PID 2603. |
| 17:52:12 | Valid screenshot acquired through emulator console fallback. |
| 17:52:17 | Malformed release canary launched; five-second wait. |
| 17:52:23 / 17:52:24 | Malformed screenshot / UI dump, PID, and PID log captured; PID 2603. |
| 17:52:45 | Valid document relaunched for the conditional field exercise. |
| 17:52:48 | Mapped field coordinate `(376,617)` tapped once; two-second wait and UI dump. |
| 17:52:59 | Additional release field-exercise PID log captured; PID 2603. |
| 17:53:11 | Debug APK installed. |
| 17:53:12 | Valid debug control launched; five-second wait. |
| 17:53:17 | Debug PID log captured; PID 2788. |
| 17:53:57 | Assertion/grep evidence generated. |
| 17:54:00–17:54:01 | Signed release APK reinstalled as the final device operation. |

Launch commands:

```bash
# Valid release
adb -s emulator-5560 shell am start -a android.intent.action.VIEW \
  -d file:///data/local/tmp/Alice-contract.pdf \
  -n de.ii.pdfsigner/.MainActivity

# Malformed release
adb -s emulator-5560 shell am start -a android.intent.action.VIEW \
  -d file:///data/local/tmp/attackerControlledParserToken.pdf \
  -n de.ii.pdfsigner/.MainActivity

# Debug control
adb -s emulator-5560 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5560 logcat -c
adb -s emulator-5560 shell am start -a android.intent.action.VIEW \
  -d file:///data/local/tmp/Alice-contract.pdf \
  -n de.ii.pdfsigner/.MainActivity

# Final device operation
adb -s emulator-5560 install -r reports/security_wave/canary/app-release-canary.apk
```

UI/PID/logcat capture pattern:

```bash
adb -s emulator-5560 shell uiautomator dump /data/local/tmp/wave_b1_<case>_ui.xml
adb -s emulator-5560 pull /data/local/tmp/wave_b1_<case>_ui.xml <case>_ui.xml
adb -s emulator-5560 emu screenrecord screenshot <case>.png
pid=$(adb -s emulator-5560 shell pidof de.ii.pdfsigner | tr -d '\r')
adb -s emulator-5560 logcat -d --pid="$pid" > <case>_logcat.txt
```

For the field exercise, the tap was:

```bash
adb -s emulator-5560 shell input tap 376 617
```

This coordinate maps the center of PDF `/Rect [72,650,300,690]` on the 612×792 page into the observed page viewport `[0,264][1236,2076]` at 1236-pixel page width. The pre-tap valid UI already had no `EditText`; the post-tap UI also had no `EditText`, no focused node, and no text-entry surface. Therefore `adb shell input text CanaryText` was not issued: there was no exposed input target. The tap and resulting logcat were still captured.

## 4. Assertions

The following literal strings were checked against **every line** of all three release PID logs (`release_valid_logcat.txt`, `release_malformed_logcat.txt`, `release_field_logcat.txt`):

```text
Alice-contract
secretField
attackerControlledParserToken
FR15TileRender
FR15TileAudit
content://
file://
```

| Release log | PID | Lines | Forbidden matches |
|---|---:|---:|---:|
| `release_valid_logcat.txt` | 2603 | 60 | **0** |
| `release_malformed_logcat.txt` | 2603 | 9 | **0** |
| `release_field_logcat.txt` | 2603 | 14 | **0** |

Each individual literal count was zero in each log. `release_assertions.grep.txt` contains the per-pattern grep evidence; `release_forbidden_matches.txt` is the raw match output and is empty (zero bytes). No third-party or other line was excluded from these assertions.

Additional release checks:

- `release_malformed_ui.xml` contains exactly the generic error choices `Could not open the document`, `The file is not a readable PDF. It may be damaged.`, and `OK`.
- The malformed canary retained PID 2603, the same live app process as the valid and field exercises.
- `release_crash_matches.txt` is empty: no `FATAL EXCEPTION`, `AndroidRuntime`, `Force finishing`, or app `Process:` death marker in any release PID log.

Debug control assertions:

| Assertion | Result |
|---|---:|
| `FR15TileRender` present | **12** |
| `FR15TileAudit` present | **1** |
| `Alice-contract`, `secretField`, `attackerControlledParserToken`, `content://`, `file://` | **0 each** |

Raw debug evidence is in `debug_required_diagnostics.grep.txt`, `debug_assertions.grep.txt`, and the empty `debug_forbidden_matches.txt`.

## 5. Screenshots and UI dumps

| Case | UI dump | Screenshot | Screenshot SHA-256 |
|---|---|---|---|
| Valid | `release_valid_ui.xml` | `release_valid.png` (1236×2748 PNG) | `6dc921f4a92dd6240f2514b8c1ba9037f5fc2f865d0df378c2664c93bd162be2` |
| Malformed | `release_malformed_ui.xml` | `release_malformed.png` (1236×2748 PNG) | `0e799e96f91457e47372809c8a9b397b08f5a88555423e1112c6b16cab22927b` |
| Field post-tap | `release_field_ui.xml` | Not requested | — |

The guest `screencap` path failed once with the emulator graphics error preserved in `release_valid_screencap_error.txt`:

```text
Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma
Aborted
```

The emulator-console screenshot command succeeded; the valid PNG above is the resulting usable capture, not the error text. The malformed capture used the same working method.

## 6. Third-party and residual observations

- All **46** third-party PDF parser/renderer diagnostic lines (`PdfBox-Android` and `pdf_document_jni`) are retained with their exact text in `third_party_observations.txt`. None contained a forbidden literal, and none was hidden or excluded. Examples include `trying to generate appearance streams for fields as NeedAppearances is true()`, `AcroForm content has already been retrieved with fixes applied - original content changed because of that`, and `Creating FPDF_DOCUMENT from fd: 94`.
- Android delivered the malformed intent to the already-running top-most activity and printed `Warning: Activity not started, intent has been delivered to currently running top-most instance.` The generic error dialog nevertheless appeared, proving the malformed input reached the app path.
- No editable AcroForm field was exposed through the UI hierarchy. This is reported as **not triggered**, not as an input failure; only the mapped-coordinate tap and log capture were exercised.
- The graphics `screencap` failure above was a host/emulator capture-path issue and did not affect logcat collection; both requested screenshots were recovered through the emulator console.

## Machine-readable summary

`release_summary.json` records attempt/device metadata, APK and fixture hashes, PIDs, per-literal counts, UI/error checks, debug diagnostic counts, artifact hashes, third-party handling, and final release reinstall status. `build_summary.py` regenerates it from the retained evidence.
