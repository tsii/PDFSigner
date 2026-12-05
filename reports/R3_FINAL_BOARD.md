# R3 FINAL PRODUCTION ACCEPTANCE BOARD — complete fastlane set (icon + feature graphic + store screenshots)

- **Attempt:** `R3-FINAL-BOARD-ATT1` · start 2026-12-05T18:29:11Z · end 2026-12-05T18:51:07Z (UTC)
- **Seat:** R3 FINAL PRODUCTION ACCEPTANCE BOARD — fresh `my/China-GLM5.4` instance, author ≠ reviewer, UI/UX acceptance authority.
- **Under review:** worktree `wt/r3-final`, branch `r3-final`, commit `06cef29`.
- **Scope:** the complete R3 store set — `docs/fdroid/concepts/r3/direction_a_r2/{icon.png, icon_48.png, icon_144.png, featureGraphic.png}` and
  `fastlane/metadata/android/en-US/images/{icon.png, featureGraphic.png, phoneScreenshots/1.png..4.png}`.
  Icon and feature graphic were accepted at `5f5536f` (BOARD_ART2.md, zero P0/P1/P2); the four screenshots are new and are the main subject.
- **Writes:** only `docs/SESSION_LOG.md` (start/end lines), `docs/fdroid/concepts/r3/board_final/`, `reports/r3_final_board/`, this report. No Gradle, no emulator, no merge.
- **Sight check of this instance (mandatory, done first):** `icon_48.png`, `icon_144.png`, `icon.png`, `featureGraphic.png` and all four
  `phoneScreenshots/*.png` were displayed at native size and at 360 px display width and are described in §4 from sight.

## 1. Verdict

**FINAL R3 SERIES PRODUCTION ACCEPTANCE GRANTED at commit `06cef29` — zero open P0 / P1 / P2.**

- SS-1..5, PC-1..7, IC-1..8 and FG-1..5 are met. **Open counts: P0 0 · P1 0 · P2 0 · P3 8** (five new on the screenshots, three carried unchanged from ART2).
- This is the **final series acceptance** that BOARD_ART2.md explicitly withheld: it adds PC-7 (the four store screenshots, SS-1..5) on top of the unchanged,
  previously accepted icon + feature graphic. It is not a re-judgement of ART2; the icon/FG bytes are identical to `5f5536f` (§2) and were re-measured here.
- The weakest element is the signature in shots 2–4: three smooth, equal-width arches. The board's judgement is "human-looking at the level of an abstract
  flourish, regular rather than natural" — recorded as **P3-F1**, not P2, with reasons given in §7. The clock colour residual and the signal-indicator
  residual are stated openly in §5 (SS-4) and §7; neither is a P2.
- Loop accounting: no open P0/P1 → a passed review; nothing is added to the 2-loop ledger.

## 2. Inputs and hashes

