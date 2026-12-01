# R-F2-DOCLOSE repair lane — step log

## START
- Base: 2b6a046 (branch lane/r-f2-doclose, worktree wt/rf2, checked out clean).
- Scope: T14R final-series finding F2 — every re-open after a BACK-release fails with
  Corrupt (on-device twice reproduced; logcat "DocumentEngine: cannot open document ...:
  Document already closed"). Deputy authorization: exec-14bea20a ("repair now").

## ROOT CAUSE (CORRECTED — review pass 1, loop 1 of 2)
- The lane-a2 diagnosis below (kept for the record) MISLOCATED the production double-close:
  `DocumentEngine.openWithOutcome` builds a FRESH `PdfBoxDocumentSource` per open
  (DocumentEngine.kt:67), so `PdfBoxDocumentSource.currentDocument` is ALWAYS null at
  `openDocument` entry — the a2 `runCatching` at PdfBoxDocumentSource.kt:84 is a NO-OP in
  production. (Lane-a2 text, superseded: RealDocumentSession.close() closes document.pdf
  directly while the source's currentDocument still references it; the next openDocument
  double-closed the stale handle. True only for SAME-SOURCE reuse, which production never does.)
- The REAL double-close: `AppGraph.releaseDocument()` (AppGraph.kt:459-462) closes the session
  and nulls its own reference but NEVER clears `DocumentEngine.current`. The next
  `openWithOutcome` loads the NEW document, then runs its own `close()`
  (DocumentEngine.kt:83 → :101 `current?.close()`) → `RealDocumentSession.close()` →
  `document.pdf.close()` (DocumentEngine.kt:158) a SECOND time on the STALE session →
  on-device the port throws "Document already closed" → the fresh open aborts → Corrupt.
  F2 would still reproduce on device with the a2 fix alone (review pass-1 P0).
- Fix (loop 1, chosen minimal + production-true): `RealDocumentSession.close()` is idempotent
  via a closed-flag (`AtomicBoolean.compareAndSet`) — the second close is a silent no-op,
  guarding the WHOLE release (renderer shutdown + descriptor + engine document), on every
  double-close caller. Chosen OVER clearing `DocumentEngine.current` in releaseDocument:
  engine-local (no shared-file AppGraph change), protects all callers (engine close,
  onDestroy, release), and the stale reference itself is benign — only the engine reads
  `DocumentEngine.current` (verified: no other reader in app/src/main). The a2
  `runCatching` at PdfBoxDocumentSource.kt:84 stays as harmless defense-in-depth for
  same-source reuse only, with an HONEST comment (fresh-source-per-open makes it a no-op
  in production).

## STEPS
1. [x] Read PdfBoxDocumentSource.kt + DocumentEngine.kt — root cause confirmed verbatim.
2. [x] a2 abort + tier finding (abort ledger #16): attempt a1 aborted harness-side; before that it
   found the JVM/Robolectric tier of the port's PDDocument.close is IDEMPOTENT — the double-close
   does NOT throw in this environment. The throw was proven ON-DEVICE (logcat
   "Document already closed", 12-01 10:23:25.086, acc3_a37, reports/t14r/capture_log.txt line 91).
   Strategy adjusted per restart brief: pin the FIX SEMANTICS, disclose the tier split honestly.
3. [x] Repair at PdfBoxDocumentSource.kt:84 (deputy exec-14bea20a): replacement cleanup now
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

## LOOP 1 (review pass 1 FAIL, P0/P1 + P2/P3 — fix on the pinned findings)
7. [x] Review pass 1 verdict accepted verbatim (loop 1 of 2): P0 — the a2 runCatching at
   PdfBoxDocumentSource.kt:84 is a NO-OP in production (fresh source per open, engine :66);
   the real double-close is the stale `DocumentEngine.current` (releaseDocument never
   clears it) being re-closed by the engine's own `close()` on the next open (:83 → :101 →
   DocumentEngine.kt:158). P1 — witnesses didn't exercise the production path. P2 —
   root-cause docs mislocate the double-close at line 73. P3 — abort-ledger mismatch.
8. [x] P0 FIX (DocumentEngine.kt): `RealDocumentSession.close()` idempotent — closed-flag
   `AtomicBoolean.compareAndSet` guards the whole release (renderer shutdown + pfd +
   engine document); second+ closes are silent no-ops. Honest comment at the engine's
   `close()` call site (:83) and an honest re-labelling of the retained a2 `runCatching`
   (PdfBoxDocumentSource.kt:84: defense-in-depth for same-source reuse only, NOT the
   production path). Fix choice defended above (step 8 ↔ ROOT CAUSE section): engine-local,
   production-true, protects every double-close caller, no shared-file AppGraph change.
9. [x] P1 WITNESSES REWRITTEN production-true (RF2DocloseWitnessTest, now 5 tests, Robolectric
   + PortAssetsShadow): W1 the F2 sequence on REAL production objects — `RealDocumentSession`
   over the real fixture (real engine document + real `ParcelFileDescriptor`, tile source via
   the documented T13 seam — no platform PdfRenderer in Robolectric) → releaseDocument-style
   close → the engine's stale-current close (the exact `current?.close()` invocation) → SILENT
   no-op; W2 the engine's own stale path (seeded stale `current`, `DocumentEngine.close()` no
   throw + clears); W3 fresh-source-per-open re-open after the F2 sequence opens CLEAN
   (pageCount + geometry identical, repeated cycle green) — the F2 symptom pin; W4/W5 pin the
   retained same-source tolerance (stale handle / normal close). Tier disclosure kept honest:
   the JVM tier still cannot reproduce the on-device throw (port's `PDDocument.close`
   idempotent here); the throw itself stays device-proven (logcat 12-01 10:23:25.086, acc3_a37).
10. [x] P2 DOCS CORRECTED: capture_log.txt root cause replaced with the corrected chain
    (original static read kept as superseded, evidence integrity); the wrong comment in
    PdfBoxDocumentSource.kt re-labelled; this step log's ROOT CAUSE section corrected.
    P3 ABORT-LEDGER FIXED: the LANE's a1 seat abort = ledger #16 (watchdog
    2026-12-01T10:56:36Z); the F2 REVIEW seat's a1 abort = ledger #17 (watchdog
    2026-12-01T11:20:07Z) — both stated distinctly in the witness KDoc; the lane a1
    tier finding is cited to #16 (the lane seat), not the review seat.
11. [x] Gates re-run GREEN: `./gradlew --offline :app:testDebugUnitTest :ui:testDebugUnitTest :ink:test`
    — 250 total (245 base + 5 witness), 0 failures/errors. Root `:app:assembleDebug`
    smoke GREEN (APK sha256 prefix 8185a364). Commit (explicit paths) + loop-1 report
    with pinned SHA.
