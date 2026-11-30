# Duty Ledger — PDF Signer

Traceability per client ruling R31: every duty in a plan is enumerated here — duty, owning
lane, target file(s), the test that witnesses it, and the user-facing state that makes it
visible. A lane may be dispatched only if its brief quotes each of its ledger duties; reviews
verify against the ledger duty, not the brief's restatement of it. A FAIL-2 re-issue inherits
**all** surviving duties of the retired chain.

## Duties

| Duty ID | Duty | Owning task (lane) | Target file(s) | Witnessing test | User-facing state |
|---|---|---|---|---|---|
| D-F1-import | Open PDFs via system picker and receive `application/pdf` share intents | T2 (Lane A · core-pdf) | ✅ T13: S01 Open PDF → SAF picker; ACTION_VIEW/SEND wiring (AppGraph.handleIntent) | ✅ T13: on-device SAF picker → form.pdf loads (S02, Page 1 of 1); VIEW/SEND unit-witnessed | Document opens from both entry points |
| D-F1-multipage | Multi-page documents: fluid page turning, quick page jump | T3 (Lane A · core-pdf) | `app/src/main/java/de/ii/pdfsigner/ui/document/real/` (tile source + engine seam), `MainActivity.kt` (startup init + intent wiring) | ✅ T3 (`reports/T3.md`): Robolectric 53/53 unit (12 real-tile-source tests); ART 5/5 on multipage.pdf — fling turning, scrollToPage jump, software rasterization; emulator manual: indicator Page 1→2→5→6→2→1 of 6, host screenrecord frames pinned in artifacts/t3/ | User can leaf through and jump pages |
| D-F2-fields | All AcroForm types: text, checkbox, radio, dropdown; tap to fill/select | T5 (Lane C · forms) | ✅ T13 (wiring): app/…/ui/app/ (AppGraph field routing, S05 editors) | ✅ T13: unit battery over real form.pdf (AppInteractionModesTest) + on-device text fill; checkbox/radio/dropdown unit-witnessed | Each field type fills correctly |
| D-F2-sigfield | Tapping a signature field opens the pen directly | T5 (Lane C · forms) | ✅ T13: onFieldTapped → SurfaceLayer.activatePen wired to the real surface | ✅ T13: on-device tap on form.pdf signature → S03 pen sheet + penActive=true | Pen opens from sig field |
| D-F2-font | 3-stage font resolution: field declaration → surrounding text runs → heuristic fallback | T6 (Lane A · core-pdf) | TBD | Unit test with fixture PDFs (declared, undeclared, curved-text) | Filled text blends into the page |
| D-F3-pen | Velocity-sensitive freehand pen (finger), stroke width follows speed | T4 (Lane B · ink) | ✅ T13: pen armed via S03/S02, ink path committed into DocState | ✅ T13: on-device swipe → velocity-modulated stroke (session decode: w18.7→11.2 user-space widths) | Natural pen-like line |
| D-F3-styles | Pen colour and base thickness selectable | T4 (Lane B · ink) | ✅ T13: S03 sheet (swatches + slider → setPen) | ✅ T13: S03 sheet wired with real velocity preview through the production ink pipeline | User-chosen line appearance |
| D-F3-store | Save one signature; insert later by tap; move/rescale before finalizing | T8 (Lane C · forms) | ✅ T13: capture surface (S04) → store → S04b placement via SignaturePlacementInput | ✅ T13: on-device capture→store (signature.sig)→tap insert→drag→Done→placement committed (OW-61 clamp live) | Saved signature placed anywhere |
| D-F4-freetext | Free text anywhere on page; default size from surrounding text; user-adjustable | T7 (Lane C · forms) | ✅ T13: Text pill → tap-to-place via FreeTextEngine; S06 edit/resize | ✅ T13: on-device tap→S06 (real 11 pt stage-2 default, Helvetica)→typed text committed to the session | Typed text sits on the page |
| D-F5-export-flat | Export as flattened final PDF | T9 (Lane D · export; ✅ module engine green — `core/export/`, 11/11 JVM battery incl. 4 flatten witnesses, reports/T9.md; on-device wiring owed by T13) | `core/export/` (PdfBoxExporter, PageContentBaker, flatten path) | Unit: :export battery — form.pdf flattened: 0 fields, 0 widgets, values extractable from page content; multipage bake routing; OW-38 keep/skip/mark (4/4 green). ✅ T13: on-device — flattened export saved + reopened: baked value + baked ink in page content, 0 widgets | Final PDF opens anywhere |
| D-F5-export-form | Export as PDF with editable form fields (ink + free text as annotations) | T9 (Lane D · export; ✅ module engine green — `core/export/`, 11/11 JVM battery incl. 7 editable witnesses, reports/T9.md; on-device wiring owed by T13) | `core/export/` (PdfBoxExporter, RawCosAnnotations, SignatureInkProvider) | Unit: :export battery — widgets + /V + /AS + /AP persist over save+reload (OW-54), ink /InkList exact round-trip, free text /FreeText + /AP, OW-1 scale semantics (7/7 green). ✅ T13: both modes wired through SaveShareEngine (S07); editable mode unit-witnessed at the T10 wallclock gate | Prefilled editable PDF |
| D-F5-share | Save to storage and share out via system share sheet | T10 (Lane D · export; ✅ module engine green — `app/src/main/java/de/ii/pdfsigner/saveshare/` (SAF save, share sender, SaveShareEngine facade), 11/11 Robolectric witnesses incl. the wallclock T10 gate (both modes: SAF write → reopen via production ingestion → flattened no-widgets / editable /V+/AS+/AP), reports/T10.md; on-device wiring owed by T13) | `app/src/main/java/de/ii/pdfsigner/saveshare/` (SafSave, ShareSender, SaveShareEngine, ExportNaming), `app/src/main/AndroidManifest.xml` (additive FileProvider), `app/src/main/res/xml/file_paths.xml` | Unit (Robolectric): both modes exported → saved via real ContentResolver stack → reopened via PdfBoxDocumentSource (flattened: 0 fields/widgets, values baked+extractable; editable: widgets + /V + /AS + persistent /AP); sha256 write round-trip; re-save overwrite ("wt") + persistable permission; share-intent contract (ACTION_SEND, application/pdf, EXTRA_STREAM, FLAG_GRANT_READ_URI_PERMISSION); file_paths.xml ↔ staging-dir agreement; permissions audit (0 uses-permission, no INTERNET). ✅ T13: on-device save+share out — S07 → SAF save (Downloads/form-signed.pdf) → system share sheet via runtime FileProvider → staging cleaned (OW-73) | Document leaves the app |
| D-F6-session | No state loss through navigation or app suspension | T11 (Lane F · session; ✅ module engine green — `core/session/`, 25/25 unit tests, reports/T11.md; on-device wiring owed by T13) | `core/session/` (module engine: SessionStoreImpl, PssCodec, LoadResult, SessionStorage); `app/` (T13 wiring) | Unit: :session round-trip of every model, LoadResult semantics, migration chain n→n+2 + refusals, cold-restart at storage seam (25/25 green). ✅ T13: on-device — suspend/resume + COLD process restart ×3 (force-stop → launcher): all inputs restored, session byte-identical (artifacts/t13/ondevice) | Work in progress survives |
| D-N1-latency | Responsiveness: immediate-feeling interactions; frame drops/input lag are defects | T4 (benchmark) + T14 (suite) | TBD | Ink prototype benchmark + frame pacing measurements | Snappy feel |
| D-N7-permissions | Minimal permission set, **no network permission at all** | T1 (seed, ✅ witnessed: merged manifest has no INTERNET, no dangerous permissions — only app-private signature-protected DYNAMIC_RECEIVER from androidx core) + T14 (verify) | `app/src/main/AndroidManifest.xml` | Build check: merged manifest contains no INTERNET | App asks for (almost) nothing |
| D-DELIVERY | First validated candidate delivered by direct SMTP to ts@ii.de (MIME attachment, ≤3 attempts, response codes logged) | Orchestrator, after T15 | TBD | Delivery report with SMTP codes | Client receives the APK |

