# T2R — Android-port engine race

**Task:** T2R — find + validate a maintained, permissively licensed PDFBox Android port; swap the `:pdfbox`
seam; run T2's battery incl. path-proof smoke; AcroForm capability evidence decisive for T5/T6/T9.
**Chain:** complex, coder NV · **Branch:** `lane/t2r-port` (based on `lane/t2-pdfbox`)
**Verdict: ADOPT** — engine = `com.tom-roush:pdfbox-android:2.0.27.0`. All tests green on JVM **and** ART.

## Step log (T2R-aN | UTC | action | result)

| ts | attempt | step | result |
|---|---|---|---|
| 22:19 | T2R-a1 | First step-log line written before background reading | ok |
| 22:26 | T2R-a1 | Background reading done (T2 evidence, seam, ledger, PD §F1/F2/F5+§7, OW-1..10); port research: Tom Roush `com.tom-roush:pdfbox-android:2.0.27.0` — Apache-2.0, PDFBox **2.0.27** lineage, Maven Central, last release 2023-01-02 / last push 2024-03-18 (mature, low-activity, not archived; 1200★); **0 java.awt references in all 902 bytecode classes** (own `harmony` shims replace AWT); 142 classes log via android.util.Log; resources only via AssetManager (`PDFBoxResourceLoader`, no fallback); AAR: zero permissions, minSdk 14 | ok |
| 22:27 | T2R-a1 | Alternatives: only 0–1★ personal forks (incl. 3.x ports with no Maven artifact) → no credible alternative published port. Design: `:pdfbox` → com.android.library (port is an AAR); evidence tiers: isolated AWT-block smoke / JVM battery via test-only `:pdfbox-shims` / decisive ART battery on emulator | ok |
| 23:05 | T2R-a2 | Swap implemented (surface below); RV-C findings wired in (OW-12 flip, OW-13 fixture); assets script sha256-pinned (AAR `30277f8…`); 3 build-fix iterations (testFixtures→shared `src/fixtures`; framework android.jar shadows shims at compile → shims only reachable via shims-module helper; PDChoice list-value semantics; JUnit arg order) | ok |
| 23:19 | T2R-a2 | **JVM battery 16/16 green** (`:pdfbox:testDebugUnitTest`), incl. isolated AWT-block **full-path** proof `OK pages=1 fields=2 name=true checkbox=true subsetBytes=5508`; Type0 subset 5168 B vs 759720 B DejaVu; flatten works on JVM via shims | ok |
| 23:03 | T2R-a3 | AVD `t2r_engine_a37` (android-37.0/default/x86_64, pixel_7) created + booted (right at the 120-s boot budget, confirmed up in grace window); NOTE: second emulator on adb (`emulator-5624`) is another lane's — untouched; androidTest run targeted `ANDROID_SERIAL=emulator-5554` only; useAndroidX added (harness gradle.properties) after first connected run refused | ok |
| 23:04–23:05 | T2R-a3 | **ART battery 4/4 green** (`:pdfbox:connectedDebugAndroidTest`, 1.092 s on AVD): all-types READ, fill+editable export, flattened export (real android.graphics), Type0 subset with port-bundled LiberationSans; AVD shut down immediately after (emulator discipline) | ok |
| 23:05 | T2R-a3 | Report finalized, verdict **ADOPT**; commit on lane/t2r-port | done |

## Port candidate assessment

| Question | Result | Evidence |
|---|---|---|
| License | **Apache-2.0** (POM + repo) | `repo1.maven.org/maven2/com/tom-roush/pdfbox-android/2.0.27.0/pdfbox-android-2.0.27.0.pom`; GitHub API `license.spdx_id: Apache-2.0`. Only dep: BouncyCastle jdk15to18 1.72 (encryption only, permissive MIT-style; not on our path) |
| PDFBox lineage | **2.0.27** (NOT 3.x — API differs: `PDDocument.load` not `Loader`, getter-style) | version scheme 2.0.x.y mirrors upstream; javap API surface |
| Maintenance | Mature/stable, **low activity**: last release 2023-01-02, last push 2024-03-18, 127 open issues, not archived | GitHub API `pushed_at`, releases list |
| Maven availability | Maven Central, `com.tom-roush` (dash) group | maven-metadata.xml (28 versions) |
| AWT freedom | **0 java.awt refs in 902 classes** (vs 86 AWT descriptors in plain 3.0.8 dex); AWT replaced by own shims | bytecode scan of classes.jar; runtime path-proof below |
| Android footprint | AAR manifest: **zero permissions**, minSdk 14; 5 MB assets (AFM/glyphlists/cmaps/ttf); no INTERNET (N4/N7) | AAR AndroidManifest.xml, assets listing |
| Alternatives | None credible (0–1★ personal forks only) | GitHub repo search |

**Trade-off accepted:** 2.0.27 vintage (2017-era API, upstream 3.x features absent) vs. T2-proven plain-3.x-death on Android. The port is the only published, permissively licensed, Android-capable PDFBox line; its capabilities that matter (§F1/F2/F5) are proven below on ART.

