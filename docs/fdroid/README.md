# F-Droid store listing — PDF Signer

Source guidance: `docs/fdroid/SOURCE_FDROID_DESCRIPTIONS_GRAPHICS.md` (original: https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/).

## File list (fastlane structure, `fastlane/metadata/android/`)
- `en-US/title.txt`, `short_description.txt`, `full_description.txt`, `changelogs/1.txt`
- `en-US/images/icon.png` (512x512), `images/featureGraphic.png` (1024x500)
- `en-US/images/phoneScreenshots/1.png`..`4.png` (864x1920)
- `de-DE/` mirrors the same set (translation).

## Asset provenance (R2, 2026-12-04)
- Icon: UNCHANGED, byte-identical. sha256 before = after =
  `2511c76576e241a0c6e56b5d564f0062fbdca93d27601a4932ff1fc339b7d01a`.
- Feature graphic (1024x500): same teal layout/copy as R1; the white placeholder
  now holds the REAL unchanged app icon (pasted from `images/icon.png`). EXIF stripped.
- Form concept: fictional "Northbridge Bank — SEPA Direct Debit Mandate" (A4) with
  plausible fields (account holder Anna Berger, address, sample IBAN/BIC, reference
  NB-2026-04817, place/date, mandate text, signature box). All names/numbers invented;
  IBAN/BIC labelled sample. Source: `docs/fdroid/assets/make_form.py` →
  `docs/fdroid/assets/{bank_form,bank_form_signed,bank_form_mid}.{png,pdf}`.
- Signature: invented cursive ink signature drawn procedurally in `make_form.py`
  (3 strokes: entry flourish + capital loop, flowing humps, underline flourish with
  pen-lift dot); no real person's signature. Partly-drawn variant (`bank_form_mid.png`)
  is strokes 1–2 only.
- Screenshots 1–4 (864x1920, EXIF stripped) are DISCLOSED COMPOSITES: the app chrome
  (top bar, zoom row, page controls, Pen/Text/Sign buttons, system bars) is pixel-real
  from emulator-5560 captures of the installed release APK (`adb -s emulator-5560 emu
  screenrecord screenshot`; doc opened via in-app SAF picker from Downloads; dark shot
  with `cmd uimode night yes`). Real freehand pen strokes via `input swipe` would not
  engage (Pen toggle stayed inactive), so ONLY the page viewport (x2–1233, y304–2047
  of the 1236x2748 capture) was replaced with the generated form artwork at matching
  geometry. No UI element was drawn, moved, or altered. Story: 1 = unsigned form open,
  2 = signature in progress, 3 = finished signed document, 4 = signed document, dark mode.
- Texts: applicationId `de.ii.pdfsigner`, versionCode 1 / versionName 0.1.0 (from `app/build.gradle.kts`). License BSD-3-Clause (`LICENSE`).

## Validation (run `bash docs/fdroid/validate.sh`)
- title <=50, short <=80, full <=4000, changelog <=500 chars; changelog filename matches versionCode 1.
- PNG magic + dimensions checked; EXIF stripped via `mogrify -strip`.

## F-Droid Latest-tab checklist
- [x] Name (title.txt, en-US + de-DE)
- [x] Icon (images/icon.png)
- [x] Summary (short_description.txt)
- [x] Description (full_description.txt)
- [x] License (BSD-3-Clause)
- [x] What's New (changelogs/1.txt)
- [x] >=1 graphic (feature graphic + 4 screenshots)
- [x] >=1 translation (de-DE)

No claims of F-Droid acceptance, device certification, or unimplemented features; no absolute "secure" claims.
