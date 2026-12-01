# R-F2-DOCLOSE repair lane — step log

## START
- Base: 2b6a046 (branch lane/r-f2-doclose, worktree wt/rf2, checked out clean).
- Scope: T14R final-series finding F2 — every re-open after a BACK-release fails with
  Corrupt (on-device twice reproduced; logcat "DocumentEngine: cannot open document ...:
  Document already closed"). Deputy authorization: exec-14bea20a ("repair now").

## ROOT CAUSE (verified against source)
- `RealDocumentSession.close()` (app/.../real/DocumentEngine.kt:125-136) closes
  `document.pdf` directly, but leaves `PdfBoxDocumentSource.currentDocument`
  (core/pdfbox/.../PdfBoxDocumentSource.kt:46) referencing that CLOSED document.
- Next `openDocument()` (line 73) calls `currentDocument?.pdf?.close()` → double close
  of the old document → pdfbox throws "Document already closed" → the open aborts →
  classified Corrupt.

## STEPS
1. [x] Read PdfBoxDocumentSource.kt + DocumentEngine.kt — root cause confirmed verbatim.
2. [x] a2 abort + tier finding (abort ledger #16): attempt a1 aborted harness-side; before that it
   found the JVM/Robolectric tier of the port's PDDocument.close is IDEMPOTENT — the double-close
   does NOT throw in this environment. The throw was proven ON-DEVICE (logcat
   "Document already closed", 12-01 10:23:25.086, acc3_a37, reports/t14r/capture_log.txt line 91).
   Strategy adjusted per restart brief: pin the FIX SEMANTICS, disclose the tier split honestly.
3. [x] Repair at PdfBoxDocumentSource.kt:73 (deputy exec-14bea20a): replacement cleanup now
   `runCatching { currentDocument?.pdf?.close() }` — tolerant of an already-closed previous
   document; comment cites exec-14bea20a + the on-device logcat evidence. No other source changes.
4. [x] Witness `app/src/test/java/de/ii/pdfsigner/RF2DocloseWitnessTest.kt` (3 tests, tier split
   disclosed in KDoc): W1 open → direct `pdf.close()` (RealDocumentSession simulation) → re-open SAME
   uri COMPLETES (pageCount correct, current re-keyed) = regression pin for the tolerant close;
   W2 normal `source.close()` → re-open green (ownership model unchanged); W3 repeated cycle green.
   Evidence file reports/t14r/capture_log.txt fast-forwarded to the committed main version
   (b592c87) so the citation resolves inside the lane.
5. [x] Gates: `./gradlew --offline :app:testDebugUnitTest :ui:testDebugUnitTest :core:test :ink:test`
   GREEN — 248 total (245 + 3 witness), 0 failures/errors; :core:test NO-SOURCE. Root
   `:app:assembleDebug` smoke GREEN (APK sha256 prefix bb1f97043a6d3d09).
6. [x] Commit (explicit paths) + final report with pinned SHA.
