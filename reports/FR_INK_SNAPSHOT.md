# FR-INK-SNAPSHOT — per-placement ink snapshots (FR-3)

Lane: L1 of chain exec-9cd04a49. Worktree `wt/fr1`, branch `lane/fr-ink-snapshot`.
Base SHA: `974850e` (checked out; local.properties + port assets in place).
Goal: recapture must not alter previously placed signatures — every placement
carries its OWN ink snapshot stamped at insertion time; consumers render/export
from the placement's snapshot, never the live saved signature.

## Steps

- [x] S0 — Recon: core model, placement controller/geometry/SavedSignature/SignatureStore,
  AppGraph (insert flow, saveShareFactory, applyWip), PdfSignerApp overlays, PssCodec
  (payloadVersion family pattern), PdfBoxExporter/SignatureInkProvider, witness tests.
- [x] S1 — Baseline gate run: 250/250 (app 210 + ui 17 + ink 23; session module 35/35
  checked separately — `:session` is not in the gate task set), 0 failures.
- [x] S2 — Core: new `PlacementInk(strokes, naturalBounds)` (`PlacementInk.kt`, core
  module) + `SignaturePlacement.ink: PlacementInk?` (default null = legacy/ink-less,
  fail-closed consumers). Core-side `PlacementInk.inkBounds` (OW-1 extent twin).
- [x] S3 — App `SignatureGeometry`: PlacementInk-based `mapPoint/placedBounds/
  placedStrokes/anchoredPosition`; signature-based overloads kept as bridges
  (delegate via `SavedSignature.asPlacementInk()`).
- [x] S4 — `SignaturePlacementController.insertAt` stamps `sig.asPlacementInk()` at
  insertion; clamp/rescale/placedBounds source the placement's OWN ink
  (`activeInk()`); `use(signature)` kept for the insertion source.
- [x] S5 — AppGraph: export `SignatureInkProvider` (default saveShareFactory) reads
  `placement.ink`, refuses null loudly ("refusing ink-less export (FR-3)");
  `activePlacementBounds()` from the snapshot; `applyWip`: legacy null-ink placements
  snapshotted ONCE from the store's signature at restore, leftovers counted in
  `inklessPlacementCount` (warning seam, reset on doc close); PdfSignerApp
  `PlacedSignatureInk` + `PlacementFrameOverlay` render from the snapshot
  (ink-less draws nothing — honest, export refuses).
- [x] S6 — PssCodec payload **v3**: placement records carry ink presence tag (0 =
  none, 1 = strokes + natural bounds, raw-bit floats); explicit readers: v1 (no
  marker) / v2 (marker+2) decode geometry-only placements (ink = null), v3 decodes
  snapshots; newer/unknown versions + marker+v1 refused; decode hardening: finite
  floats, ≥1 stroke, ≥2 points/stroke, natural-bounds-vs-geometry integrity
  (tolerance 0.01, the signature-store precedent). Envelope
  `SESSION_SCHEMA_VERSION` unchanged (OW-56 pattern); next save lazily writes v3.
- [x] S7 — Witnesses:
  - `Fr3PlacementSnapshotTest` (app, 4): insertion stamps a deep snapshot; the
    FR-3 headline (place A twice → use(B) → both A snapshots identical + export
    strokes unchanged, new placement = B); move translates render, never the
    snapshot; legacy ink-less placement never substituted (commit/remove intact).
  - `PssCodecPlacementInkTest` (session, 8): v3 round-trip (deep + bit-exact),
    ink-less tag 0 round-trip, marker+version+envelope pins, v1 decode ink=null,
    v2 decode ink=null, legacy load → lazy v3 re-save, newer version refused,
    hostile ink tag refused, bounds-vs-geometry refusal, NaN refusal.
  - `Fr3GraphSnapshotWitnessTest` (app, Robolectric, 4, tap-driven insertion via
    the AppInteractionModes attach/layout seam, PRODUCTION saveShareFactory):
    W-A place A twice → store recaptured to B → exported PDF BYTE-IDENTICAL
    before/after in BOTH export modes, new placement uses B; W-B cold restore
    (fresh graph: store loads B, session re-arms) → restored placements carry
    their OWN A snapshots, export equal to pre-recapture; W-C legacy
    geometry-only restore → snapshotted ONCE from stored B, next save writes v3;
    W-D no stored signature → placement preserved, `inklessPlacementCount` = 1,
    export refuses with `export_failed:...ink snapshot` warning.
- [x] S8 — Gates: `:app:testDebugUnitTest :ui:testDebugUnitTest :core:test :ink:test`
  258/258 (250 baseline + 8 new), 0 failures; `:session:test` 43/43 (33 baseline + 10 new), 0
  failures; `:app:assembleDebug` smoke OK. Commit below.

## Notes / decisions (evidence)

- **Ow89 await repair (flagged for review — other lane's test, minimal fix):** the
  full-suite runs failed 2× at `Ow89RecreationGuardWitnessTest` step A ("Empty ->
  Loading"). Evidence: it passes in isolation; at the pristine base (`git stash`,
  `--rerun-tasks`) the full suite passes; a THROWAWAY probe class (deleted) that
  only warms the pdfbox port statics and runs BEFORE Ow89 (alphabetical order)
  reproduced the same flaky failure — so the flake is PRE-EXISTING and
  FR-3-agnostic: any pdfbox-heavy Robolectric class preceding Ow89 exposes it.
  Mechanism: step A polls for the TRANSIENT `Loading` state, but the async open
  can resolve `Failed(Corrupt)` before the first poll on a warmed JVM (diagnostic
  instrumentation showed `openState=Failed(reason=Corrupt)`). Repair: scenarios
  A/C/D now await CONSUMPTION (`openState !is Empty` / `!is Opened && !is Empty`)
  — the documented OW-89 contract is "the launch hand-over is consumed when the
  graph has no document outcome"; the tier note itself says real opens "stop at
  Loading" (i.e. never reach Opened), so Failed is an equally post-consumption
  state. Guard semantics (B/D discrimination) untouched; B untouched.
- FreeTextOverlayRenderWitnessTest migrated: its directly-constructed placement
  now carries `ink = savedSignature.asPlacementInk()` (the model change makes the
  snapshot mandatory — the pre-FR-3 test relied on savedSignature-based rendering).
- `PlacementFrameOverlay`/`activePlacementBounds` now key on `placement.ink`;
  `activePlacementBounds()` has no in-tree production callers (grep evidence) —
  migrated per the lane scope.
- Signature-store UX (browse taps, S04b UI, S06 editor) untouched; one-saved-
  signature store and capture/recapture flow unchanged (only their consumers moved
  to per-placement snapshots).
