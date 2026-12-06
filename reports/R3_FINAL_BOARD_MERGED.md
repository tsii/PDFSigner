# R3 FINAL MERGED-RELEASE ACCEPTANCE BOARD — complete fastlane set on the merged-release bytes

- **Attempt:** `R3-FINAL-BOARD-MERGED-20261205T000702Z` · start 2026-12-06T00:07:02Z · end (see `docs/SESSION_LOG.md`) (UTC)
- **Seat:** FINAL R3 MERGED-RELEASE ACCEPTANCE BOARD — fresh `my/China-GLM5.4` instance, author ≠ reviewer, UI/UX acceptance authority.
- **Under review:** worktree `wt/r3-final2`, branch `r3-final-2`, commit `f598d96` ("R3 final screenshots on merged release (board pending)").
- **Scope:** the six store files under `fastlane/metadata/android/en-US/images/`. Icon + feature graphic are byte-unchanged from the accepted
  ART2 set (`8878b602…` / `ae531b6a…`); the four `phoneScreenshots/*.png` are **new captures from the merged release** (C1 dark page + D1 tile
  seam included) and are the subject. The old set (`reports/R3_FINAL_BOARD.md`, `reports/r3_shots/`) is the comparison baseline only.
- **Writes:** only this report and the start/end lines in `docs/SESSION_LOG.md`. Sight-check sheets were written to `/tmp/r3board/` (outside the
  repo). No Gradle, no emulator, no product or fastlane edit, no merge.
- **Sight check of this instance (mandatory, done first):** all four new finals at native 864×1920 and at 360 px, old/new pairs for shots 1–4 at
  360 px, icon/feature graphic at native size and 48/144/360 px, and 1:1–×3 raw crops (page edges, canvas, signature, text, status bar) were
  displayed and are described in §4 from sight.

## 1. Verdict

**FINAL R3 SERIES ACCEPTANCE CONFIRMED ON THE MERGED-RELEASE BYTES at commit `f598d96` — zero open P0 / P1 / P2.**

- SS-1..5, PC-7, C1 and D1 comparisons, compliance and icon/FG identity are met. **Open counts: P0 0 · P1 0 · P2 0 · P3 9**
  (8 carried unchanged from `R3_FINAL_BOARD.md`, 1 new custody note).
- The new set is **better than the accepted old set**: the old captures carried two faint tile-seam columns in the page's navy band (raw x = 531 and
  1063, deviation 138) and, in shot 4, a light-theme ring and a pale peep band under the page in night mode. The new captures show **0** seam columns
  (band perfectly flat) and the C1 night ring `#49454F` + shadow `#0B0A0D`; text sharpness is unchanged (gradient energy −0.14 %, ink +0.10 %).
- No new visual defect was found at native or store scale.
- Loop accounting: no open P0/P1 → a passed review; nothing is added to the 2-loop ledger.

## 2. Inputs and hashes

