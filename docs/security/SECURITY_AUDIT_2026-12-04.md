# PDF Signer Security Audit (2026-12-04)

Auditor seat: independent security review (attempt 2). Read-only static review of the repository at HEAD on 2026-12-05 UTC. No builds, no dynamic testing.

## Executive summary
PDF Signer has a small attack surface. It has no network permission, the FileProvider is not exported and covers only `cache/share/`, `allowBackup=false` is set, and the session/signature decoders bound their counts. No secrets were found in tracked files.
The main risk is **untrusted-PDF resource exhaustion**. Any app or browser can hand over a PDF. The app reads the whole file into heap and parses it with PdfBox using no size or memory limits (F-01, Medium).
Other findings: the persisted save target is reused across documents, which can cause a silent overwrite (F-02, Medium, needs dynamic confirmation). The app has no FLAG_SECURE or tapjacking protection on a signing UI (F-03, Low). R8 is off in release (F-04, Low). No Gradle dependency verification is set up (F-05, Low). Document URIs and errors go to logcat (F-06, Low). Share staging files are not cleaned up (F-07, Low). The debug-only exported test activity is noted (F-08, Info).
Counts: Critical 0 · High 0 · Medium 2 · Low 5 · Info 3.

## Scope and method
- Scope: `app/` (manifest, build, proguard, main sources), `core/{core,pdfbox,session,export,font}`, `gradle/`, `settings.gradle.kts`, `tools/`. Not reviewed in depth: `ui/`, `ink/`, `core/forms`, `core/freetext`, the vendored `pdfbox-android` internals, and the `wt/`/`fixtures/` trees.
- Method: manual reading plus `rg`/`grep` sweeps for intents, URI handling, logging, file I/O, crypto/network, and secret patterns. Each finding is graded Confirmed (code evidence) or Hypothesis (needs a dynamic check).

## Attack-surface map
| Entry | Trust | Path |
|---|---|---|
| Launcher / `ACTION_VIEW` (content, file, `application/pdf`, BROWSABLE) | untrusted caller + untrusted bytes | `MainActivity` (exported, singleTask) → `AppGraph.handleIntent` → `DocumentOpener` → `PdfBoxDocumentSource.openDocument` + `PdfRenderer` |
| `ACTION_SEND` `EXTRA_STREAM` | same | same |
| SAF open/create pickers | user-chosen | `OpenPdfPickerContract`, `SafSave` (`"wt"`) |
| Share-out | outbound grant | `ShareSender` → FileProvider `cache/share/` |
| Private files | app sandbox | `files/session.pss`, `signature.sig`, `save_target.txt` |
| Build/supply chain | developer | Gradle wrapper 9.5.1, google()/mavenCentral(), `tools/*.sh`, `tools/smtp_delivery.py` |

## Findings

### Medium

**F-01 Unbounded in-memory load and parse of untrusted PDFs (DoS/OOM). Confirmed.**
- Evidence: `core/pdfbox/.../PdfBoxDocumentSource.kt:64` `opener.open(uri).use { it.readBytes() }`, `:69` `PDDocument.load(bytes)` (main-memory only; the KDoc at :37-39 admits it). `DocumentEngine.kt:63-74` parses every page's MediaBox up front. `PdfRendererTileSource.kt:307` allocates an `ARGB_8888` bitmap per tile. Manifest `:42-57` lets any app or BROWSABLE link deliver a PDF.
- Scenario: a malicious page or app hands over a multi-GB file, a Flate decompression bomb, or a deeply nested or self-referencing object graph. The `doc-open` thread then OOMs and the process crashes. The crash recurs if WIP restore reopens the same URI on cold start (`restoreOnLaunch`, AppGraph.kt:373-377), which can cause a crash loop until data is cleared.
- Remediation: check the size before `readBytes`, using `OpenableColumns.SIZE` and a hard cap of e.g. 100-200 MiB. Use `PDDocument.load(file/stream, MemoryUsageSetting.setupMixed(maxMain, maxStorage))` with a temp file in `cacheDir`. Catch `OutOfMemoryError`/`StackOverflowError` in the open path and map them to Corrupt. Cap the page count. Clear the pending restore before reopening, so a crash disarms the next auto-restore.

