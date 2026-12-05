# R3 store screenshot capture — mechanical evidence

**Attempt:** `R3-STORE-CAPTURE-20261205T180726Z-1407208`  
**Started:** 2026-12-05 18:07:26 UTC  
**Final fresh capture session:** 2026-12-05 18:22:32–18:25:08 UTC, PID 3950  
**Device:** `emulator-5560` only, native `wm size` 1236×2748, `wm density` 480  
**Release:** signed `app-release-canary.apk`, version 0.1.0 (versionCode 1, targetSdk 37)  
**APK SHA-256 (local and installed):** `e8c40d6107c98a21354f2fd5c0bdd47458aa4f17aa978682c6d9d00383e6aa74`

**No design acceptance is claimed.** This is capture and mechanical self-check evidence only. A fresh GLM 5.4 board must perform any later visual/design acceptance.

## Delivered store PNGs

All four final files are direct Pillow `Image.Resampling.LANCZOS` resizes of the corresponding raw emulator capture. No compositing, captions, replacement page pixels, synthetic ink, or pixel edits were used. Raw status and navigation bars remain in every frame. PNGs have no EXIF entries and no `eXIf` chunk.

| Final | Raw source | Final SHA-256 | Re-resize MAD |
|---|---|---|---|
| `reports/r3_shots/final/1.png` | `reports/r3_shots/src/1_form.png` | `afc28bba555189a8c464136d573a87e2a98ce52177920cc681e38663803f2604` | **0.0** |
| `reports/r3_shots/final/2.png` | `reports/r3_shots/src/2_pen.png` | `07f77c4658c75c63300ec6ad865b3525d3723078db0cd92257b8464fc1653537` | **0.0** |
| `reports/r3_shots/final/3.png` | `reports/r3_shots/src/3_signed_light.png` | `2c2ff1986394a4b1e53c7668da21040dd87510489d888458841256920c8cd06f` | **0.0** |
| `reports/r3_shots/final/4.png` | `reports/r3_shots/src/4_signed_dark.png` | `b1518ef7768ee8d1f119956f073a075f39d9e89b32c5b4eeb09d73e6da89c011` | **0.0** |

Each raw is 1236×2748 and each final is 864×1920. Full hashes, modes, dimensions and PNG chunk lists are in `reports/r3_shots/verify.json` and `reports/r3_shots/SHA256SUMS`.

## Session and commands

Environment:

```sh
export ANDROID_HOME=/opt/android-sdk
export PATH=/opt/android-sdk/platform-tools:/opt/android-sdk/emulator:$PATH
export ANDROID_SERIAL=emulator-5560
```

Principal commands (the complete evidence trail is under `reports/r3_shots/session/`, `ui/`, `checks/` and `export/`):

```sh
python3 tools/r3/make_r3_form.py
adb -s emulator-5560 shell wm size                 # 1236x2748
adb -s emulator-5560 shell wm density             # 480
adb -s emulator-5560 push reports/r3_shots/form/R3-sample-form.pdf \
  /sdcard/Download/R3-sample-form.pdf
adb -s emulator-5560 shell chmod 644 /sdcard/Download/R3-sample-form.pdf

# Real-status-bar stabilization, before the final fresh session:
adb -s emulator-5560 shell cmd statusbar send-disable-flag notification-icons
adb -s emulator-5560 shell pm clear de.ii.pdfsigner
adb -s emulator-5560 shell settings put global window_animation_scale 0
adb -s emulator-5560 shell settings put global transition_animation_scale 0
adb -s emulator-5560 shell settings put global animator_duration_scale 0
adb -s emulator-5560 shell am start -W -n de.ii.pdfsigner/.MainActivity
# Open PDF -> Android SAF Downloads -> R3-sample-form.pdf; no VIEW intent.

# Before every raw capture (epoch 1796472000 = 2026-12-05 12:00:00 UTC):
adb -s emulator-5560 shell settings put global auto_time 0
adb -s emulator-5560 shell 'su 0 date -u -s @1796472000'
adb -s emulator-5560 shell 'su 0 am broadcast -a android.intent.action.TIME_SET'
adb -s emulator-5560 emu screenrecord screenshot \
  /home/dev/PDFSigner/reports/r3_shots/src/<shot>.png

# Real form edit: tap AccountHolder, app editor input `Alex Example`, Done.
# Real signature: three curved DOWN/MOVE.../UP touch gestures:
python3 tools/r3/draw_r3_signature.py
# Place on page -> Done; export after shot 3:
# More options -> Export / Share… -> Save -> SAF SAVE.

adb -s emulator-5560 shell cmd uimode night yes
# wait for recreation, verify page/zoom, reset clock, capture shot 4.
python3 tools/r3/finalize_r3_shots.py
```

After capture, `cmd uimode night no`, `auto_time=1`, all three animation scales `1`, and `cmd statusbar send-disable-flag none` were restored. No app, UI, PDFBox, or other product source was modified. No `am force-stop` was used. The only `pm clear` calls were the expressly allowed fresh-session resets. Touch targets were resolved from UIAutomator dumps; navigation and capture logs retain the coordinates and UTC timestamps.

