# Owed Items — PDF Signer

Findings from PASS_WITH_CHANGES verdicts (§11.2 pattern: merge with findings booked as owed at
the next seam touch). Each item names the owner lane and when it must close.

| ID | Source (pin) | Finding | Class | Owed by / when |
|---|---|---|---|---|
| OW-1 | REVIEW_T0b_contract.md (`1fd9dc2`) | `SignaturePlacement.scale` is relative to a "natural size" no declaration pins | P2 | T8 (store/placement) must pin the natural-size definition; T9 export must consume it |
| OW-2 | REVIEW_T0b_contract.md (`1fd9dc2`) | `Exporter.export(uri,state,mode)` carries no signature-store handle; T9 would need an out-of-band path | P2 | T9: extend the Exporter signature or document the store hand-over on the contract |
| OW-3 | REVIEW_T0b_contract.md (`1fd9dc2`) | Hoist-at-merge step deletes `core/.gitignore`; root `.gitignore` now EXISTS on main (T1 merge) but its `/build/` pattern is root-anchored and would NOT cover `core/build/` after the hoist; T0b report's old claim corrected | P2 | **Integration lane (Lane F), at hoist time**: extend the root `.gitignore` to cover `core/build/` (unanchored `build/` or explicit entry) |
| OW-4 | REVIEW_T0b_contract.md (`1fd9dc2`) | "Single surface matrix" is prose-only, no declarative anchor | P3 | T3/T4b: keep the surface as ONE view subtree; consider a contract-level anchor if it proves load-bearing |
| OW-5 | REVIEW_T0b_contract.md (`1fd9dc2`) | `FreeTextItem` stores `fontSizePt` but not the resolved `family` — T9 cannot reproduce the resolved face | P3 | T9 export (F4 letter requires size only — non-blocking) |
| OW-6 | REVIEW_T0b_contract.md (`1fd9dc2`) | `SessionStore.load()` null conflates "empty" with "newer version" | P3 | T11 session implementation: use a sealed result type |
| OW-7 | REVIEW_T0b_contract.md (`1fd9dc2`) | `SessionMigration.migrate()` does not enforce `fromVersion+1` on its result | P3 | T11 session implementation: enforce and assert |
| OW-8 | RV-C T4a review (T4a `0e23743`) | "TouchSample.t is nanoseconds; Android MotionEvent.getHistoricalEventTime* returns MILLISECONDS — unconverted, the velocity filter gets wrong dt and thinning fails silently" | P2 | **T4b — CLOSED at the seam touch**: `DocumentSurface.harvest/addSample` converts `eventTimeMillis * 1_000_000L` exactly once at the input boundary (all historical + current samples); emulator draw test asserts the velocity-sensitive width ratio (2.49 user units) |
| OW-9 | RV-C T4a review (T4a `0e23743`) | "ink geometry is view-space px; the contract's InkStroke is PDF user-space (1/72") — conversion must be owned by the surface transform; StrokeGeometry carries colour but not baseWidth/page" | P2 | **T4b — CLOSED at the seam touch**: `InkSurfaceTransform` (view→user-space, uniform scale + offset) is the single conversion, owned by `DocumentSurface.commitStroke`; `InkStroke` carries `baseWidth` (user space) + `page`; drawing stays in view space; test verifies mapped coordinates via an explicit non-identity transform (scale 0.5, offset 10/20) |

Design polish debts (from ESCALATION_T12.md, tracked separately): R2 before S06 acceptance;
R4 (S04/S04b rebalance) before their comparisons; R5 before velocity-preview comparisons;
R6 before T7/T8 acceptance; R7 before affected-screen comparisons.