| Input | SHA-256 | Check |
|---|---|---|
| `images/icon.png` (512² RGB) | `8878b6023e33683b90e70cb9eead59eebf6e5fdd38cfa191ffe316310c184b1e` | byte-identical to `direction_a_r2/icon.png`; git blob `79910a2` identical at `5f5536f`, `06cef29`, `f598d96` |
| `images/featureGraphic.png` (1024×500 RGB) | `ae531b6a0eef43208cc067195f93f26c7fdfc9d945a99473713da6bad20cd0bd` | byte-identical to `direction_a_r2/featureGraphic.png`; blob `79f48a6` identical at all three commits |
| `phoneScreenshots/1.png` | `dcfc9161fdfcceba4f2d1c84d3034123282b6d9daa8126ac506be9ce8916b33c` | = `final_validation/r3/final/1.png` (`cmp` SAME) |
| `phoneScreenshots/2.png` | `286d0ed50d694c924596410562ec99ff79655e7a0fe1700f469b3cc19f002d94` | = `final/2.png` |
| `phoneScreenshots/3.png` | `480aab2a3b4e94b16131800e910e27af0321b3e8489bf891abf26a761ccd2e07` | = `final/3.png` |
| `phoneScreenshots/4.png` | `02797f937c758f10a1600a002c38d6f890593168ebf8fbaafae41c4d4d7aaa0f` | = `final/4.png` |
| `r3/src/1_form.png` (1236×2748) | `e522e0e6cacc375ef603e2165f7c90b6381cb30c0c7ae0acd25a49abb5c28b81` | custody `r3/SHA256SUMS` |
| `r3/src/2_pen.png` | `9245afc2610c24b2ef608b33e00ae675791f78679d3069c8d48c8d99a01f23ad` | custody |
| `r3/src/3_signed_light.png` | `b87606db859ccb5e4d07e1b5eb8d3b48cef87005ca0f3d6eb31acda5fe4b0ace` | custody |
| `r3/src/4_signed_dark.png` | `7d7dbc20bb302efe842696d129c16380524465979a26a65d6e44c4012691ba72` | custody |
| form `r3/form/R3-sample-form.pdf` | `a19f992db9940d2bb3ecd413c9ebf85d2f67b1106ce95fa19064b1430c8ab808` | same fixture as the old set |
| export `r3/export/R3-sample-signed-final.pdf` | `8c7ba4dbbdade82f06fd1855bf4548a3cecdb320b8e5a75d7a86e3e8583d4f47` | = device hash (`device_sha256.txt`) |
| release APK `reports/final_validation/app-release-final.apk` (host, git-ignored) | `2da81c85bc0a43557c4dbda7c82324aab6e15cf3cee697b6a71e654a9097163b` | = `setup.json` installed hash; `aapt`: `de.ii.pdfsigner` 0.1.0 (1), sdk/target 37, no `application-debuggable`, only permission `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| old set (baseline) | `1–4.png` = `afc28bba5551…` / `07f77c4658c7…` / `2c2ff1986394…` / `b1518ef7768e…` | matches `R3_FINAL_BOARD.md` §2 |

Custody: `reports/final_validation/r3/SHA256SUMS` **78/78 OK** (75 in-tree + 3 git-ignored session logs verified at their host location, see P3-M1);
`reports/R3_FINAL_SET_SHA256SUMS.txt` **6/6 OK**.

## 3. Method (read-only)

```sh
sha256sum -c reports/final_validation/r3/SHA256SUMS; sha256sum -c reports/R3_FINAL_SET_SHA256SUMS.txt
git rev-parse {5f5536f,06cef29,HEAD}:fastlane/metadata/android/en-US/images/{icon,featureGraphic}.png
python3  # Pillow: re-resize src -> (864,1920) LANCZOS vs final and vs store file (MAD/max, RGBA); PNG chunk walk; getexif
         # clock crop [0,0,180,72] + tesseract; old/new diffs; C1 ring/shadow literals; D1 seam columns in the navy band; sharpness; #1D4ED8 ink census