## Status log

- 2026-11-29: Ledger created at kickoff.
- 2026-11-29: Lanes filled from `docs/PLAN_CONSOLIDATED.md` (planner seat sa-9810c9f4);
  target-file column to be filled by each lane brief (briefs must quote their ledger duties
  verbatim).
- 2026-11-29: CD-25-64 deputy decision for T0a: the five explicitly enumerated fixture PDFs
  are authoritative; `done_when`'s "6 PDFs" is a counting slip. Deliver five PDFs plus the
  sha256 list and note the discrepancy in the T0a report (advisory option A).
- 2026-11-30: T9 filled its two duty rows (target files + witnessing tests, module engine
  green on the JVM tier; emulator checks stay with the T13 wiring). OW-1/OW-2/OW-5/OW-38/OW-54
  closed in docs/OWED_ITEMS.md (see reports/T9.md for the OW-38 decision evidence).
- 2026-11-30: CD-25-64 deputy harness-abort ruling: one same-route fresh-seat retry; no
  synthetic probe; one bounded harness/provider-log correlation attempt. Stop the affected
  lane if its retry also aborts; pause new dispatches and re-plan at ≥3 aborts in any rolling
  10 seat starts. Applied to T10-a2 and future watchdog/dispatch handling.
- 2026-11-30 07:01 UTC: CD-25-64 deputy ruling for S05 F6 selects Option A: rebuild the
  per-field sheet as the accepted master's unified three-group editor (text, size, colour;
  top 430 dp). Folded into the running S04/S05/S06 repair round; acceptance requires a
  whole-screen comparison beside the master.
