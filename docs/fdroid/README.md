# F-Droid store listing — PDF Signer

Source guidance: `docs/fdroid/SOURCE_FDROID_DESCRIPTIONS_GRAPHICS.md` (original: https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/).

## File list (fastlane structure, `fastlane/metadata/android/`)
- `en-US/title.txt`, `short_description.txt`, `full_description.txt`, `changelogs/1.txt`
- `en-US/images/icon.png` (512x512), `images/featureGraphic.png` (1024x500)
- `en-US/images/phoneScreenshots/1.png`..`5.png` (864x1920)
- `de-DE/` mirrors the same set (translation).

## Asset provenance
- Icon + feature graphic: original SVG-concept motif (document + pen) rendered via Pillow to PNG; EXIF stripped.
- Screenshots 1–5: REAL app captures from `reports/t14fr17/e2e/` (s1_01_open, s1_03_two_strokes, s3_01_after_done, s4_01_dark, s5_03_landed_p3), thumbnailed to fit 1080x1920. No fabricated UI.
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
- [x] >=1 graphic (feature graphic + 5 screenshots)
- [x] >=1 translation (de-DE)

No claims of F-Droid acceptance, device certification, or unimplemented features; no absolute "secure" claims.
