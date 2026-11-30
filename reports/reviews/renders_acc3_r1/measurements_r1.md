# ACC3-R1 repair measurements (implementation seat self-witness) — 2026-11-30, private AVD `acc3_a37`
Renders: lossless console captures (`adb emu screenrecord screenshot`), 1236x2748 = 412x916 dp @3 px/dp,
`adb root; setprop debug.sf.luma_sampling 0`, ANDROID_SERIAL=emulator-5582, APK sha256
`6f99d53f053cfcfba758132378ffb1af4739b3e4c8f4114495300787f8c71621` (= the final witness build).
Masters: `masters/` (byte-identical copies of the ACC #3 evidence set, sha `7917a1a5…` — not re-rendered).
Method: masks/bbox like measure_acc3.py; every line: expected (master or review target) vs render.

## F4 (S04, P1) — capture-box dotted primary border
light: master 15,194 perimeter px / acc3 render **0** / **r1 render 10,543** primary px in the box region (PASS — visible)
dark:  master  7,379 px / acc3 render **0** / **r1 render 10,535** px (PASS)
Layering choice (documented in SignatureCaptureBox KDoc): fill stays a background modifier, the border is drawn
IN FRONT via `drawWithContent` — the production capture surface is an opaque AndroidView that covers anything
behind content.

## F5 (S04, P2) — capture-box fill = masters' `page` colour
light: box centre (255,255,255) = master (255,255,255) (was (238,238,238) grey)
dark:  box centre (43,41,48) = dark palette page #2B2930 (was (16,16,16))
(the capture surface paints the new theme-aware `capture_surface_background` resource)

## F6 (S05, P1, deputy ruling Option A — binding) — the UNIFIED editor sheet
render_S05_light_ime_open: ONE sheet with ALL THREE groups — handle 12, title ink 40-48,
text field 65-115 (2 dp primary stroke, caret), "Country" caption 144-150, dropdown 161-212,
"colour" caption 246, radio rows 260-276, Done 290-334 (sheet-relative dp) — 11 ink row-runs
(master 11; the acc3 per-field sheet had 4). form.pdf's real fields route into the same unified
sheet from any text/dropdown/radio tap. Sheet top with the REAL IME open: 217 (see F7 note).

## F7 (S05, P1) — IME lifts the sheet (user no longer types blind)
SheetOverlay column carries `imePadding`; the field is focused on entry (requestFieldFocus=true).
VRI: `WindowInsets changed: ime:[0,0,0,1030]` → sheet rows 217.3..572.3 with the keyboard from
~575: the sheet bottom sits ON the IME top, Done fully visible above it (acc3: IME top 699 =
sheet top, Done covered). IME closed: sheet 536.7..915.7 (nav inset restored via
navigationBars.exclude(ime) — 24 dp inside the sheet, no double-pad with the IME open).
NOTE (environment, not the fix): the emulator's real IME is 343 dp tall (VRI inset 1030 px);
the master's "System IME — reference only" stand-in is 140 dp. With a 140 dp IME the lifted
sheet top would be ≈ 916-140-363 = 413 (master 430; the remaining Δ is the sheet-text
environment delta below).

## F8 + OW-84 (S06, P1) — the frame measures its content, ONE source
`FreeTextFrameGeometry` (app module): width = 20 + max(text, caption) + 20; height = 14 + line
+ 8 + 16 + 4; top = baseline − (14 + (line−em)/2 + 0.927·em). The overlay renders
`AppGraph.freeTextFrameRectFor` and the drag/tap hit rects derive from the same values
(freeTextFrameRect = base + symmetric r-10 slop; OW-84 closed against this source).
render_S06_light_18pt ("Received, thanks!" at 18 pt, fit scale): frame box (74,163)–(226,221)
= 152×58 dp wrapping text + "18 pt — drag to move" caption (2,179 ink px inside; acc3: 62×12
empty strip, 0 text px). Drag witness: swipe +60 dp → box (133.7,163)–(285,220) (+59.7 dp, 1:1).

## OW-88 (S06, P1-ruled) — re-selection after Done
After Done (Browse): a tap on the placed item RE-SELECTS it — render_S06_light_reselected
(sheet open, frame at the same anchor, freeTexts count unchanged). With the Text tool armed the
same tap SELECTS instead of stacking a new item (render_S06_light_reselected; count 1). A tap
off any item still places (D-F4 unchanged).

## Velocity pen hint (S03, P1) — EMA-inverted schedule, drawn in onSurface
thickness at sheet x 45/206/368 (dp; mask on the ink colour):
                 x45    x206   x368   extents
master light     8.0    9.33   7.67   40.0–371.7
acc3  light     10.0    7.33   5.67   34.7–374.7   (wedge — FAIL)
r1    light      8.0    9.33   8.0    39.3–372.0   (PASS vs master, ±0.35 dp)
master dark     8.0    9.33   7.67   40.0–371.7
acc3  dark      (381 ink px total — the black pen was INVISIBLE on the dark sheet)
r1    dark       8.0    9.33   8.0    39.3–372.0   25,816 ink px (VISIBLE, onSurface)
(Applied-schedule simulation predicted 8.34/9.69/8.22 — reproduced on device.)

## F1 (S02, P2) — Pen pill selected while armed
render_S02_light_pen_armed: pen pill centre (88,788) = (234,221,255) primaryContainer (PASS;
acc3: all three pills surfaceContainerHighest). Same in dark (render_S02_dark_pen_armed).

## F2 (S02, P2) — filled-field overlays
Text: the baked widget appearance renders ONCE (321 text ink px in the full_name widget,
0 overlay primaryContainer px — no double draw, no bare-text box).
Radio: the selected kid ("blue") shows the M3 primary disc (741 px at the kid rect; kid "red" 0);
no option word drawn. Checkbox overlay kept as accepted.

## F10 (S07, P2) — filename prefilled
enterExportShare() wired at every host: render_S07_light filename field ink 3,096 px,
bbox x 40.3–300.7, y 440.7–461.3 (acc3: 0 px — empty on open).

## F11 (S02–S07, P2) — "PDF page" label dropped in production
render_S02_light_final: 0 ink px in the label window (x 170–245, y 131–149) — the annotation
is CompositionLocal-gated (LocalPageAnnotationVisible=false in PdfSignerApp; previews keep it).

## X1 (functional P1) — ACTION_VIEW into a RUNNING instance
Repro of the ACC's crash sequence (launcher start → am start -a VIEW -d file:///data/local/tmp/form.pdf):
pid before 4264 = pid after 4264 ("Warning: Activity not started, intent has been delivered to currently
running top-most instance" — onNewIntent path), 0 FATAL exceptions, the document opens in the SAME task.
Fix: launchMode="singleTask" (manifest, documented there); the singleton DocumentSurface is never re-parented.
Logs: raw/crash_buffer_after_actionview.log (empty of app crashes), raw/logcat_x1.log,
raw/crash_buffer_final.log, raw/logcat_full_session.log.

## N1 (S01 notice, P3) — dialog inset 36 (masters) instead of 46
Staged schema-9999 session (sha e69804974db431c120af1f69cc77f2e0c0cf6a9ea55632c0e49f9667cd8b23a1,
refuse+inform witnessed: bytes identical after the cold start): dialog container x 36.0–375.7
(width 340.0) — the masters' DialogInset (acc3: 46–366). Fix: usePlatformDefaultWidth=false +
width(340.dp) on the M3 AlertDialog.

## Environment delta (honest note, NOT caused by this round's changes)
The same text stack now measures ~8-10 dp taller than at the T13a-R1 capture time: a CONTROL
render with the UNCHANGED pre-repair APK (de.ii.pdfsigner.uipreview, installed before this round)
also measures the S05 matching sheet top at 421 (T13a-R1: 428.7; master: 430) with identical
content-row offsets to this round's production renders. Boot/font/density verified unchanged
(480dpi, 412x916dp, fontScale 1.0). The fresh ACC re-review will re-baseline in the same environment.