| Input | SHA-256 (prefix) | Note |
|---|---|---|
| `direction_a_r2/icon.svg` | `aeb4d7865b79…` | git blob identical at `HEAD` and `5f5536f` |
| `direction_a_r2/icon.png` (512²) | `8878b6023e33…` | identical at `5f5536f`; store `images/icon.png` byte-identical |
| `direction_a_r2/icon_48.png` | `0e31128b7c52…` | identical at `5f5536f` (= the blind-tested `cand_b/icon_48.png` hash) |
| `direction_a_r2/icon_144.png` | `106553fce186…` | identical at `5f5536f` |
| `direction_a_r2/featureGraphic.png` | `ae531b6a0eef…` | identical at `5f5536f`; store copy byte-identical |
| `direction_a_r2/DejaVu_LICENSE_note.txt` | `07b125531dbb…` | identical at `5f5536f` |
| `r3_shots/src/1_form.png` (1236×2748) | `486b509943c9…` | custody `r3_shots/SHA256SUMS` |
| `r3_shots/src/2_pen.png` | `b68658c6dfa6…` | custody |
| `r3_shots/src/3_signed_light.png` | `e782b484e86d…` | custody |
| `r3_shots/src/4_signed_dark.png` | `aa9787fc6b02…` | custody |
| `r3_shots/final/1.png` = store `phoneScreenshots/1.png` | `afc28bba5551…` | byte-identical (`cmp`), `R3_FINAL_SET_SHA256SUMS.txt` OK |
| `…/2.png` | `07f77c4658c7…` | same |
| `…/3.png` | `2c2ff1986394…` | same |
| `…/4.png` | `b1518ef7768…` | same |
| installed APK = `reports/security_wave/canary/app-release-canary.apk` | `e8c40d6107c9…` | `setup_identity.txt`: same hash on device (`base.apk`); `aapt`: no `application-debuggable`, versionName 0.1.0, minSdk/targetSdk 37, only permission `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; `apksigner verify`: v3 scheme, 1 signer |
| form `R3-sample-form.pdf` | `a19f992db994…` | pypdf (board): 1 page, fields `AccountHolder`, `IBAN`, `Reference` (/Tx) + `CustomerSignature` (/Sig), all `Ff 0` |
| export `R3-sample-signed.pdf` | `58a9d9163cdb…` | pypdf (board): 1 page, 0 fields, 0 annotations, text contains `Alex Example` and `SAMPLE / FICTIONAL` |

Custody: `reports/r3_shots/SHA256SUMS` 133/133 OK; `reports/R3_FINAL_SET_SHA256SUMS.txt` 6/6 OK.

## 3. Method and commands

```sh
cd docs/fdroid/concepts/r3/direction_a_r2 && python3 selfcheck.py            # production self-check, ALL NUMERIC CRITERIA PASS: True
python3 selfcheck.py --out ../../../reports/r3_final_board/selfcheck_out     # same run, evidence kept in the board folder
python3 reports/r3_final_board/board_checks.py        # screenshots: custody, LANCZOS, chunks, alpha, clock, registration, ink, UI XML, art identity
python3 reports/r3_final_board/board_icon_checks.py  # icon/FG independent spot checks (no import of selfcheck/measure_r2)
python3 reports/r3_final_board/board_icon_unmix.py   # two-token unmixing classification (ink/accent-on-teal = 0)
python3 reports/r3_final_board/board_sheets.py       # whole-screen side-by-side sheets
sha256sum -c reports/r3_shots/SHA256SUMS; sha256sum -c reports/R3_FINAL_SET_SHA256SUMS.txt; cmp …   # custody and store copies
aapt dump badging …; apksigner verify -v …          # release APK identity (read-only, host copy)
```

- `selfcheck.py` defaults to `--out reports/r3_art2` and rewrote `measure_final.json` (timestamp line only; its PNGs were byte-identical) on the first run.
  That file was restored with `git checkout --` immediately; the second run wrote into the board folder. `git status` shows no change outside the allowed paths.
- The `board_r2` scripts were **not** run: they write in place (no `--out`), the icon/FG bytes are unchanged since ART2, and the independent checks below
  cover every criterion. `board_r2/SHA256SUMS` verified 19/19 before and after; `direction_a_r2/` + `board_r2/` hashes are identical before/after the board.
- Measurement basis as in passes 1–2 (108 dp canvas): safe circle r = 156.4 px, visible square 85–427 px, visible circle r = 170.7 px.

Evidence sheets (`reports/r3_final_board/`): `01_screens_360px_side_by_side.png` · `02_screens_native_side_by_side.png` · `03_raw_vs_final_shot1..4.png` ·
`04_final_pairwise_diffs.png` · `05_signature_evidence.png`, `05b_signature_canvas_x2.png`, `05c_signature_details_x4.png` · `06_form_field_evidence.png` ·
`07_statusbar_crops.png` · `08_export_evidence.png` · `09_icon_feature_graphic.png` · `10_icon_sizes_and_masks.png` · `11_icon_safezone_overlay.png` ·
`12_featureGraphic_pinned_layout.png` · JSON: `board_checks.json`, `board_icon_checks.json`, `board_icon_unmix.json`, `selfcheck_out/measure_final.json`.

## 4. Sight check (what this instance sees)

- **icon_48.png (48 px, native):** teal square; a white portrait page with a folded top-right corner; a thick dark-navy rounded wave in the lower half; a flat
  orange bar coming in diagonally from the upper right with a point touching the wave's left end. Reading: *a pen signing a page*. None of match, thermometer,
  stick+ball, letter M/W, pulse, crown, mountain, chart, task.
- **icon_144.png / icon.png:** same composition, crisp. Orange rectangular pen body with a triangular nib whose tip sits in the navy wave's left cap; two tiny
  shoulders where the nib meets the body (visible at 512 only). Dog-eared sheet centred with even teal margins.
- **featureGraphic.png:** teal banner; icon artwork at left with no visible tile (same teal) and an amber rule beneath it; right column "PDF Signer" (bold
  white), "Fill forms. Sign offline." (pale), "No account. No cloud." (muted grey-blue). No other graphics. At 360 px width all three lines are legible.
- **Shot 1 (native and 360 px):** status bar "12:00", 5G, signal bars, green charging battery; app bar "R3-sample-form.pdf" / "Page 1 of 1", share and overflow
  icons; a white one-page form: red badge **SAMPLE / FICTIONAL**, heading "Example Mutual Aid Society", "Community support request · demonstration form", a pale
  notice box "DEMONSTRATION ONLY — no real account, person or organisation. / Example IBAN (invalid): DE00 0000 0000 0000 0000 00 / Example BIC (invalid):
  DEMO-BIC-INVALID  Form reference: DEMO-0001"; "Account details" with three empty outlined fields (Account holder, IBAN, Reference) and "Please use the details
  supplied by the fictional member."; "Authorisation", blank space, "Signature ______" with the caption "Sign inside the frame above"; footer "SAMPLE / FICTIONAL ·
  Demonstration data only · Page 1 of 1". Below the page: zoom slider "100%", "Go to page: 1 of 1", pills Pen / Text / Sign; 3-button navigation bar.
- **Shot 2:** the same page dimmed under a scrim; a bottom sheet "Draw signature" with a dashed canvas containing **three blue strokes**: a large arch over a long
  shallow wave that ends in an upward flick, and a smaller arch nested inside, crossing the other two; "Sign with your finger inside the box.", buttons Clear and
  Place on page (filled), "A saved signature can be placed later from Sign." The lower part of the sheet is empty. No zoom readout (controls covered).
- **Shot 3:** light theme; "Alex Example" in the Account holder field (highlighted border); the same three-arch signature, small, sitting directly on the
  signature line; everything else pixel-identical to shot 1 apart from the status-bar signal bars.
- **Shot 4:** dark chrome (status bar, app bar, bottom controls, navigation bar dark; white icons); the PDF page stays white; "Alex Example" in a dark-purple
  field with white text; the same signature on the line. Clock "12:00".
- **Signature close-up (×2, ×4):** uniform ~16 px (raw) stroke width, round caps, no cusps or loops; the ink is one connected shape because the strokes cross.

## 5. Judgement matrix

Severity scale (passes 1–2): P0 legal/compliance blocker · P1 must be fixed before selection · P2 must be fixed before production acceptance · P3 improvement.

### Screenshots

| Criterion | Result | Evidence |
|---|---|---|
| **SS-1** 4 PNGs 864×1920, exact LANCZOS of emulator-5560 release captures, no compositing/replacement/synthetic ink/captions | **pass** | 4 files, 864×1920 RGBA (alpha 255 throughout); `resize((864,1920), LANCZOS)` from `src/*` gives MAD 0.0 / max 0 in all channels; sources 1236×2748 (`wm size` in `setup_identity.txt`), IHDR + 32–33 × 8192-byte IDAT + IEND, no ancillary chunks — the emulator screenshot writer's signature, same as every other raw capture in `export/` and `checks/` (a Pillow/editor re-save has different chunking); file mtimes 18:22:56 / 18:23:29 / 18:23:49 / 18:24:57 = `clock.log` capture entries; finals IHDR + 4–5 IDAT + IEND, no `eXIf`/`tEXt`/`iTXt`/`zTXt`; store copies byte-identical; no captions or drawn controls (sight); signature in shots 3/4 = the canvas ink of shot 2 resampled (IoU 0.90 into its bbox) and present in the exported PDF — app output, not pasted pixels |
| **SS-2** fictional form, SAMPLE/FICTIONAL, invalid IBAN/BIC, no real institution, no lorem, no fixture wording, opened via in-app SAF | **pass with P3** | badge + footer + notice box (sight, legible at 360 px); IBAN `DE00 0000 0000 0000 0000 00`: mod-97 = 38 ≠ 1 → invalid; BIC `DEMO-BIC-INVALID`: 16 chars with hyphens → invalid; "Example Mutual Aid Society" is generic + "Example"; text scan of form and export: no lorem, no "Northbridge", no bank/authority tokens; four real AcroForm fields; `ui/stabilized_saf.xml` = `com.android.documentsui`, Downloads, "R3-sample-form.pdf 784 kB"; app route = `ACTION_OPEN_DOCUMENT` (`OpenPdfPickerContract.kt`), no VIEW intent. P3-F3: the visible file name carries the internal label "R3-" |
| **SS-3** story 1 fields · 2 signature in progress · 3 placed after Done · 4 dark signed page (export shot dropped) | **pass with P3** | 1: all three text fields and the signature line visible; 2: capture sheet with three real strokes, "Place on page" enabled (XML `shot2.xml`: Draw signature / Clear / Place on page), captured before placement; 3: ink x 479–755 inside the line's x 353–882; last ink row 1754, line rows 1758–1760 (3 px raw gap) — the signature sits directly on the line; 4: dark chrome, same page and ink (3,269 px, same bbox as shot 3). P3-F1 (signature look), P3-F5 (wording "Pen active", see §7) |
| **SS-4** one session; identical clock, zoom, page position; bars treated identically | **pass — residual stated** | One session: PID 3950 launched 18:22:36, four captures inside, `dark_state.txt` pid 3950, restore 18:25:08. **Clock:** OCR and sight "12:00" in all four; glyph origin [51,20] in 1/2/3, [51,19] in 4 (one anti-aliased row/col of white-on-black text); raw crop [0,0,180,72] MAD 1↔3 **0.0**; 1↔2 59.2 (scrim), 1↔4 175.3 (dark theme); registered glyph-mask XOR 1↔3 0, 1↔2 1 px, light↔dark 90 px with a plain threshold (lane: 12 px with percentile normalisation — anti-aliasing fringes). The board's decision: the criterion's "identical clock" (pass-1 finding: 9:41 vs 8:53) is about time and position, both identical; the raw colour difference is the scrim and the theme acting on an unedited capture, and retouching it would violate SS-1. **Criterion met; not a finding.** **Zoom:** "100%" + "Page 1 of 1" in XML and sight in 1/3/4; shot 2 has no readout. **Page position:** Sobel-edge registration best shift (0,0) for all; NCC 1.0 (3), 0.99994 (4), 0.98 (2 — the scrim composites non-linearly per channel, slopes R 0.666 vs G/B 0.673: a colour, not a geometry effect; lane 0.9999858 with its normalisation); 100 % of 20,323 strong edge pixels of shot 1 have an edge within 1 px in shots 2, 3, 4; static header raw MAD 0.0 for 1↔3, 1↔4, 3↔4. **Bars:** status bar and 3-button navigation bar kept in all four. Pairwise final diffs: |1−3| changes only at rows 11–38 (signal bars), 650–705 (field), 1179–1226 (signature); |3−4| only rows 0–185 and 1449–1919 (theme). Residual → P3-F2 |
| **SS-5 / PC-7** real operations, release APK on emulator-5560, human-looking multi-stroke signature, custody-pinned sources | **pass with P3** | AcroForm fill: `Alex Example` typed through the app field editor into `AccountHolder` (`stabilized_typed.xml`, `stabilized_filled.xml`, `shot3/4.xml`), baked into the export; velocity-sensitive pen in the shipped code (`ink.StrokeBuilder`, EMA velocity filter, `DocumentSurface` pressure/velocity stats); saved signature store (`SavedSignature`, `signatureStore.load()`, UI text in shot 2); free text ("Text" pill), multi-page ("Go to page: 1 of 1"); export/share: Export dialog → `ACTION_CREATE_DOCUMENT` → SAVE (`export_dialog.png`, `export_saf.png`, `after_export.png`, sight §4/`08_export_evidence.png`), exported PDF flattened with the value and the ink above the line at 150 dpi. APK = installed release build (non-debuggable, v3-signed, hash match). Sources custody-pinned (133/133). Signature: three real touch strokes, multi-stroke, see P3-F1 for the look |

### Icon and feature graphic (bytes unchanged since ART2; re-measured by this board)

| Criterion | Result | Board's independent evidence (selfcheck agrees on every value) |
|---|---|---|
| IC-1 ≤ 3 shapes | **pass** | unmixing classification: paper / ink / accent one 8-connected component each (≥ 4 px), 0 enclosed regions; 2 unexplained pixels at 512 (3-way corner blends) |
| IC-2 stroke | **pass** | `icon.svg`: one `<path>` with `M` + `C` only, no `polyline`/`line`, `stroke-width="40"`; ink bbox [190,284,370,380] = 180 × 96 px; asymmetric S-curve with a wave |
| IC-3 pen | **pass** | accent pixels: axis 135°, length 208 px, body width 45 px, nib base 51 px → 14 × 4 px at 48; nib/body shoulders as in ART2 P3-1 |
| IC-4 safe zone | **pass** | ink max r 146.0 (10.4 px inside r 156.4), accent max r 124.2 (32.2 px); 0 px outside safe or visible circle; sheet margins to the visible square 46 / 46 / 9 / 8 px; circle and rounded masks at 48/96/144 px clip 0 stroke or pen pixels (`10_icon_sizes_and_masks.png`: reads as a signed page under every mask) |
| IC-5 contrast | **pass** | paper/bg 8.42 · ink/paper 14.64 · accent/paper 3.79 · ink/accent 3.86; pixels explained as ink+bg or accent+bg blends: **0** at 512; ink/accent-dominant pixels 4-adjacent to bg-dominant: 0; ink/accent outside the sheet silhouette: 0 (also at 48/144) |
| IC-6 tokens | **pass** | `#0B5563 #FFFFFF #102A43 #E65100` in the SVG; `#FFB300` only as the banner rule |
| IC-7 reading | **pass** | this board's own 48 px reading (§4): pen ✓, sign ✓, page ✓; no forbidden reading. PC-4 blind re-read not re-triggered: no change to stroke, pen or page since `5f5536f` (blob-identical) |
| IC-8 files | **pass** | 512² / 48² / 144² RGB, IHDR + IDAT + IEND; LANCZOS MAD 0.0 / max 0 for `icon_48`, `icon_144`; cairosvg render of `icon.svg` = `icon.png` (MAD 0.0, max 0), rsvg MAD 0.0023 (engine tolerance); foreground bbox [131,94,381,419] identical on PNG / cairosvg / rsvg; `concept.md` carries the measured values (hash, 8.7, 145.3, 158.0, 44.0, 40, 180, cairosvg) — ART2 P3-1 wording aside |
| FG-1 file | **pass** | 1024 × 500 RGB, corner pixel (11,85,99) = token |
| FG-2 layout | **pass** | tile (71,101)–(370,400) = `icon.png` @ 300 px LANCZOS, max diff 0 outside the 13 rule rows; rule [70,392,371,405] = 301 × 13 px, 3,913 px, nowhere else; text bbox [425,164,936,357], right margin 88 ≥ 78; other graphics 0 px; no nested cards (sight) |
| FG-3 typography | **pass** | cores `#FFFFFF` [430,164,935,243], `#DCE6EB` [426,277,837,313], `#B4C3CD` [426,331,792,357]; DejaVu licence note present; legible at 360 px (sight) |
| FG-4 contrast | **pass** | at 1080 px width: 8.35 / 6.91 / 4.80 (core colour; selfcheck 8.42 / 6.51 / 4.61) — all ≥ 4.5 |
| FG-5 copy | **pass** | exactly the three approved lines (`gen.py` strings; sight) |

### Production criteria

| Criterion | Result | Evidence |
|---|---|---|
| PC-1 no ink on teal, ≥ 4 px safe margin | **pass** | see IC-5 / IC-4 (margins 10.4 / 32.2 px) |
| PC-2 one geometry source | **pass** | see IC-8 |
| PC-3 sheet ≥ 8 px inside visible square; masks keep stroke/pen | **pass** | 46 / 46 / 9 / 8 px; 0 clipped |
| PC-4 blind 48 px reading after a stroke change | **pass (carried)** | no change since ART2; bytes identical; this board's own reading agrees |
| PC-5 nib ≥ 3 px at 48 | **pass** | nib 4.1 px at the body junction (44 px body / 512 × 48) |
| PC-6 banner rebuilt from the final icon | **pass** | tile identical to `icon.png` @ 300 px |
| PC-7 store screenshots | **pass with P3** | see SS-1..5 |

### Compliance (`COMPLIANCE_CHECK_R3.md`)

| Item | Result |
|---|---|
| No real bank/authority name, logo, seal, protected layout | **pass** — "Example Mutual Aid Society", generic original layout, no logos or seals (sight); token scan of form + export text negative; IBAN/BIC invalid |
| No NC/ND assets | **pass** — icon artwork original (`concept.md`: BSD-3-Clause with the folder), app UI BSD-3-Clause (`LICENSE`), form generated with Cairo/pypdf, DejaVu under the Bitstream-Vera-derived free licence (`form/DejaVu-Fonts-LICENSE.txt`, `direction_a_r2/DejaVu_LICENSE_note.txt`) |
| No tracking claims; claims match the shipped app | **pass** — en-US/de-DE texts claim offline, zero internet permission, no account, no ads/tracking; manifest declares no `<uses-permission>` (APK: only the auto-added receiver permission); AcroForm, velocity pen, saved signature, free text, multi-page, export/share present in code and in the shots; "Material 3" consistent with the UI shown |
| Form and export text English | **pass** — sight (form, dialog, SAF picker text is system UI) |
| DejaVu licence present | **pass** — two files above |
| F-Droid image rules | **pass** — PNG, 512² / 1024×500 / 864×1920 × 4, EXIF stripped, only the expected six files in the image directories; `title` 10, `short_description` 53 (en) / 73 (de) ≤ 80, changelog `1.txt` = versionCode 1 |
| Process note | the set is on branch `r3-final`, unmerged — F-Droid reads assets from the release commit/tag, so the merge/tag step must carry these exact bytes |

## 6. Accepted without finding (stated so nothing is hidden)

- **Clock colour residual:** raw clock pixels differ in shot 2 (scrim) and shot 4 (dark theme). Inherent to unedited captures; time and position identical. Not retouched, as SS-1 requires.
- Device time set to 12:00:00 UTC before each capture (`su 0 date -s`, disclosed in R3_SHOTS.md): device state, not pixel editing; the same disclosure covers the disabled notification icons (restored afterwards).
- Finals are RGBA PNGs with an opaque alpha channel (harmless for the store).
- Shot 2: the capture sheet leaves its lower quarter empty and the app bar's share action is hidden in capture mode — real product layout and state, not screenshot defects.
- Icon tile invisible against the banner (same teal); line 3 at the 12.0 dp floor (unchanged since passes 1–2).

## 7. Findings (all P3 — none blocking)

- **P3-F1 (SS-3(2) / PC-7, signature look).** The signature is three real touch strokes, but they are three smooth arches of uniform width (median 16.0 px raw,
  p10–p90 15.2–18.4, no cusps, loops or letterforms): a large arch over a shallow wave with an upward flick, plus a smaller nested arch. Judgement from sight:
  at the placed size on the page (shots 3/4) it reads as a hurried abstract signature on the line; in the close-up (shot 2) its regularity gives it a
  drawn-to-pattern look, and it does not show the width variation the advertised velocity-sensitive pen produces with human input. The board classes this as
  "human-looking at the level of an abstract flourish, regular rather than natural" — an improvement, not a production blocker: it is multi-stroke, curved and
  consistent across shots 2–4 and the export, and it does not read as the earlier two-straight-line placeholder. **If the orchestrator elects to polish**
  (optional, not required by this board): inject 3–5 strokes with varied speed (so the pen thins on fast sections), at least one cusp or loop and an
  underline-like base stroke; recapture shots 2, 3 and 4 in one fresh session with the SS-4 stabilisation; re-run `finalize_r3_shots.py`; new board pass.
- **P3-F2 (SS-4 residual).** The mobile-signal indicator shows 2/4, 1/4, 4/4, 2/4 active bars in shots 1–4 (raw x 992–1042; 541 changed pixels between shots 1
  and 3, confined to bars 3–4). Not part of the criterion's letter (clock, zoom, page position, bars kept/cropped); invisible at 360 px. At any recapture:
  fix the emulator's signal level or crop the status bar identically in all four.
- **P3-F3 (SS-2 realism).** The visible document title "R3-sample-form.pdf" leaks the internal iteration label "R3-". Use a neutral name such as
  "sample-form.pdf" at any recapture.
- **P3-F4 (fictional form copy).** "Sign inside the frame above" refers to a frame that is not drawn: the Authorisation area above the line is blank white
  (rows 1532–1700 of the raw shot 1 contain no non-white pixel). Draw a light frame or change the caption at any recapture.
- **P3-F5 (SS-3(2) wording).** "Pen active" is delivered as the app's "Draw signature" capture sheet (the Sign flow) with real ink in progress; the "Pen"
  annotation chip itself is covered and not shown active. The board passes the item on its intent (signing in progress with real multi-stroke ink).
- **Carried from ART2, unchanged (same bytes):** P3-1 pen-nib shoulders visible only from ×3 zoom; P3-2 blind readings taken by a design-only seat (this board's
  own sight reading is the IC-7 basis); P3-3 the icon's reading is carried by the composition — re-read after any change to pen or page, not only the stroke.

## 8. Relation to the earlier ART2 acceptance

BOARD_ART2.md (`r3-art2-board-20261205T130355Z`) accepted icon + feature graphic only at `5f5536f` and deferred PC-7. This board confirms the six art files are
blob-identical at `06cef29`, re-ran the production self-check and independent measurements, and adds the four screenshots. With this report the **R3 series
acceptance condition of BOARD_ART2.md §5 is fulfilled**.

## 9. What this acceptance covers

- The files and hashes in §2 at commit `06cef29`. Any change to these bytes voids this acceptance for the changed file and requires a new board pass
  (icon: with a PC-4 re-read; screenshots: SS-1..5 again).
- Not covered: merge/tag/release steps, the de-DE text translations beyond the compliance read in §5, the product UI itself.

## 10. Log

- `docs/SESSION_LOG.md` — start and end lines with attempt ID and UTC.
- `docs/fdroid/concepts/r3/board_final/BOARD_LOG.md`, `board_final/SHA256SUMS` — board log and evidence hashes (`reports/r3_final_board/SHA256SUMS`).