### Final session timeline

| UTC | Event |
|---|---|
| 18:22:32 | Notification icons disabled; final fresh session started |
| 18:22:36 | `MainActivity` cold-launched, PID 3950 |
| 18:22:53–55 | Shot 1: SAF-opened form, 100%, Page 1 of 1 |
| 18:23:00 | `Alex Example` entered through the app field editor; Done |
| 18:23:19 | Three real curved signature strokes injected |
| 18:23:27–29 | Shot 2: capture surface with multi-stroke ink, before Place on page |
| 18:23:36 | Place on page; auto-placement measured; Done |
| 18:23:46–49 | Shot 3: signed page, 100%, Page 1 of 1 |
| 18:23:54 onward | Real export/save to `/sdcard/Download/R3-sample-signed.pdf` |
| 18:24:36 | Dark mode enabled; six-second recreation/settle wait |
| 18:24:55–57 | Shot 4: dark signed page, 100%, Page 1 of 1 |
| 18:25:06–08 | Light mode, auto time, animation scales and status-bar flag restored |

## Fictional form and font provenance

`tools/r3/make_r3_form.py` creates an original one-page 595×842 pt form using Cairo and pypdf. It contains no real institution, person, address, account, or lorem ipsum. Visible text includes `SAMPLE / FICTIONAL`, `Example Mutual Aid Society`, invalid IBAN `DE00 0000 0000 0000 0000 00`, invalid BIC `DEMO-BIC-INVALID`, and form reference `DEMO-0001`.

Real AcroForm widgets, all editable (`Ff=0`), are:

| Field | Type | PDF Rect (y-up) | Initial state |
|---|---|---|---|
| `AccountHolder` | `/Tx` | `[50,484,300,520]` | empty |
| `IBAN` | `/Tx` | `[50,406,545,442]` | empty |
| `Reference` | `/Tx` | `[50,328,300,364]` | empty |
| `CustomerSignature` | `/Sig` | `[170,122,425,192]` | unsigned |

The `/Sig` Rect bottom is the visible Signature line at PDF y=122. The production FR-17 auto anchor is `(297.5,140.333)`; the line and field geometry were designed around that real bottom-third auto-placement. `Place on page` was used without manual drag or rescale. This report does not claim that the app reads the `/Sig` Rect for FR-17 placement.

