# R3 final store capture — release / merged main

**Attempt:** `C1R3-20261205T231254Z-1819909`  
**Fresh session:** 2026-12-05 23:47:33 UTC, `emulator-5560` only, native 1236×2748 at density 480, app PID 11563.  
**Release:** `reports/final_validation/app-release-final.apk`, local and installed SHA-256 `2da81c85bc0a43557c4dbda7c82324aab6e15cf3cee697b6a71e654a9097163b`.  
**Fixture:** existing fictional `reports/r3_shots/form/R3-sample-form.pdf`, SHA-256 `a19f992db9940d2bb3ecd413c9ebf85d2f67b1106ce95fa19064b1430c8ab808`, pushed to `/sdcard/Download/R3-sample-form.pdf` mode 644.  
**No visual/design board acceptance is claimed.** This is real-operation capture and mechanical verification evidence only. `reports/r3_shots/` was not modified.

## Delivered PNGs

Each final PNG is a direct Pillow `Image.Resampling.LANCZOS` resize of its raw console capture, 1236×2748 → **864×1920**. There is no compositing, captions, replacement pixels or synthetic ink. Status/navigation bars are retained. `verify.json` records RGBA modes, PNG chunks, zero EXIF entries, no `eXIf` chunk, and re-resize MAD **0.0** for every file.

| Shot | Raw source and SHA-256 | Final and SHA-256 | Re-resize MAD |
|---|---|---|---:|
| 1 — SAF-opened fictional form | `src/1_form.png` `e522e0e6cacc375ef603e2165f7c90b6381cb30c0c7ae0acd25a49abb5c28b81` | `final/1.png` **`dcfc9161fdfcceba4f2d1c84d3034123282b6d9daa8126ac506be9ce8916b33c`** | 0.0 |
| 2 — signature in progress, before Place on page | `src/2_pen.png` `9245afc2610c24b2ef608b33e00ae675791f78679d3069c8d48c8d99a01f23ad` | `final/2.png` **`286d0ed50d694c924596410562ec99ff79655e7a0fe1700f469b3cc19f002d94`** | 0.0 |
| 3 — signed light | `src/3_signed_light.png` `b87606db859ccb5e4d07e1b5eb8d3b48cef87005ca0f3d6eb31acda5fe4b0ace` | `final/3.png` **`480aab2a3b4e94b16131800e910e27af0321b3e8489bf891abf26a761ccd2e07`** | 0.0 |
| 4 — signed dark after recreation | `src/4_signed_dark.png` `7d7dbc20bb302efe842696d129c16380524465979a26a65d6e44c4012691ba72` | `final/4.png` **`02797f937c758f10a1600a002c38d6f890593168ebf8fbaafae41c4d4d7aaa0f`** | 0.0 |

## Real session and operations

- `pm clear` result `Success`; `MainActivity` cold launch had no VIEW intent. Notification icons were disabled with `cmd statusbar send-disable-flag notification-icons`; animation scales were 0/0/0. The form was opened through **in-app Open PDF → Android SAF Downloads → R3-sample-form.pdf**.
- AccountHolder was tapped at the mapped form-widget centre `(363,971)`; the app editor received real `input text` for `Alex Example`, and editor Done `(936,2527)` was tapped. `ui/account_editor_typed.xml`, `ui/account_filled.xml` and `checks/account_filled.png` retain this evidence.
- Sign was opened at `(1006,2508)`. `draw_r3_signature.py` is the requested copy with `OUT=reports/final_validation/r3/session`; it sent three real cubic-Bezier `DOWN/MOVE…/UP` motion-event strokes. `session/signature_strokes.json` records all coordinates. Shot 2 was captured while Place on page was enabled but **before it was tapped**.
- Place on page `(900,1832)` and placement Done `(995,2334)` were real taps without drag/rescale. Shot 3 followed. More options `(1140,156)` → Export / Share… `(1016,468)` → Save `(618,1553)` → SAF filename `R3-sample-signed-final.pdf` → SAVE `(1062,2532)` produced a real flattened PDF.
- After export returned to the export dialog, Back restored the signed document (`ui/pre_dark.xml`). `cmd uimode night yes` was followed by a six-second recreation/settle wait; shot 4 retained the same signed page at 100%, Page 1 of 1.
- After shot 4: `cmd uimode night no`, `auto_time=1`, all animation scales 1, and `cmd statusbar send-disable-flag none`. `session/restored_settings.txt` records the restored values.

