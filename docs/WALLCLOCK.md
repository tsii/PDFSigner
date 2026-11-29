# Wallclock Instructions — PDF Signer

> Seat: `my/claude-opus-5-5` (case-by-case fallback; primary Kimi route unavailable — OpenRouter
> key expired, see `ADVISORY_LOG.md`). Log of both passes: the pre-consult (workstream shape,
> superseded where it conflicts) and the plan-attached consult (authoritative for this wave).

## Pass 1 — Pre-consult (2026-11-29, sa-cc1a4cad, superseded by the plan-attached pass where conflicting)

- **Lane order (T0):** Slot A (GLM-5.3): skeleton commit — `:app` + JVM-only `:core`, version
  catalog, empty `AndroidView` host, merged-manifest check failing on INTERNET (D-N7), freeze
  contract file `DocState` (+ interfaces `TileSource`, `SurfaceLayer`, `FontResolver`,
  `DocumentSource(Uri)`); target skeleton+contracts ≈ T+45m. Slot B (GLM-5.3): ink prototype —
  stroke math as plain JVM code at T0 (historical samples → velocity filter → width → quad
  Bézier), View wiring after skeleton; benchmark MotionEvent→draw latency + frame pacing.
  Slot C (GLM-5.3): fixtures script first 30 min (5-page PDF, all AcroForm types, declared/
  undeclared/curved fonts — published to all lanes), then PDFBox core, font resolution, export.
  Slot D (GLM5.4): idle until skeleton → use window for ink race; then M3 chrome shell, import UI.
  Design masters at T0 if binding permits (longest step on the critical path).
- **Dependency-breaking assumptions:** display tiles via platform `PdfRenderer` behind
  `TileSource` (zero APK add); PDFBox only for forms/export. Overlays stub `FontResolver`
  (Helvetica at 0.7 × field height) until real one lands. Ink develops on blank Canvas host;
  merges via `SurfaceLayer` after benchmark green. Tests written with each feature lane against
  its ledger duty (no trailing M task). Gaps found: fixtures, pen styles, page jump, session
  re-open, SMTP delivery script (build early with no real send; check SIZE from EHLO; enable R8).
- **Speculative races (with expected gain):** ink smoothing variant Catmull-Rom variable-width
  polygon in slot D (≈1–2 h rework avoided); flatten via `flatten()` vs manual appearance bake
  (≈1 h); font stage-2 nearest-neighbour vs content-stream parse, race only on first-pass failure
  (≈45 min).
- **Review cadence:** contract file and ink benchmark reviewed immediately (gate surface merge);
  engine lanes one pass at lane end with JVM tests as gate; S→flash batches, M→v4-pro; UI code
  review deferred until the screen's iteration settles; per-screen acceptance as soon as
  visible; writers never wait on reviews (P0/P1 interrupt); one integration review on pinned
  candidate → full emulator release run → SMTP.
- **Watchdog cadence:** 10-min ticks, stall = no progress 25 min (S) / 40 min (M), ping then
  restart-with-handoff; Gradle two-slot `flock`, shared build cache, kill >15 min builds / >20 min
  lock holds; emulator one AVD, quickboot snapshots, batched queue, shutdown after 10 min idle,
  cold-restart if boot >3 min; reviews without verdict after 20 min reassigned; critical path
  recomputed every 30 min; milestones missed by 50% → escalate to orchestrator; log adjustments
  in `docs/watchdog_log.md`.
