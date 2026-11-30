# Owed Items — PDF Signer

Findings from PASS_WITH_CHANGES verdicts (§11.2 pattern: merge with findings booked as owed at
the next seam touch). Each item names the owner lane and when it must close.

| ID | Source (pin) | Finding | Class | Owed by / when |
|---|---|---|---|---|
| OW-1 | REVIEW_T0b_contract.md (`1fd9dc2`) | `SignaturePlacement.scale` is relative to a "natural size" no declaration pins | P2 | T8 (store/placement) must pin the natural-size definition; T9 export must consume it |
| OW-2 | REVIEW_T0b_contract.md (`1fd9dc2`) | `Exporter.export(uri,state,mode)` carries no signature-store handle; T9 would need an out-of-band path | P2 | T9: extend the Exporter signature or document the store hand-over on the contract |
| OW-3 | REVIEW_T0b_contract.md (`1fd9dc2`) | Hoist-at-merge step deletes `core/.gitignore`; root `.gitignore` now EXISTS on main (T1 merge) but its `/build/` pattern is root-anchored and would NOT cover `core/build/` after the hoist; T0b report's old claim corrected | P2 | **Integration lane (Lane F), at hoist time**: extend the root `.gitignore` to cover `core/build/` (unanchored `build/` or explicit entry) |
| OW-4 | REVIEW_T0b_contract.md (`1fd9dc2`) | "Single surface matrix" is prose-only, no declarative anchor | P3 | T3/T4b: keep the surface as ONE view subtree; consider a contract-level anchor if it proves load-bearing |
| OW-10 | REVIEW_T4a_ink.md (`f1e9c69`) | Benchmark polish: `best` computed but unprinted; not JMH; µs-ASCII note under-evidenced (build already forces UTF-8; README says µs) | P3 | T4a follow-up polish (non-blocking); fix at next ink touch |
| OW-5 | REVIEW_T0b_contract.md (`1fd9dc2`) | `FreeTextItem` stores `fontSizePt` but not the resolved `family` — T9 cannot reproduce the resolved face | P3 | T9 export (F4 letter requires size only — non-blocking) |
| OW-6 | REVIEW_T0b_contract.md (`1fd9dc2`) | `SessionStore.load()` null conflates "empty" with "newer version" | P3 | T11 session implementation: use a sealed result type |
| OW-7 | REVIEW_T0b_contract.md (`1fd9dc2`) | `SessionMigration.migrate()` does not enforce `fromVersion+1` on its result | P3 | T11 session implementation: enforce and assert |
| OW-8 | RV-C T4a review (T4a `0e23743`) | "TouchSample.t is nanoseconds; Android MotionEvent.getHistoricalEventTime* returns MILLISECONDS — unconverted, the velocity filter gets wrong dt and thinning fails silently" | P2 | **T4b — CLOSED at the seam touch**: `DocumentSurface.harvest/addSample` converts `eventTimeMillis * 1_000_000L` exactly once at the input boundary (all historical + current samples); emulator draw test asserts the velocity-sensitive width ratio (2.49 user units) |
| OW-9 | RV-C T4a review (T4a `0e23743`) | "ink geometry is view-space px; the contract's InkStroke is PDF user-space (1/72") — conversion must be owned by the surface transform; StrokeGeometry carries colour but not baseWidth/page" | P2 | **T4b — CLOSED at the seam touch; re-anchored by the T4b-MERGE integration**: with a document attached, ink commit goes through the surface's ONE transform (`SurfaceTransform.screenToUserOnPage`, y-up PDF semantics, page-resolved — committed ink can never disagree with the tiles); `InkSurfaceTransform` is the detached-surface/test seam only; `InkStroke` carries `baseWidth` (user space) + `page`; drawing stays in view space; the connected test verifies mapped coordinates via an explicit non-identity transform (scale 0.5, offset 10/20) |