## OW-11 — full swap surface (adopted engine)

| Surface element | Change |
|---|---|
| Seam file 1 | `core/pdfbox/.../PdfBoxDocumentSource.kt` — `org.apache.pdfbox.Loader.loadPDF` → `com.tom_roush.pdfbox.pdmodel.PDDocument.load(ByteArray)`; package imports swapped; engine KDoc |
| Seam file 2 | `core/pdfbox/.../PdfBoxDocument.kt` — imports only (`numberOfPages`/`mediaBox` map to 2.x getters; inheritance resolution verified) |
| Seam file 3 | `core/pdfbox/.../UriStreamOpener.kt` — KDoc only (module is an android library now) |
| Seam file 4 (build dependency) | `core/pdfbox/build.gradle.kts` — module Kotlin/JVM → **com.android.library** (AGP 8.13.2, Kotlin 2.3.21, compileSdk 37.2, minSdk 37); dep `org.apache.pdfbox:pdfbox:3.0.8` → **`com.tom-roush:pdfbox-android:2.0.27.0` (api)**; androidx.test for androidTest; `google()` repos in `core/settings.gradle.kts` (+ `:pdfbox-shims` include, INTEGRATION NOTE updated); new `core/gradle.properties` (useAndroidX — matches T1 root) |
| New module | `core/pdfbox-shims` (TEST-ONLY, plain Kotlin/JVM): minimal `android.util.Log` / `android.content.Context` / `android.content.res.AssetManager` / `android.graphics.{Path,PointF,RectF}` — the android surface the port touches on the engine path; wired only via `testImplementation`, never production; helper `PortShims` because framework android.jar shadows android.* at test-compile time |
| Fixtures | `core/pdfbox/src/fixtures/kotlin/` shared into test+androidTest: `TestPdfs` (hand-written, engine-independent; + `inheritedMediaBox()` OW-13, + `acroFormAllTypes()` 5-type form incl. radio /AP on/off states via new `objStream`) and `PortForms` (port-authored all-types generator, radio kids + appearance states) |
| Tests — JVM (16) | `PdfBoxDocumentSourceTest` (9, incl. OW-13), `EngineCapabilitySmokeTest` (2), `AcroFormAllFieldTypesTest` (4), `NoAwtSmokeTest` (1, **flipped per OW-12**), `PortTestInit`, `SmokeRunner` (isolated) |
| Tests — ART (4) | `AcroFormInstrumentedTest`: all-types READ, fill+editable export, flattened export, Type0 subset w/ port-bundled font; runs production init `PDFBoxResourceLoader.init(appContext)` with real framework + port AAR assets |
| Tools/evidence | `tools/pdfbox_port_assets.sh` (downloads AAR from Maven Central, sha256-pinned `30277f8…`, extracts assets → git-ignored `artifacts/`); `.gitignore` for harness outputs/artifacts/local.properties |
| Production integration requirement | App must call `PDFBoxResourceLoader.init(appContext)` once at startup (port loads standard-14 AFM/glyphlists via AssetManager) — documented on `PdfBoxDocumentSource` for T13/T14 wiring |

## T2's battery against the port (all green)

| # | T2 evidence item | Port result |
|---|---|---|
| 1 | Load/page count/MediaBox from hand-written PDFs | ✅ 9/9 source tests (incl. non-zero origin, replacement, failure modes, engine-authored round-trip) |
| 2 | AcroForm read/fill, appearance generation | ✅ JVM + ART |
| 3 | Export/save round-trip (values + /AP persist) | ✅ JVM + ART |
| 4 | Type0 embedding w/ subsetting | ✅ JVM (DejaVu: 5168 B vs 759720 B) + ART (port LiberationSans) |
| 5 | AWT independence (the T2 blocker) | ✅ **Isolated java.awt-blocked parentless loader runs the FULL path** (load→fill→export→Type0): `OK pages=1 fields=2 name=true checkbox=true subsetBytes=5508` — NoAwtSmokeTest now PROVES the path (OW-12); plain 3.0.8 died here at `PDDocument.<clinit>` |
| 6 | ~50 AWT classes on path | ✅ 0 (bytecode + runtime proof) |
| 7 | DEX/build on Android | ✅ superseded: real test APK dexed, installed, **executed on ART** (API 37 AVD), 4/4 in 1.092 s |
| 8 | Rendering (T3) | ⚠️ `PDFRenderer` remains AWT-based **even in the port** — T3 still must not plan on it (unchanged caveat) |

## AcroForm capability evidence (decisive for T5/T6/T9) — on ART (API 37 emulator)