Principal UTC evidence: fresh session 23:47:33; shot 1 23:48:45; strokes and shot 2 23:49:46–48; shot 3 23:50:11; export UI 23:50:26–23:51:12; dark enable/recreation 23:51:33–39; shot 4 23:51:41; settings restored 23:51:50. Full commands and clock transitions are in `session/` and `ui/`.

## Clock verification

Before every raw shot: `settings put global auto_time 0`, `su 0 date -u -s @1796472000`, and the `TIME_SET` broadcast. Thus the status bar was set to 2026-12-05 12:00:00 UTC; the two-second settle made the device clock read 12:00:02 after each command, while the displayed glyph remained `12:00`.

| Check | Result |
|---|---|
| Fixed 180×72 crop OCR | **12:00** for all four (`verify.json`; cropped evidence in `checks/clock_*.png`) |
| Glyph origin in fixed crop | **[51,20]** for all four; tight glyph 100×30 |
| Fixed raw crop MAD | 1↔2 **58.759799** (S04 scrim); 1↔3 **0.0**; 1↔4 **174.588657** (dark theme); 3↔4 **174.588657** |
| Registered normalized glyph-mask XOR | **0** for all light pairs; **12** for pairs involving shot 4 |

The residual raw-crop differences are the scrim/dark colour changes, not clock movement. The old evidence's honest cross-theme limit also applies: raw clock rectangles are not pixel-identical across all themes/states; no cross-theme raw identity is claimed. The light registered glyph masks are identical and every origin/time read is stable.

## Zoom and page registration

Shots 1, 3 and 4 expose `100%` and `Page 1 of 1` in UIAutomator XML. Shot 2 has no zoom readout in S04; its page geometry is checked by registration. Sobel-edge normalized cross-correlation of the static printed header over x=40–1196,y=264–850, integer shifts −5…+5 px, gives:

| Shot | Best shift | Edge NCC | Zero-shift NCC |
|---|---:|---:|---:|
| 1 | (0,0) | 1.0 | 1.0 |
| 2 | (0,0) | 0.9999866614 | 0.9999866614 |
| 3 | (0,0) | 1.0 | 1.0 |
| 4 | (0,0) | 1.0 | 1.0 |

Thus there is no detected scroll or scale change. The raw static-header 1↔4 MAD is 0.967413 because the crop includes the merged C1 night page outline at y=264 (light `#CAC4D0`, night `#49454F`), not because the page moved. The 1↔3 raw static-header MAD is 0.0. Full values are in `verify.json`.

## Signature and export checks

- Shot 2 exact blue `#1D4ED8` census in canvas `[72,1094][1164,1634]`: **32,723 pixels**, bbox relative to canvas **[111,167,997,379]** (`checks/shot2_ink_pixels.json`).
- Auto-placement evidence (`checks/auto_placement_ink.json`): exact ink bbox **[498,1688,752,1754]**, placement frame **[450,1659,784,1783]**, visible signature line y=1759.6639, bottom gap **5.6639 px**. No drag/rescale adjustment was made.
- Shots 3 and 4 each contain **3,288** exact signature-blue pixels with bbox **[479,1688,755,1754]**; the same signed session survived dark recreation.
- Export: `export/R3-sample-signed-final.pdf`, device and local SHA-256 **`8c7ba4dbbdade82f06fd1855bf4548a3cecdb320b8e5a75d7a86e3e8583d4f47`**. pypdf inspection: one page, zero remaining fields, zero page-0 annotations, extracted text includes `Alex Example` (`export/export_pdf_inspection.json`).
- At 150 dpi the exported signature ink is **2,972 pixels**, bbox **[481,1429,757,1494]**, immediately above expected line y=1500 (`export/export_render_ink.json`). Export dialog, SAF, filename, after-save UI and screenshots are retained under `ui/` and `export/`.

## Limits

Emulator evidence only; no real-device or board verdict is claimed. Shot 2 has no zoom readout, so registration is used instead of inventing one. The cross-theme raw clock/header residuals are disclosed above and in `verify.json`. The optional export/share store image is omitted; real export UI and file evidence are included.