Design polish debts (from ESCALATION_T12.md, tracked separately): R2 before S06 acceptance;
R4 (S04/S04b rebalance) before their comparisons; R5 before velocity-preview comparisons;
R6 before T7/T8 acceptance; R7 before affected-screen comparisons.
| OW-11 | REVIEW_T2_engine.md (`1992867`) | Swap-surface wording: "3 files" omits the build dependency + tests in the swap surface | P3 | T2R wording when adopting the port; keep the seam description complete |
| OW-12 | REVIEW_T2_engine.md (`1992867`) | `NoAwtSmokeTest` flip is manual — the test goes RED on the port; it must be flipped to the full path-proof (`SmokeRunner` already encodes it) | P3 | **T2R at adoption**: flip the smoke test to the full path-proof |
| OW-13 | REVIEW_T2_engine.md (`1992867`) | The MediaBox-inheritance claim (`PDPage.getMediaBox()` resolves inheritance) is untested by any fixture | P3 | T2R or T3: add an inherited-MediaBox fixture (crop/media inheritance case) |
| OW-14 | REVIEW_T6_stage1.md (`5ed35ad`) | P3-1: report per-class counts transposed (15+8 vs XML 16+7, total 31) | P3 | T6 report polish at next font touch |
| OW-15 | REVIEW_T6_stage1.md (`5ed35ad`) | P3-2: `DeclaredFontStage` RESOLVED path does not guard `name!=null` (unreachable via parser, direct callers can hit it) | P3 | T6 stage 2: add the guard |
| OW-16 | REVIEW_T6_stage1.md (`5ed35ad`) | P3-3: later malformed `Tf` clobbers earlier valid size with null | P3 | T6 stage 2 (parser edge) |
| OW-17 | REVIEW_T6_stage1.md (`5ed35ad`) | P3-4: `family` is the raw /DA resource name (F1, Helv); no /DR→face mapping — stage 2/3/export must map names to faces | P3 | **T6 stages 2-3 + T9 export** (load-bearing for F2) |
| OW-18 | REVIEW_T6_stage1.md (`5ed35ad`) | P3-5: hand-off test asserts `partialFamily` only; no context-equality test; no test that the stage-3 stub throws | P3 | T6 stage 2 (test gaps) |
| OW-19 | REVIEW_T6_stage1.md (`5ed35ad`) | P3-6: `Token.Keyword` declared but never produced — dead subtype | P3 | T6 stage 2 (cleanup) |
| OW-20 | REVIEW_T2R_port.md (`3d51301`) | T2R.md says "Only dep: BouncyCastle 1.72" but the POM declares three artifacts (bcprov/bcpkix/bcutil) — wording | P3 | T2R report polish at next engine touch |
| OW-21 | REVIEW_T2R_port.md (`3d51301`) | The T3 caveat forbids the AWT PDFRenderer but never names the positive alternative — the T3 brief must explicitly steer to the platform `android.graphics.pdf.PdfRenderer` behind `TileSource` | P3 | **T3 brief** (binding when dispatching T3) |
| OW-22 | REVIEW_T0a_fixtures.md (`843a84e`) | **P2-1: form.pdf checkbox + radio are state-less** (no /V name, no /AS, no /AP, no /NeedAppearances) — filling silently no-ops, plain viewers render blank; checkForm() only counts types so nothing catches it | P2 | **T0a-fix lane (dispatched immediately in the free slot)**: add /AP + /AS + /V + NeedAppearances handling, regenerate, re-witness, amend sha256sum — must land before T5/T9 witnesses rely on it |
| OW-23 | REVIEW_T0a_fixtures.md (`843a84e`) | Missing /SigFlags in form.pdf | P3 | T0a-fix lane |
| OW-24 | REVIEW_T0a_fixtures.md (`843a84e`) | checkCurvedText() witness is compression-brittle | P3 | T0a-fix lane (robust witness) |
| OW-25 | REVIEW_T0a_fixtures.md (`843a84e`) | "6 PDFs" KDoc leftover (ruling A: 5) | P3 | T0a-fix lane |
| OW-26 | REVIEW_T0a_fixtures.md (`843a84e`) | Slight run/rect overlap in font-undeclared.pdf | P3 | T0a-fix lane |
| OW-27 | REVIEW_T0a_fixtures.md (`843a84e`) | No persisted cross-JVM hash log | P3 | T0a-fix lane (persist the hash log to reports/) |
| OW-28 | REVIEW_T4b_inkview.md (`7ae1482`) | `ACTION_CANCEL` clears the in-flight stroke without `invalidate()` — ghost pixels until next unrelated redraw | P3 | **T4b-MERGE**: invalidate fix landed (CANCEL drops the in-flight region and invalidates it); witness test still owed at next surface touch |
| OW-29 | REVIEW_T4b_inkview.md (`7ae1482`) | Stale KDoc in the capture helper still says "PixelCopy" (software capture is the actual path) | P3 | T3/surface polish |
| OW-30 | REVIEW_T4b_inkview.md (`7ae1482`) | Frame-pacing witness is software-vsync (every delta exactly 16.67 ms on swiftshader_indirect), not a hardware lock; the sound hot-path evidence is per-move cost (190 µs). Real-device 60 Hz feel remains the client's post-handover step | P3 | **T14 suite**: record the witness quality per duty D-N1-latency; real-device stays client-side per AGENTS release gate |
| OW-31 | REVIEW_T0a-fix.md (`b49fab4`) | Stale hash reference in reports/T0a.md (points at pre-fix hashes; needs the merge pointer) | P3 | T0a report polish at next fixture touch |
| OW-32 | REVIEW_T0a-fix.md (`b49fab4`) | Hash log uses a CWD-relative path (not repo-anchored) | P3 | Next fixture touch |
| OW-33 | REVIEW_T0a-fix.md (`b49fab4`) | Report wording on OW-24 slightly off vs. implementation | P3 | Next fixture touch |
| OW-34 | REVIEW_T0a-fix.md (`b49fab4`) | Fill round-trip witness covers only unCheck + radio→red (not the full type set) | P3 | T5/T9 witnesses extend the round-trip coverage |
| OW-35 | REVIEW_T0a-fix.md (`b49fab4`) | Staged deletion of a watchdog_log row found in the fixtures worktree — NOT committed; restored by the orchestrator (verified: main log intact, 63 rows) | P3 (closed) | Closed by restoration; log-integrity check noted |
| OW-36 | REVIEW_T5_forms.md (`7421d2e`) | Checkbox-synthesis NO-OP path untested — all checkbox fixtures at the SHA were /AP-less; the pre-existing-/AP checkbox (post-T0a-fix form.pdf, now on main) is the missing witness | P3 | Next :forms touch — re-run against the stateful form.pdf |
| OW-37 | REVIEW_T5_forms.md (`7421d2e`) | Dead elvis (`kidOn ?: OFF`) at PdfBoxFormEngine.kt:253 — compiler warning | P3 | Next :forms touch |
| OW-38 | REVIEW_T5_forms.md (`7421d2e`) | FillReceipt does not distinguish the Tf-less-DA raw-/V fallback from a normal deferral — T9 info gap | P3 | **T9 export** — extend FillReceipt before consuming |
| OW-39 | REVIEW_T6_stage23.md (`d849538`) | Stage-2 multi-column trap unfenced (single geometric metric, no reading-order/column guard) | P3 | Next :font touch — column guard or documented limitation |
| OW-40 | REVIEW_T6_stage23.md (`d849538`) | Rotated-page caveat documented but not runtime-guarded (silent mis-resolution risk) | P3 | T13/T14: surface-transform policy wiring; runtime guard at next :font touch |
| OW-41 | REVIEW_T6_stage23.md (`d849538`) | Rich stage-2/3 evidence (candidates, separations) dropped by resolve() — frozen contract carries only `stage` | P3 | Contract evolution decision at integration (versioned session schema hook exists) |
| OW-42 | REVIEW_T6_stage23.md (`d849538`) | candidateRuns=0 for null-fieldRect conflates "not inspected" with "0 usable" | P3 | Next :font touch (cosmetic) |
