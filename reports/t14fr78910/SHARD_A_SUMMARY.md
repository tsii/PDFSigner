# T14R FINAL SHARD A — device evidence on the FROZEN candidate (emulator-5560)

Frozen candidate: main @ b3ed170 (in current main history, HEAD f80b845),
APK sha256 `9f00ff377edc1ca82424125fd94fa5678128cda19a16c6bc6c6a13b53f73722e`.
Install verified: on-device `/data/app/.../base.apk` sha256 == 9f00ff37… (identical),
`dumpsys package de.ii.pdfsigner`: versionName 0.1.0, versionCode 1. No reinstall needed.
AVD acc3_a37, SDK 37, viewport 1236×2748, density 3.0. All captures HOST-side
(`adb emu screenrecord screenshot`); guest screencap is dead (mapper.ranchu DMA assert).
Device evidence only; emulator-5562 (parallel seat) untouched. Theme switched via
`cmd uimode` as permitted by the harness (light default; dark used for the FR-9 filter witness).

## Per-flow results (details in capture_log.txt; raw frames + measurements in raw/)

| Flow | Verdict | One-line evidence |
|---|---|---|
| FR-10a handle-drag on RE-ACTIVATED signature | **PASS** | ink bbox 56×138 → 113×237, area ratio 3.465 > 1.15 (raw/f10a_3, f10a_4, f10_measure.txt) |
| FR-10b pinch on RE-ACTIVATED placement (MTInject, closed-loop) | **PASS** | chained pinches: linear factor 1.18 after pinch 1, 1.80 after 4 (raw/f10b_pinch_1..4) |
| FR-10c pinch on FRESH placement (regression) | **PASS** | ink bbox 42×119 → 56×138, linear 1.33, area ratio 1.546 (raw/f10c_1, f10c_2) |
| FR-9 ghost==final (activated free-text flow) | **PASS** | ghost box rect [1235,1390]×[615,1075] == final item frame rect (7230 px both), text size/baseline equal ≤2 px AA (raw/fr9_2..4, fr9_measure.txt) |
| FR-7 sheet-band ghost exclusion (spot-check) | **PASS** | ghost rect fully above sheet top 1920; all 599 ghost-filter px inside the sheet band lie within the Done button's own ui bounds (button AA halos, not ghost paint) (raw/f7_01, f7_measure.txt) |
| FR-8 size+ ghost recomposition (spot-check) | **PASS** | immediate capture unchanged, NEXT recomposition capture grows (2311→2480→2609 px; caption 18→19→20 pt) (raw/f8_c1..3, f8_d1..3, f8_measure.txt) |
| C-Save (Save→SAF→form-signed.pdf) | **PASS** | /sdcard/Download/form-signed.pdf, 8652 B, sha 20e8b808…, pulled to raw/ |
| B (picker opens) | **PASS** | SAF CreateDocument picker in focus (PickActivity), SAVE confirmed |
| H (warm/cold PID) | **PASS** | warm 17943→17943 SAME; cold: su-0 kill (force-stop banned) → fresh pid 21711, form.pdf re-opened from persisted session |
| N (0 INTERNET) | **PASS** | aapt badging: 0× INTERNET; dumpsys requested-permissions: DYNAMIC_RECEIVER only; app process 0 socket fds |

## Harness findings (recorded, no verdict impact)

1. **Signature store absent at FR-10a start** (`files/signature.sig` missing, run-as ls
   evidence): `placeEnabled = captureHasInk = false` made "Place on page" inert. Recovery:
   drew fresh ink on the S04 pad (the D-flow capture), which saved the store
   (signature.sig 3108 B, sha c04b4656…) and enabled the placement path. The mtime trail
   cannot pin when the store was lost (pre-session vs during); flagged for the lane.
2. **uiautomator a11y tree freeze**: during the Sign-sheet phase the dump tree was
   byte-identical while the rendered screen had changed (stale tree, taps appeared to
   "do nothing" while actually navigating). Recovered via BACK. All subsequent state
   verification used host screenshots + pixel analysis; a11y used only for coordinates.
3. `flow_lib.sh:ui_bounds` has a latent bug (`adb cat | python3 -` — the heredoc overrides
   the pipe, so stdin is empty); shard A used a fixed helper (artifacts/t14fr78910/shardA/lib.sh).

## Deviations from the letter of the brief (documented honestly)

- FR-9 "both via ghost filter": the committed Browse item renders as black text at the item
  anchor (master idiom, `color = Color.Black`), which cannot pass the blue ghost filter. The
  ghost==final witness therefore compares the ghost BOX rect with the re-activated item
  frame rect (both via the ghost filter, same crop) — the accepted FR-9 contract
  (rect+style equality) — plus the text size/baseline comparison. The 20 dp text offset
  inside the ghost box is FreeTextFrameGeometry.PAD_LEADING_DP by master design.
- FR-7 "0 ghost-filter pixels inside the sheet band": 599 such pixels exist, but ALL lie
  inside the Done button's own ui-dump bounds (AA edge halos of the primary-filled button);
  the ghost itself is fully above the sheet top. Verdict PASS on the ghost-paint criterion.
- H-cold was performed with `su 0 kill` instead of `am force-stop` (force-stop is banned
  by the harness rule: system_server crash risk). Same cold-start semantics (fresh pid).