**F-02 Persisted save target is not bound to its document (silent overwrite). Hypothesis (code-confirmed path, not run).**
- Evidence: `AppGraph.kt:399-405` restores `save_target.txt` on **every** `onOpened`, with no check against the restored document URI. It is written at `:708` and `:1701` and deleted only at `:569`/`:1703`. `SafSave.restoreSavedTarget` (`SafSave.kt:49-51`) accepts any URI.
- Scenario: the user saves document A to `A-signed.pdf`, then opens document B through `ACTION_VIEW` before any `saveSession` rewrites the file. "Save" (re-save without picker) then truncates and writes B's content into A's destination (`"wt"`). This is an integrity/data-loss issue. A third party could trigger it by handing over a PDF at the right moment.
- Remediation: store `(documentUri, targetUri)` together and restore only when the URIs match. Clear the in-memory target in `onOpened`. Add a unit witness.

### Low

**F-03 No screenshot/recents or tapjacking protection on a signing UI. Confirmed (absence).**
- Evidence: no `FLAG_SECURE`, `setRecentsScreenshotEnabled`, `filterTouchesWhenObscured` or `setHideOverlayWindows` anywhere in `app/src/main` or `ui/` (grep empty).
- Impact: document content and the drawn signature show up in the recents thumbnail and in screenshots/screen recordings. An overlay app could trick taps during "place signature"/"save". GrapheneOS reduces overlay risk, but the app should not rely on that.
- Remediation: `setRecentsScreenshotEnabled(false)` (API 33+) as the default, with FLAG_SECURE optional and user-controlled. `setHideOverlayWindows(true)` (needs `HIDE_OVERLAY_WINDOWS`, a normal permission, which conflicts with the zero-permission policy, so this needs a decision) or `filterTouchesWhenObscured` on the confirm and save actions.

**F-04 R8/minification disabled for release. Confirmed.** `app/build.gradle.kts:34-41` sets `isMinifyEnabled = false`. Impact: larger APK, dead PdfBox code (including unused parsers and features) stays reachable for reflection, and reverse engineering is easier. Remediation: enable R8 with PdfBox keep rules and test on the emulator gate.

**F-05 No dependency verification or locking. Confirmed.** There is no `gradle/verification-metadata.xml` and no lockfiles. `gradle-wrapper.properties` has no `distributionSha256Sum` (`validateDistributionUrl=true` only checks the URL). Three `gradle-wrapper.jar` files are committed (`gradle/`, `core/gradle/`, `fixtures/gradle/`). Versions are pinned (e.g. `pdfbox-android:2.0.27.0`, `core/pdfbox/build.gradle.kts:71`), and `RepositoriesMode.FAIL_ON_PROJECT_REPOS` is a good control. Remediation: `--write-verification-metadata sha256`, `distributionSha256Sum`, verify the wrapper jars against the official checksums (gradle/wrapper-validation), and add an OWASP/OSV scan. PdfBox 2.0.27 upstream has known DoS CVEs fixed in later 2.0.x versions. The port's lag needs tracking.

**F-06 Document URIs and parser messages logged to logcat. Confirmed.** `DocumentEngine.kt:88` (URI plus exception message), `SafSave.kt:85` (target URI), `AppGraph.kt:404,672,715,1415` (field qualified name), `PdfRendererTileSource.kt:230,296,338`, `Fr15TileLog.kt:86,99` (`Log.i` on every render). Impact: file names and paths, which can be personal, and attacker-controlled strings from PDF exceptions reach logs that are readable via adb and bug reports. Remediation: strip release logs (R8 `-assumenosideeffects` on `Log`) or gate them on `BuildConfig.DEBUG`, and redact URIs.

**F-07 Share staging copies not cleaned up; name derived from document. Confirmed (partial).** `ShareSender.kt:56-57` writes the signed PDF to `cache/share/<name>.pdf`. `clearStaged()` (`:66`) has **no production caller** (grep shows only KDoc references). Signed documents therefore stay in cache until the OS evicts them. The FileProvider scope is the whole `share/` directory, so any later grant exposes only that file's URI, but stale copies stay on disk. The name is the sanitised display name (`ExportNaming.kt:135-137` removes `/\:*?"<>|`). `File(stageDir, name)` with a pure `..` name is not removed by sanitize: `".."` + `.pdf` → `"...pdf"`, so it is harmless. Remediation: call `clearStaged()` when the chooser result returns and on app start, and use a random subdirectory per share.

### Info
- **F-08** The debug manifest exports `InkTestActivity` (`app/src/debug/AndroidManifest.xml`). This is debug only. Make sure release APKs are built from `release` and are never debuggable.
- **F-09** Free text is written with standard-14 Type1 fonts via `showText` (`PageContentBaker.kt:102-106`). PdfBox encodes text as a string operand, so content-stream injection is not possible. Characters outside WinAnsi throw `IllegalArgumentException`. This is a robustness issue that `AppGraph.kt:672` handles as "export failed". Recommend validating or replacing the text before export, with a clear user message.
- **F-10** `tools/smtp_delivery.py` speaks plain SMTP on port 25 to a fixed default host, without STARTTLS or AUTH (`:58-61,180-181`). It is an internal delivery tool and not shipped, but attachments (APKs) travel unencrypted and without integrity protection. Publish SHA-256 sums out of band. `tools/pdfbox_port_assets.sh:23` downloads over HTTPS and records the SHA-256 but does not **compare it against a pinned value** on first download (it is trust-on-first-use).

