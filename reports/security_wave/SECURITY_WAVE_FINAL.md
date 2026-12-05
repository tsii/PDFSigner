# Security Fix Wave — final verification report

**Date:** 2026-12-05 · **Scope:** F-01, F-02, F-06, F-07 only (F-03 rejected; F-04/F-05/F-08/F-09/F-10 out of scope) · **Merged tree:** main.

## Code / review disposition

| Finding | Merge | Review | Production effect |
|---|---|---|---|
| F-01 PDF bounds | `d051bbb` | PASS | 128-MiB source limit, 1,000-page cap, PDFBox 32-MiB RAM / 256-MiB scratch, metadata preflight, OOM/StackOverflow -> corrupt, PFD/source cleanup, restore disarm. |
| F-06 logging | `b901dac` + `54ceb7e` | PASS / PASS_WITH_CHANGES (no P0/P1) | `AppLog` facade; release no-op with lazy-message gating; fixed event names and throwable class names only; direct `Log.*` source guard; FR15 release-witness silence. |
| F-02 save target | `6b15e91` | PASS (incl. rebase) | Versioned save-target store bound to exact document URI; atomic writes; fail-closed parsing; no restore of bare targets; A->B no-write witness. |
| F-07 share cleanup | `efb8b35` | PASS_WITH_CHANGES (no P0/P1) | UUID-isolated `cache/share/` directories; canonical containment; fail-closed cleanup at startup and both chooser callbacks. |
| F2 test isolation | `8635085` | PASS_WITH_CHANGES | FR harnesses run in dedicated debug/release forks; all tests retained, order dependence removed. |
| Ink test band | `c576f5f` | PASS | Test limit derives from the production FR-6 1.90 width curve; baseline-identical failure proved on e641cda. |

F-03 is expressly rejected (`docs/security/DISPOSITION_2026-12-04.md`): no FLAG_SECURE, recents or touch-filter change was made.

## JVM / build gates (main)

- All module test tasks, `:app:testDebugUnitTest` 356/0, `:app:frHarnessTest` 10/0, `:app:testReleaseUnitTest` 356/0, `:app:frHarnessReleaseTest` 10/0, `assembleDebugAndroidTest`, `assembleRelease`: **EXIT=0** with `--rerun-tasks`.
- Release APK: `app/build/outputs/apk/release/app-release-unsigned.apk`, 35,425,644 bytes, sha256 `27920ee6d8169a1c66bb7535c621dd117713e738fe8a6253e7e97a93312d333a`.
- Evidence: `build/final_modules.log`, `build/final_app_debug.log`, `build/final_app_release.log`, `build/final_assemble_release.log`, `build/final_security_gates.out`.

## Emulator instrumentation (emulator-5560, acc3_a37, native 1236x2748/480)

- `:app:connectedDebugAndroidTest` **9/9 PASS**, `:pdfbox:connectedDebugAndroidTest` **4/4 PASS** (final logs `app_connected_final.log`, `pdfbox_connected_final.log`).
- Includes `ShareFileProviderInstrumentedTest` (nested FileProvider payload/read-back), `Fr15NativeCanaryInstrumentedTest`, `RealTileSourceInstrumentedTest`, multipage and ink witnesses.
- Emulator-only stabilisation, not app code: AVD 4 GiB RAM / 2 GiB data; `-feature -GLDMA -GLDMA2`; persistent framework resource `config_disableTaskSnapshots=true` to avoid the goldfish `TaskSnapshotConvertUtil` `hasReadColorBufferDma` system_server abort. Verified true after reboot; native resolution restored before the final run. Details in `CONNECTED_TESTS_FINAL.md`.

## Release canaries (signed release APK)

Signed release sha256 `e8c40d6107c98a21354f2fd5c0bdd47458aa4f17aa978682c6d9d00383e6aa74` (debug-keystore signature for the disposable test install).

- Valid AcroForm `Alice-contract.pdf` with field `secretField`: opened; zero forbidden literals in PID log.
- Malformed `attackerControlledParserToken.pdf`: generic "Could not open the document" UX, no crash, zero forbidden literals.
- Release PID logs: zero `Alice-contract`, `secretField`, `attackerControlledParserToken`, `content://`, `file://`, `FR15TileRender`, `FR15TileAudit`.
- Debug control: 12 `FR15TileRender` and one `FR15TileAudit` line; all canary literals absent.
- Field text entry was not triggered because the fixture exposed no editable field; no field-failure claim is made. The log assertion for the exercised field tap is clean.
- Evidence: `canary/RELEASE_CANARY.md`, `canary/release_summary.json`, logs, UI dumps and screenshots.

## Release save / share / restore smoke

- A -> save `A-target.pdf`; B -> save: **SAF picker reopened**, B did not reuse A's target; A remained byte-identical (`cmp` exit 0). A sha256 `57e38bda7e2479878852ce908d174d58d2d166daf2e67302dbae11bb81754caf` (3,679 B); B sha256 `769cd2e7c1fd1650048321704a08676b28746925adfece595d07382655ddc9f9` (3,709 B).
- Share: real chooser with `B-signed.pdf`, PDF Signer/Bluetooth/Print targets; app PID survived.
- Cold restore after emulator reboot: restored `B.pdf`, page 1 of 1, stable PID.
- Release logs: zero requested filename/URI/FR15/canary tokens.
- A pre-existing System UI crash dialog was dismissed before the A flow; the app flow itself remained stable. No product-source change resulted.
- Evidence: `smoke/SAVE_SHARE_RESTORE.md` and adjacent logs/UI dumps/screenshots.

## Conclusion

All in-scope security fixes are merged, reviewed, JVM/build-green and emulator-validated, including release logcat canaries, A->B save-target isolation, share chooser and cold restore. No known in-scope security blocker remains. R3 store screenshots remain a separate deliverable and are not claimed by this report.