aapt dump badging reports/final_validation/app-release-final.apk   # host copy
```

## 4. Sight check (what this instance sees)

- **Shot 1 (native + 360 px):** status bar "12:00", 5G, two lit signal bars, green charging battery; light app bar "R3-sample-form.pdf" / "Page 1 of 1"
  with share and overflow; the page opens with a **flat dark-navy band**, then the white form: red badge **SAMPLE / FICTIONAL**, "Example Mutual
  Aid Society", "Community support request · demonstration form", pale notice box "DEMONSTRATION ONLY — no real account, person or organisation. /
  Example IBAN (invalid): DE00 0000 0000 0000 0000 00 / Example BIC (invalid): DEMO-BIC-INVALID  Form reference: DEMO-0001"; "Account details" with three
  empty outlined fields (Account holder, IBAN, Reference) and "Please use the details supplied by the fictional member."; "Authorisation";
  "Signature ______" / "Sign inside the frame above"; footer "SAMPLE / FICTIONAL · Demonstration data only · Page 1 of 1"; below the page a thin light
  ring and shadow, zoom slider "100%", "Go to page: 1 of 1", pills Pen / Text / Sign, 3-button navigation bar. Text crisp, no banding or seams.
- **Shot 2:** the same page dimmed under a grey scrim (app bar and status bar dimmed too); bottom sheet "Draw signature" with a dashed canvas holding
  **three blue strokes** — a large arch, a long shallow wave ending in an upward flick, and a smaller nested arch crossing both; round caps, uniform
  width; "Sign with your finger inside the box.", outlined Clear, filled "Place on page", "A saved signature can be placed later from Sign."; lower
  third of the sheet empty. No zoom readout (covered).
- **Shot 3:** light theme; "Alex Example" in the Account holder field (pale-purple fill, purple border); the same three-stroke signature, small,
  sitting directly on the signature line; four signal bars; "100%".
- **Shot 4:** dark chrome (status bar, app bar, bottom controls, navigation bar; white icons); the page itself stays white with the navy band;
  "Alex Example" as white text on dark purple with a light-purple border; the same signature on the line; page framed by a **thin dark-grey ring** and
  a near-black shadow — no light line or pale band anywhere between page and controls; "100%", "Page 1 of 1", clock "12:00".
- **Old/new pairs at 360 px:** shots 1–3 are visually indistinguishable old vs new (layout, colours, text, signature). In old shot 4 a **pale band**
  is visible between the page bottom and the dark controls and a pale hairline above the page; both are gone in new shot 4.
- **Detail crops (raw):** old top edge: bright hairline above the navy band and two faint lighter vertical lines inside the band; new top edge: uniform
  dark ring, uniform band. Old bottom edge (night): lavender/grey lines then a pale strip; new: dark-grey ring, black shadow, dark window. Text ×2:
  identical crispness old/new. Signature ×3: identical three-stroke form old/new, ink just above the line in both.
- **Icon (512, 144, 48):** teal square; white portrait page with folded top-right corner; thick dark-navy wave in the lower half; flat orange pen coming
  in diagonally from the upper right, its triangular nib touching the wave's left end. Reads as *a pen signing a page* at all three sizes.
- **featureGraphic (native + 360 px):** teal banner; icon artwork at left (no visible tile) with an amber rule beneath; "PDF Signer" (bold white),
  "Fill forms. Sign offline.", "No account. No cloud." — all legible at 360 px.

## 5. Criterion matrix

| Criterion | Result | Board evidence |
|---|---|---|
| **SS-1** 4 PNGs 864×1920, exact LANCZOS of emulator-5560 release captures; no compositing, captions, replacement pixels, synthetic ink | **pass** | `resize((864,1920), LANCZOS)` from `src/*` → MAD **0.0**, max **0** vs `final/*` **and** vs the store files, all four; finals 864×1920 RGBA, alpha 255 throughout; sources 1236×2748 (density 480, `setup.json`); IHDR + 4–5 × IDAT + IEND, no `eXIf`/`tEXt`/`iTXt`/`zTXt`, EXIF entries 0; store copies `cmp`-identical; no captions or drawn controls (sight); signature in shots 3/4 = app-rendered ink, present in the export |
| **SS-2** fictional form, SAMPLE/FICTIONAL, invalid IBAN/BIC, no real institution, opened via in-app SAF | **pass with P3** | badge + footer + notice box legible at 360 px; IBAN `DE00 0000 0000 0000 0000 00`: mod-97 = **62 ≠ 1** → invalid; BIC `DEMO-BIC-INVALID` (hyphens) → invalid; "Example Mutual Aid Society" is generic + "Example"; pypdf: four AcroForm fields (`AccountHolder`, `IBAN`, `Reference` /Tx, `CustomerSignature` /Sig), all empty; route = in-app Open PDF → SAF Downloads → `R3-sample-form.pdf` (`ui/saf_open.xml`, `form_open.xml`; cold launch without VIEW intent); P3-F3 carried |
| **SS-3** story: 1 fields · 2 signature in progress · 3 placed after Done · 4 dark signed page | **pass with P3** | 1: three text fields + signature line visible; 2: "Draw signature" sheet with three real strokes, "Place on page" enabled and not yet tapped (`ui/shot2.xml`: Draw signature / Clear / Place on page); canvas ink **32,723** px `#1D4ED8`, bbox [183,1261,1069,1473]; 3: "Alex Example" in Account holder (`ui/shot3.xml`), ink **3,288** px, bbox [479,1688,755,1754], signature line rows 1758–1760 → ink bottom 1754 sits 3 px above the line, inside its x 353–882; 4: same ink count/bbox after night recreation, dark chrome. P3-F1, P3-F4, P3-F5 carried |
| **SS-4** one session; identical clock, zoom, page position; bars treated identically | **pass — residual stated** | One session: `pm clear` Success, cold launch PID 11563 at 23:47:33Z, four captures 23:48:45–23:51:41Z inside it (`fresh_session.log`, `dark_state.txt`, `clock.log`). **Clock:** OCR "12:00" ×4 (board) and sight; glyph origin [51,20] ×4 with the lane's normalisation (board threshold: [51,20] in 1–3, [51,19] in 4 = one anti-aliased row of white-on-black text, identical in the old set); raw crop MAD 1↔3 **0.0**, 1↔2 59.2 (scrim), 1↔4 175.3 (dark theme); device clock re-set to 12:00:00 UTC before each shot (disclosed). **Zoom:** "100%" + "Page 1 of 1" in XML and sight in 1/3/4; shot 2 has no readout. **Page:** registration best shift (0,0) ×4, edge NCC ≥ 0.99998; static header raw MAD 1↔3 **0.0**. **Bars:** status bar and 3-button navigation bar present in all four (sight). P3-F2 carried |
| **SS-5 / PC-7** real operations, release APK on emulator-5560, human-looking multi-stroke signature, custody-pinned sources | **pass with P3** | `Alex Example` typed through the app field editor (`ui/account_editor_typed.xml`, `account_filled.xml`, baked into the export); three real `motionevent` strokes (`session/signature_strokes.json`, 25 points each); Place on page + Done tapped, no drag/rescale; export via More options → Export / Share… → Save → SAF SAVE (`ui/export_*.xml`, `export/*.png`); pypdf (board): export has 1 page, **0 fields, 0 annotations**, text contains `Alex Example` and `SAMPLE / FICTIONAL`; 150 dpi render ink 2,972 px just above the expected line; APK hash match, non-debuggable, v3-signed per capture report. Sources pinned (78/78). P3-M1 (logs not in commit) |
| **C1 dark page** night treatment must improve/conform | **pass — improved** | New shot 4 ring `#49454F` at y=264–266 (top), y=2011–2013 (bottom), x=0–2 / 1233–1235 (sides); shadow `#0B0A0D` y=2014–2018; window `#141218`; page paper `#FFFFFF`; = C1 `CAPTURE.md` AC-5. Old shot 4: ring `#CAC4D0` (light token) at y=264 and 2011–2018, shadow `#D0CAD1`, peep `#FEF7FF` → light-theme colours in night mode. New bytes conform (sight §4) |
| **D1 tile seam** seam removal must not soften or clip | **pass** | Navy band y=270–296: old seam columns x=531, 1063 (deviation 138; pitch 529.6 px = 256 pt), new **0** columns, max deviation **0**; blank page rows: no faint (200–249) line in old or new. Sharpness in the static header: gradient energy 7.9928 → 7.9817 (−0.14 %), Laplacian variance 1990.98 → 1979.57 (−0.57 %), dark-ink pixels 91,489 → 91,580 (+0.10 %); page interior ink 78,676 → 78,538 (−0.18 %); text ×2 crop: identical crispness (sight). No clipped glyph rows/columns |
| **No new visual defects** | **pass** | Old/new final diffs: shot 1 1.74 % px (text rows only), shot 2 0.78 % (signal bars, scrimmed text, stroke re-capture), shot 3 1.73 %, shot 4 4.76 % (rows 11–38 signal bars, 183–1451 = C1 ring/shadow + D1 text re-raster). Nothing new at native or 360 px (sight) |
| **Icon / FG identity** unchanged from accepted ART2 set | **pass** | bytes identical to `direction_a_r2/` and to the blobs at `5f5536f` / `06cef29`; 512² and 1024×500 RGB, IHDR + IDAT + IEND; this board's own 48 px reading: pen ✓ sign ✓ page ✓; IC/FG/PC-1..6 carried from `BOARD_ART2.md` / `R3_FINAL_BOARD.md` |
| **Compliance** | **pass** | No real institution/logo/seal (sight; fictional form text); no NC/ND assets (original artwork, BSD-3-Clause app, DejaVu licence notes present); claims match the app: offline, zero internet permission (manifest has no `<uses-permission>`; APK shows only the auto-added receiver permission), no account, no ads/tracking; AcroForm, velocity pen, saved signature, free text, multi-page, export/share all shown in the shots or evidenced; English UI/form/export text; PNG only, exactly six image files; `title` 10, `short_description` 53 (en) / 73 (de) ≤ 80; changelog `1.txt` = versionCode 1 |

## 6. Findings (all P3 — none blocking)

**Carried unchanged from `R3_FINAL_BOARD.md` (same observations on the new bytes):**

- **P3-F1** signature look: three smooth, equal-width arches (regular rather than natural); multi-stroke, real, consistent across shots 2–4 and the export.
- **P3-F2** signal indicator: 2 / 2 / 4 / 2 lit bars in shots 1–4 (old: 2 / 1 / 4 / 2); not part of the criterion's letter, invisible at 360 px.
- **P3-F3** visible document title "R3-sample-form.pdf" leaks the iteration label "R3-".
- **P3-F4** "Sign inside the frame above" — no frame is drawn in the Authorisation area.
- **P3-F5** "Pen active" is delivered as the "Draw signature" capture sheet; the Pen chip itself is not shown active.
- **ART2 P3-1 / P3-2 / P3-3** (icon): carried, bytes unchanged.

**New:**

- **P3-M1 (custody completeness of the commit).** `reports/final_validation/r3/SHA256SUMS` lists 78 files; 75 are in commit `f598d96`. The three
  session logs `session/clock.log`, `session/fresh_session.log`, `session/signature_driver.log` and the release APK
  `reports/final_validation/app-release-final.apk` are git-ignored (`*.log`, `*.apk`) and therefore **not in the commit**; all four exist on the host
  (`/home/dev/PDFSigner/reports/final_validation/…`) and their hashes match the manifest (board-verified). The facts they support are also recorded in
  committed files (`verify.json`, `ui/*.xml`, `session/dark_state.txt`, `restored_settings.txt`, `setup.json`). Note for the merge/release commit:
  either force-add the three logs or record their host location next to the manifest.

**Stated so nothing is hidden (not findings):**

- `verify.json` → `clock.tight_glyph_ocr` reads "17°00" for all four (OCR artefact on the 100×30 crop); the fixed-crop OCR ("12:00" ×4), the board's
  own OCR and sight are the valid clock evidence.
- Clock colour differs in shots 2 (scrim) and 4 (dark theme): unedited-capture physics, time and position identical; not retouched, as SS-1 requires.
- The old accepted set already contained the two faint seams and the night light band described in §1; the old board did not list them. They are
  absent from the new bytes, which is why the new set replaces the old one.

## 7. Coverage

- This acceptance covers exactly the six files and hashes in §2 at commit `f598d96`. Any change to these bytes voids it for the changed file and needs
  a new board pass (screenshots: SS-1..5; icon: with a PC-4 re-read).
- Process note carried: F-Droid reads assets from the release commit/tag — the merge/tag must carry these exact bytes (`R3_FINAL_SET_SHA256SUMS.txt`).
- Not covered: merge/tag/release steps, the de-DE translations beyond the compliance read, the product UI itself, real devices (emulator evidence only).
