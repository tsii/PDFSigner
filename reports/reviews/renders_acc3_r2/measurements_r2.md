# ACC3-R2 (repair round 3/3) — on-device measurements

Environment: private AVD `acc3_a37`, emulator-5582, 1236×2748 @480 (412×916 dp @3x, 3 px/dp),
`adb root`, `debug.sf.luma_sampling 0`, lossless console screenshots, ≥20 s settle after every
process restart. APK: clean gate build `--rerun-tasks` (133/133), sha256
`bbf8beadb7eebad3d4cbcabe7ecb7e39330b4748bca2a0ae03885cc32d24f5c9`, installed and verified on the
device. Original `form.pdf` on the device: sha256 `64b1b1c296a6c2b6ebbd26560be2206ba39b994c5e6e924244e9a3acfe2a4656`
— **re-verified UNCHANGED after every commit round** (R1: the values are overlay-only; the WIP view
never modifies the file; `session.pss` `16d49d53…` carries full_name=`Apt_5_Jane Doe`, country=`France`,
colour=`blue`, subscribe=checked, re-read after the cold restore).

Theme roles used for detection: light primaryContainer (234,221,255) / primary (103,80,164);
dark primaryContainer (79,55,139) / primary (208,188,255) (ThemeTokensTest).

## R1 — committed text/dropdown values VISIBLE on the page (both field types, both themes)

Widget geometry is identical in every judged state (fit zoom, page window 37.0–374.7 dp):

| element | light fresh open | light after Done | light cold restore | dark cold restore |
|---|---|---|---|---|
| full_name value box (fill) | 152.3–193.7 × 210.3–218.7 | same | same | same |
| full_name box 2 dp primary stroke | 150.3–195.7 × 208.3–220.7 | same | same | same |
| country value box (fill) | 152.3–193.7 × 302.0–310.3 | same | same | same |
| country box 2 dp stroke | 150.3–195.7 × 300.0–312.3 | same | same | same |
| value ink px inside the boxes | visible (initials) | 363 / 327 | 363 / 327 | 434 / 445 |

- The committed `Apt_5_Jane Doe` (typed in S05, Done) and `France` (dropdown cycled, Done) render
  INSIDE the boxes in the masters' filled-field idiom (primaryContainer fill + 2 dp primary stroke,
  4 dp corner radius) — a72d574 showed 0 primaryContainer px on the page (values invisible).
- 81ac4b0-parity check: the box style is the master's (ACC #4 measured the master's box
  71–249 × 301–335 dp + 2 dp stroke); at the render's fit zoom the real widget rect is
  41.4 × 8.4 dp, so the 14 sp value text draws clipped to the widget rect — the same accepted
  geometry the 81ac4b0 overlay had (bare text), now in the master's box style.
- The stale baked appearance ("Jane Doe"/"Germany") is COVERED by the opaque box fill — no
  visible double-draw; the tiles themselves are unchanged (file untouched, sha above).

## R2 — checkbox mark + radio disc ON the widgets at fresh open AND cold restore

ACC #4 FAIL reference (a72d574): overlay bbox (102.7, 197.3, 127.7, 224.7) ← displaced (−47.6, −41.0)
from the widgets at (150.3, 238.3, 178.7, 270.7).

| state | mark+disc bbox (dp) | verdict |
|---|---|---|
| light fresh open (cold ACTION_VIEW) | 150.3–178.3 × 238.3–270.3 | **on the widget** ✓ |
| light cold restore #1 (system_server crash killed the app; WIP rehydrated) | 150.3–178.3 × 238.3–270.3 | **on the widget** ✓ |
| light cold restore #2 (am force-stop, relaunch, committed values) | 150.3–178.3 × 238.3–270.3 | **on the widget** ✓ |
| dark cold restore (config switch + force-stop, relaunch) | 150.3–178.3 × 238.3–270.3 | **on the widget** ✓ (primary 4342 px) |

Root-cause fix verified: the offsets/sizes are now DERIVED in `DocumentStateOverlay` (reads
`surfaceFrame`) and passed as VALUES (plus a pre-fit guard: `viewportW/H <= 0 → no overlay`), so the
children re-position on the fit's `surfaceFrame++` instead of freezing pre-fit offsets.

## R3 — EditorSlot inter-group gap = the master's (~23 dp / 14 dp after a dropdown)

Master S05 light (sheet 430.0–775.7, height 345.7 dp) vs render (IME-open state):

| row (ink bottom → next ink top) | master | a72d574 | ACC3-R2 render | verdict |
|---|---|---|---|---|
| field row → "Country" caption | 24.6 dp | ≈24 (unflagged) | 25.3 dp | ✓ |
| "Germany" row → "Delivery preference" | **16.3 dp** | 24.3 dp (FAIL) | **16.3 dp** | **FIXED** ✓ |
| caption → radio row | 8.3 dp | — | 11.4 dp (ink-metric noise; radio tops align at 679/680.4) | ✓ |
| Done gap above | 9.0 dp | — | 9.0 dp | ✓ |
| sheet content height | 345.7 dp | 353.3 / 355.3 (FAIL) | 344.7 (light) / 347.0 (dark) | **FIXED** ✓ |
| sheet top normalised to a 140 dp IME | 430.3 | 422.7 / 420.7 (FAIL ×2) | **431.3 (light) / 429.0 (dark)** | **FIXED** ✓ (±1.3 dp) |

(IME visible: 346.0 dp light / 343.7 dp dark below the sheet; `mInputShown=true`.)

## R4 — in-sheet taps do NOT dismiss; outside taps DO

| probe | a72d574 | ACC3-R2 (light) | ACC3-R2 (dark) |
|---|---|---|---|
| dead-area tap INSIDE the sheet, 12 dp below the dropdown (206,450) dp = (618,1350) px | dismissed (=Done) | sheet stays open at 225.3 dp top (ime-lifted) ✓ | sheet stays open ✓ |
| tap OUTSIDE on the scrim above the sheet (206,150) dp = (618,450) px | dismisses | dismisses → S02 (byte-parity with the S02 render, 604/403 px status-clock diff only) ✓ | dismisses ✓ |

S04/S06 (no dismiss-on-scrim) untouched by the change. Touch routing: the sheet Column is now
hit-testable (`pointerInput` + `detectTapGestures`), so dead-area taps land on the sheet and never
reach the sibling full-viewport scrim clickable; controls still win hit-testing above it.

## Batteries (offline, on the final tree)

`:app` 170/170 · `:ui` 10/10 (new `s05FieldGroupGaps_matchTheMaster` witness) · `:session` 33/33 —
green. `:app:assembleDebug --rerun-tasks` BUILD SUCCESSFUL, APK sha256 `bbf8bead…` (2 heavy Gradle runs).

## Environment incidents (documented, not app defects)

1. `TaskSnapshotPer` SIGABRT (`!rcEnc->featureInfo()->hasReadColorBufferDma`) — the known API-37
   image defect (SESSION_LOG 23:12); triggered by an `am start android.settings.SETTINGS` activity
   switch at 10:46:31; system_server recovered (pid 2972); affected captures superseded and redone.
   Bonus: the crash killed the app process → captured as cold-restore witness #1 (above).
2. `-wipe-data` reset `show_ime_with_hard_keyboard` to 0 (emulator hardware keyboard suppresses the
   soft IME) — restored to 1, matching the ACC #3/#4 environment; the IME then shows and lifts the
   sheet correctly.
3. Crash buffer at teardown: 0 app FATAL EXCEPTION; the only crash entries are the system_server
   TaskSnapshotPer aborts.
