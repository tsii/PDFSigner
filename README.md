# PDF Signer

Offline-first Android app to fill and sign PDF forms: tap-to-fill for every
AcroForm field type (text, checkbox, radio, dropdown), a velocity-sensitive pen
(fast = thin, slow = wide), free text on the page, and a saved handwritten
signature you capture once and place, move, and rescale on any page. Export as a
flattened final PDF or a still-editable copy; save via SAF or share with any app.

- **Offline only** — no INTERNET permission, no analytics, no network code
- **Real-device target** — GrapheneOS on Pixel 10 Pro XL (minSdk 37)
- **Pure OSS stack** — pdfbox-android port (Apache-2.0), Jetpack Compose + a
  custom tiled `PdfRenderer` surface, Material Design 3, English UI
- Build: `./gradlew :app:assembleDebug` (Android SDK 37 required)

Validated end-to-end: 250/250 unit tests, 13/13 whole-screen design acceptance
against the accepted masters, and a full on-device emulator suite (open, sign,
recapture, export, share, back matrix, landscape, cold/warm restarts).