| Capability | Result | Evidence |
|---|---|---|
| READ field names/types/values, 5 types (text/checkbox/radio/dropdown/signature), cross-author hand-written PDF | ✅ names {FullName, Agreed, Color, Salutation, SigField}, FT {Tx, Btn, Ch, Sig}, radio value "Red", combo "Mrs", 3 combo options | `allFiveFieldTypesParseWithCorrectNamesAndTypes` (ART + JVM) |
| Fill text | ✅ setValue + generated /AP | ART + JVM |
| Toggle checkbox | ✅ check() → on-state persists | ART + JVM |
| Select radio group option | ✅ setValue("Green") → selected export value persists | ART + JVM (3-kid group w/ appearance states) |
| Select dropdown | ✅ setValue("Mrs") → value list persists | ART + JVM |
| Signature field | ✅ parses as PDSignatureField type Sig, unsigned detectable (`getSignature()==null`); crypto signing NOT tested — T8/T9 scope | `signature field is detected` (JVM) + ART READ |
| Export mode 2 — editable (§F5) | ✅ re-read: 5 real fields, values persist, text /AP present | ART + JVM |
| Export mode 1 — flattened (§F5) | ✅ `PDAcroForm.flatten()`: re-read: 0 fields, 0 widget annotations, appearances baked into page resources (XObjects) | ART (real android.graphics.Path/RectF) + JVM (shims) |
| Type0/TrueType subsetting on Android | ✅ port-bundled LiberationSans subset ≪ source (asserted 1..<size; exact bytes in logcat) | ART |

**API quirks recorded (bind later lanes):** (a) `PDChoice.getValueAsString()` renders the value LIST as `Arrays.toString` → `"[Mrs]"` — T5 must read combo values via `getValue()`, not `valueAsString`; (b) 2.x field constructors auto-create a merged field+widget (`widgets.first()`), radio kids are manual COS with per-kid `/AP /D <</On …/Off …>>` states (PortForms shows the pattern); (c) `getFields()` returns a detached list — register fields via `setFields(...)`.

## Owed items

- **OW-11** ✅ closed (full swap surface documented above). **OW-12** ✅ closed (NoAwtSmokeTest flipped: full path in AWT-blocked isolated loader, green). **OW-13** ✅ closed (inherited-MediaBox fixture: parent `[20 30 320 430]` resolved via `getInheritableAttribute`, own-page box wins — `PdfBoxDocumentSourceTest.mediaBox is inherited…`, green).
- OW-1..OW-10: none owed to T2R; untouched.
- New caveat booked for T3: port's `PDFRenderer` is still AWT-based (same as T2 finding #8) — rendering lane must not plan on it.

## Summary (≤25 lines)

1. **Verdict: ADOPT** — `com.tom-roush:pdfbox-android:2.0.27.0` (Tom Roush port of Apache PDFBox 2.0.27, Apache-2.0, Maven Central). Only published, permissively licensed, Android-capable PDFBox line; maintenance mature/low-activity (last release 2023-01, not archived); alternatives: only 0–1★ private forks.
2. T2's blocker resolves cleanly: port bytecode carries **zero java.awt references in 902 classes** (own harmony shims); the re-flipped `NoAwtSmokeTest` (OW-12) runs the FULL engine path (load→AcroForm fill→export→Type0 subset) in a java.awt-blocked parentless classloader: `OK pages=1 fields=2 name=true checkbox=true subsetBytes=5508` — plain 3.0.8 died here at `PDDocument.<clinit>`.
3. Seam swapped (OW-11 surface above): 3 seam files (2 code, 1 KDoc) + module conversion Kotlin/JVM → com.android.library with `api("com.tom-roush:pdfbox-android:2.0.27.0")`, AGP 8.13.2/compileSdk 37.2/minSdk 37, google() in harness settings, useAndroidX gradle.properties; `:pdfbox-shims` added as TEST-ONLY android-surface provider (Log/Context/AssetManager/Path/PointF/RectF) — never production.
4. **JVM battery: 16/16 green**; **ART battery: 4/4 green** on AVD t2r_engine_a37 (API 37, 1.092 s) via the production init path (`PDFBoxResourceLoader.init(appContext)`, real framework AssetManager, port AAR assets); AVD shut down immediately (one AVD, 120-s boot budget, other lane's emulator untouched).
5. AcroForm evidence decisive for T5/T6/T9 (on ART): all 5 field types READ (names/types/values, cross-author hand-written fixture); fill text/checkbox/radio(3-kid group)/dropdown; **both §F5 export modes**: editable (fields stay real + /AP + values persist) and flattened (`acroForm.flatten()` → 0 fields, 0 widgets, baked page XObjects); signature field detected as unsigned Sig (crypto signing left to T8/T9); Type0 subsetting works on ART with port-bundled LiberationSans.
6. OW-11/OW-12/OW-13 closed in this commit; new caveat for T3: `PDFRenderer` remains AWT-based even in the port.
7. Fixtures: T0a still has no fixture commit → in-test fixtures (TestPdfs hand-written incl. stream objects for radio /AP states; PortForms port-authored); swap at merge. Reproducibility: `tools/pdfbox_port_assets.sh` (AAR sha256 `30277f8…`, assets git-ignored); heavy build once in this tree (plus incremental test runs).
8. Commit on `lane/t2r-port`: "T2R: engine port adopted" — RV-C review booked on the pinned SHA.