## Checked and clean
- No `<uses-permission>` entries, and no network code in app/core (no `HttpURLConnection`/OkHttp/sockets). The zero-INTERNET claim holds for the merged sources reviewed. Library manifests could still merge permissions, so check the merged manifest.
- `allowBackup="false"`. On API 37, `dataExtractionRules` is not set but backup is off. Device-to-device transfer is also governed by `allowBackup=false` for apps targeting 31+.
- FileProvider: `exported=false`, `grantUriPermissions`, a single `cache-path share/`.
- Intake: `file://` is declared in the filter, but `StrictMode`/`FileUriExposed` applies and reads go through `ContentResolver`. A `file://` URI to app-private files, which would be intent redirection, is still parsed with the app's own UID. **Residual risk:** a hostile app could send `file:///data/data/de.ii.pdfsigner/files/session.pss`. The app would try to parse it as a PDF and fail (Corrupt), so the data is not disclosed back. Recommend removing `file` from the filter.
- Persistable grants are taken only when offered (`AppGraph.kt:419-426`), and read-only.
- `session.pss`: negative and over-remaining counts and lengths are refused (`PssCodec.kt:468-487`), finite-float checks run, the payload is versioned, writes are atomic (temp + rename). `signature.sig`: caps of 10 000 strokes and 100 000 points per stroke (`SignatureStore.kt:109-110,165`). These files live in private `filesDir`, so there is no symlink exposure from other apps. There is no integrity MAC, which is acceptable under the app-sandbox threat model.
- Tile cache is bounded (128 MiB surface, 32 MiB providers, `TileCache.kt:15-21`).
- No secrets, keys or keystores are tracked. Secret-pattern grep was clean. `local.properties` exists but is untracked.
- No signing config in the repo (good: release signing stays external).

## Residual unknowns
- Behaviour of pdfbox-android 2.0.27 on hostile inputs (deep recursion, JBIG2/JPX decoders) and of the platform `PdfRenderer` (pdfium) was not fuzzed.
- The merged release manifest and the dependency tree were not produced, because builds were out of scope.
- GrapheneOS-only behaviours: overlay restrictions, storage scopes, and exploit-protection compatibility with `PdfRenderer` were not tested on device.
- `ui/`, `core/forms`, `core/freetext` were only partially reviewed. AcroForm JavaScript/actions are not executed (no JS engine was found), but this was not exhaustively traced.

## Remediation roadmap
1. Next release: F-01 (size cap + MemoryUsageSetting + OOM catch + restore crash-loop breaker), F-02 (bind target to document).
2. Before public release: F-03, F-06 (strip logs), F-07 (clear staging), remove the `file` scheme from the VIEW filter.
3. Hardening backlog: F-04 R8, F-05 dependency verification + wrapper checksum + CVE scan, pdfbox version review, fuzzing harness for the open path, F-09/F-10.

## Evidence appendix
- `app/src/main/AndroidManifest.xml:13-75` application, activity filters, provider
- `app/src/main/res/xml/file_paths.xml:97-100` (single cache-path)
- `app/build.gradle.kts:34-41` minify off
- `core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxDocumentSource.kt:37-39,64,69`
- `app/src/main/java/de/ii/pdfsigner/ui/document/real/DocumentEngine.kt:63-90`
- `app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt:293,358-377,399-426,569,708,1701`
- `app/src/main/java/de/ii/pdfsigner/saveshare/{ShareSender.kt:56-68,SafSave.kt:49-51,85,106,ExportNaming.kt:135-137}`
- `core/session/src/main/kotlin/de/ii/pdfsigner/session/PssCodec.kt:444-487`
- `app/src/main/java/de/ii/pdfsigner/ui/document/signature/SignatureStore.kt:109-110,165,275`
- `core/export/src/main/kotlin/de/ii/pdfsigner/export/PageContentBaker.kt:99-107`
- `gradle/wrapper/gradle-wrapper.properties` (no distributionSha256Sum); `settings.gradle.kts` (FAIL_ON_PROJECT_REPOS)
- `tools/pdfbox_port_assets.sh:18-40`, `tools/smtp_delivery.py:58-61,180-185`