DejaVu Sans regular/bold is used for the printed form, and embedded DejaVu Sans is the AcroForm `/DA` font. Font licence: Bitstream Vera-derived permissive licence, DejaVu changes public domain; full licence copy is `reports/r3_shots/form/DejaVu-Fonts-LICENSE.txt` (upstream https://dejavu-fonts.github.io/). Font SHA-256 values are in `form_layout.json`.

Form SHA-256: `a19f992db9940d2bb3ecd413c9ebf85d2f67b1106ce95fa19064b1430c8ab808` (mode 0644 on host; pushed to Downloads and device SHA verified).

**Graphics-state/custody note.** The first preserved set used Cairo's original unwrapped stream. Its visible form is pixel-identical (MAD 0.0) to the final form, but Cairo's outer top-down CTM affected appended signature export. The generator now wraps the complete original stream in `q/Q`, leaving the visible form unchanged while restoring standard y-up user space for appended PDF content. The final set was freshly captured and exported from this corrected fixture. `form_validation.json` records `q/Q` isolation, fields, mode, and the 0.0 visible-render MAD. Earlier raw/final/export evidence is retained under `reports/r3_shots/checks/initial_full_set/` and is not reused in the final four.

## Per-shot SS-1…SS-5 / PC-7 self-check

| Shot | SS-1 exact resize | SS-2 fictional form | SS-3 story | SS-4 consistency | SS-5 / PC-7 real operations |
|---|---|---|---|---|---|
| `1.png` | **PASS** 1236×2748→864×1920, MAD 0.0, no EXIF | **PASS** SAMPLE/FICTIONAL, invalid IBAN/BIC, no real data/lorem | **PASS** SAF-opened form, all field areas visible | 100% and Page 1 of 1 in XML; bars retained; clock origin stable | **PASS** real in-app SAF open of the real AcroForm |
| `2.png` | **PASS**, MAD 0.0 | **PASS** same session/form | **PASS** Pen-active signature canvas; `Alex Example` really filled; three curved strokes in progress; Place on page enabled; captured before placement | Same page/scale by edge registration; S04 has no zoom readout; bars retained; clock glyph position stable | **PASS** `input motionevent` DOWN/MOVE…/UP, 25 points per curved stroke; no bitmap/static signature art |
| `3.png` | **PASS**, MAD 0.0 | **PASS** | **PASS** after Place on page + Done; signature ink sits immediately above the visible line | 100% / Page 1 of 1; raw clock crop vs shot 1 MAD **0.0**; bars retained | **PASS** real placement; subsequent real SAF export completed |
| `4.png` | **PASS**, MAD 0.0 | **PASS** | **PASS** dark-mode signed page after recreation | 100% / Page 1 of 1; page registration identical; bars retained; same time text and clock origin | **PASS** real `cmd uimode night yes` recreation, same signed session |

The optional export/share **store shot is omitted** as permitted. Export UI and file evidence are nevertheless retained in `reports/r3_shots/export/` and `ui/export_*.xml`.

### Signature evidence

- `session/signature_strokes.json` records all three cubic-Bezier point sequences and every absolute motion-event coordinate.
- Shot 2 canvas blue-ink measurement: 33,609 pixels in `[72,1094][1164,1634]`, ink bbox relative to canvas `[110,167,998,379]`.
- Shot 3 exact ink colour `#1D4ED8`: 3,269 pixels, bbox `[479,1688,755,1754]`; the same bbox/count is present in shot 4.
- Auto-placement evidence (`checks/auto_placement_ink.json`): exact ink bbox `[498,1688,752,1754]` before Done, visible line y=1759.66, bottom gap 5.66 px. No drag/rescale adjustment was needed.

### Export evidence

- Route: More options → Export / Share… → Save → SAF `SAVE`.
- Device and local SHA-256: `58a9d9163cdbec59641193a258d020209de8e1301eff4a6ca0c67de8671c2318`.
- Local file: `reports/r3_shots/export/R3-sample-signed.pdf`.
- Flattened export has zero remaining AcroForm fields/annotations; extracted text includes `Alex Example`.
- At 150 dpi, exported signature ink is at `[481,1429,757,1494]`, immediately above the expected line y=1500, confirming the corrected y-up graphics state.

## Clock, zoom and page-position checks

### Clock stabilization and residual raw difference

The first preserved set exposed a 36 px status-clock translation after shot 1. For the final set, notification icons were disabled **before** the fresh session and kept disabled through all four shots. Time was reset and `TIME_SET` broadcast before every capture. This stabilized every clock glyph at origin `[51,20]`; all four OCR reads are `12:00`.

| Comparison | Fixed 180×72 raw crop MAD | Registered 100×30 normalized glyph-mask XOR |
|---|---:|---:|
| 1 vs 2 | 58.759799 (S04 scrim) | **0** |
| 1 vs 3 | **0.0** | **0** |
| 2 vs 3 | 58.759799 (S04 scrim) | **0** |
| 1 vs 4 | 174.588658 (dark theme) | 12 |
| 2 vs 4 | 117.044599 (scrim + dark) | 12 |
| 3 vs 4 | 174.588658 (dark theme) | 12 |

**Honest residual gap:** raw clock rectangles are not pixel-identical across all four states because S04's scrim changes the background and dark mode changes foreground/background colours. The registered light-shot glyph masks are pixel-identical; the dark normalized mask differs by 12 pixels. No raw or cross-theme pixel identity is claimed, and no pixels were edited to force it. Raw crops, tight glyph crops, OCR, MAD and XOR evidence are retained in `checks/` and `verify.json`.

### Zoom and page position

The static printed page header was registered with Sobel-edge normalized cross-correlation over integer shifts −5…+5 px:

| Shot | Best shift | Edge NCC |
|---|---:|---:|
| 1 | (0,0) | 1.0 |
| 2 | (0,0) | 0.9999857728 |
| 3 | (0,0) | 1.0 |
| 4 | (0,0) | 1.0 |

Shots 1, 3 and 4 also expose `100%` and `Page 1 of 1` in UIAutomator XML. Shot 2's S04 mode has no zoom readout; its identical edge geometry to shot 1 is the mechanical no-zoom/no-scroll check. Static header raw MAD is 0.0 for 1↔3, 1↔4 and 3↔4. No scroll or zoom gesture was issued between shots.

## Honest gaps / limits

1. Strict raw clock-crop pixel identity across all four states is **not met**; only the stabilized position, time text, light registered glyph masks, and shot 1↔3 raw crop identity are established. Details above.
2. Shot 2 has no visible zoom percentage; geometry registration is used instead of inventing a readout.
3. The optional export/share store image is omitted; only export UI/file evidence is provided.
4. No visual/design acceptance, “human-looking” judgement, or fresh-board verdict is claimed by this capture seat.

## Primary evidence index

- `reports/r3_shots/verify.json` — dimensions, hashes, resize MAD, clock/zoom/page checks, session/form/signature/export evidence.
- `reports/r3_shots/SHA256SUMS` — custody hashes for sources, finals, form, export, scripts and evidence.
- `reports/r3_shots/form/` — final form, layout, validation, rendered form, licence, generation output.
- `reports/r3_shots/src/` and `final/` — final raw captures and exact LANCZOS PNGs.
- `reports/r3_shots/session/`, `ui/`, `checks/` — timestamps, UIAutomator targets, clock/ink/registration checks, preserved earlier evidence.
- `reports/r3_shots/export/` — export dialog/SAF/after-save evidence, saved signed PDF, render and ink inspection.
- `tools/r3/` — form generator, capture helpers, UI inspector, motion-event signature driver, finalizer/verifier.
