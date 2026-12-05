# F-Droid compliance check for the R3 marketing commission

Checked 2026-12-04 against the current official F-Droid documentation:
- https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/
- https://f-droid.org/docs/Inclusion_Policy/
- https://f-droid.org/docs/Build_Metadata_Reference/
- https://f-droid.org/docs/Anti-Features/

## Verdict
The planned R3 deliverables are compatible with F-Droid **if** the conditions below are part of the commission. The R1/R2 fastlane layout is already structurally correct. No official rule was found that prescribes screenshot aspect ratios, forbids compositing, or requires a particular icon/feature-graphic dimension; the dimensions below follow F-Droid's documented examples and common practice. Our real-capture and visual-quality rules are stricter than F-Droid's published rules and are quality/consumer-protection requirements, not F-Droid mandates.

## Binding requirements applied to R3

### Metadata structure and text
- Use the source-repository fastlane structure at `fastlane/metadata/android/<locale>/` (not the fdroiddata-only locations; screenshots must not be added to fdroiddata).
- `en-US` is the fallback locale; `de-DE` supplies the translation. Required: `short_description.txt` <=80 chars and `full_description.txt` <=4000 chars. `title.txt` <=50 chars; changelog <=500 chars; changelog filename must be the literal `versionCode` (currently `1.txt` for versionCode 1). Plain text is used; no JavaScript or prohibited HTML tags.
- Keep Name, Summary and Description out of any later fdroiddata metadata file to avoid precedence conflicts; the source fastlane files are the single source. F-Droid only reads metadata from the latest release it knows, so the assets must be present in the release commit/tag used for the F-Droid build, not only on an unreleased branch.
- Latest-tab checklist: Name, Icon, Summary, Description, License, What's New, at least one graphic, at least one translation. The R3 set must keep all of these satisfied. License remains BSD-3-Clause (`LICENSE`); the F-Droid build metadata must state it.

### Graphics
- PNG (or JPEG) with matching extensions. Use `icon.png` 512x512, `featureGraphic.png` 1024x500, and `phoneScreenshots/1.png` ... `N.png`, matching F-Droid's documented examples. No extra text files or unsupported files inside the fastlane image directories. Keep EXIF stripped; F-Droid may recompress.
- F-Droid's example dimensions are "usually" 512x512 / 1024x500; they are not stated as a hard rejection rule, but R3 uses them to avoid ambiguity. No official screenshot aspect-ratio constraint was found; 864x1920 PNG is acceptable. Validation must check dimensions and count.

### Legal / inclusion policy (binding)
- All artwork, fonts and screenshots must have valid legal licences or be public domain and free of copyright infringement; third-party trademarks/copyrights must not be infringed. Generate original assets and document provenance/licences. Do not copy a real bank/authority form, logo, seal, brand name, or other protected layout.
- Non-Free Assets is an anti-feature: no NC/ND-licensed artwork. New original marketing artwork is licensed under the project BSD-3-Clause licence (or CC0 if explicitly documented). Fonts used in generated images must permit redistribution (DejaVu fonts are acceptable with their licence/attribution recorded in the asset provenance).
- Use a clearly fictional institution and invalid sample identifiers (e.g., IBAN with invalid checksum, non-assigned BIC), marked "SAMPLE / FICTIONAL". Do not use a real bank name, real IBAN/BIC, official seal, or real customer data. The current "Northbridge Bank" placeholder must be re-checked or replaced by a clearly fictional name before final use.
- No advertising, tracking, non-free add-ons or non-free network dependencies may be introduced. The app's zero-INTERNET manifest remains unchanged; marketing claims must match the shipped app (offline, no account, no ads/tracking, AcroForm filling, velocity-sensitive pen, saved signature, free text, multi-page, export/share, Material 3, BSD-3-Clause).

### R3 quality rules (stricter than F-Droid, intentionally)
- Real app output only for UI and signature ink: no synthetic/composited signatures, no replacement of the page viewport, no fabricated controls. The form may be fictional and generated, but it must actually be opened, filled and signed in PDF Signer on emulator-5560; original captures/export/session evidence is required.
- New icon and feature graphic are designed from scratch (R1/R2 assets are not protected). Concept approval precedes full production. Final acceptance is by a fresh GLM 5.4 board at actual display sizes.

## Result for the commission
Proceed with R3 under these conditions. The previously proposed R3 briefing is compliant once the legal/original-asset, release-tag, and metadata-precedence requirements above are included. No change to app code, manifest, or dependencies is authorised by this marketing commission.
