# Wallclock Instructions — PDF Signer

> Seat: `openrouter/moonshotai/kimi-k3.1-pro` (primary; outage fallback `cortecs/kimi-k3.1-pro`).
> Pass 1 (Opus substitute) was voided by client order 2026-11-29; no outage-window output is in
> force. **Pass 2 below (Kimi, plan-attached, sa-b22d3ca1, 2026-11-29) is the authoritative
> wallclock pass for this wave.**

## Pass 2 — plan-attached consult (authoritative)

1. **Dispatch now, parallel with T1:** T0a fixtures script (NV, wt/fixtures); T0b DocState
   contract freeze (NV, wt/contract); T4a JVM stroke math (NV, wt/ink); T12 screen masters
   (DG=Muse, schedule ACC immediately on delivery); T15a SMTP delivery script (orchestrator,
   dry-run only, no real send before T15). Warm one emulator, preload fixtures.
2. **When T1 lands:** merge T1 → main; rebase T0a/T0b/T4a; dispatch T2 + T2R (PDFBox-vs-Android-
   port race), T4b AndroidView ink integration, T3R fake-provider surface. After T2: promote
   T3, start T6. After T4: start T5. T7 at T3+T6, T8 at T3+T4. T11 against T0b/T5 during
   export work; then T9 → T10 → T13 wiring → T14 → T15.
3. **Numbering gaps closed:** T0a/T0b inserted before T1 as inputs to T2–T11/T14; T3 extended
   with page-jump API + ≥5-page jump witness (T13 restyles); T11 extended with saved-WIP
   re-open after cold start; T15a inserted before T15.
4. **Speculative races (expected gains):** T2R PDFBox-vs-port (60–120 min), T3R fake-provider
   surface (30–60 min), T9R flatten/export spike on fixtures + stub DocState (45–90 min),
   T13a VI builds M3 chrome against approved masters before T4/T10 wiring (30–60 min).
5. **Review/design overlap:** RV-C booked immediately for T2/T4/T5/T6/T9, RV-S for
   T7/T8/T10/T11; dependents stacked on candidate branches, rebased after findings. T14
   harness built incrementally beside each lane; only the final merged-tree execution deferred.
   T12/ACC during T2/T4; T13a during core/forms work; final ACC beside T11/T14 prep.
6. **Watchdog cadence:** wake every 5 min through T2/T4 and T9/T10, otherwise 10 min, 2 min
   during T14/T15; progress check after 12 min without commit/test/log output; intervene after
   25 min stalled. Gradle per tree: 20-min renewable lease, recycle after 10 min without
   output. Emulator: keep one warm, 120-s boot timeout, 20-min renewable shard lease, recycle
   after 5 min without adb/test output.

## FR chain (FR-1..FR-6) — wallclock consultation exec-a7dd0775, 2026-12-01T15:49:34Z
- L1 review pass → **L1.5 ∥ L2 parallel** (only if L1.5 fenced to ink/Core+WidthProfile+penInkParameters+tests; else serial); saves 45–100 min.
- L2→L3 stay serial (shared interaction/surface files). Review-batch L1.5+L2; ONE ACC + ONE final T14R on the frozen SHA; no per-lane emulator matrices.
- ETA band (ruling): clean-run 24:00Z; realistic **01:00–04:00Z**; two-strike escalation up to 12–15h from 16:00Z.
- Autonomy: green reviews/P2-P3/routine abort salvage; REPORT at: L1 verdict (parallel go/no-go), any P0/P1 fail (revised ETA), 2nd-pass escalation, ACC start/result, final-SHA/T14R start, post-delivery APK hash.

## FR chain speed ruling exec-9ad16ff2 (2x RAM), 2026-12-01T21:08:24Z
- L3 split: L3-UI (:ui only, both amendment visuals, API-pinned onCancel/preview params) starts NOW parallel with L2; L3-app (AppGraph/PdfSignerApp/DocumentSurface + tests) after L2 merge; ONE batched L3 review.
- Gradle: daemon -Xmx4g, kotlin -Xmx3g, workers.max=8, Test maxParallelForks=2. T14R: TWO AVDs (A: open/D-recapture+FR1/2/G/H/N; B: picker/E+FR5/F/C), same APK hash-verified on both, 25-40s settles inside each, staggered, serial fallback on instability.
- Prep NOW: T14R runner scripts, AVD-B clone+fixtures, density sheet, ACC tooling rehearsal on old SHA (not evidence), SMTP dry-run. Critical-path saving 75-120 min; clean ~23:15Z, realistic 23:45-02:00Z, reserve 03:30Z.
- Never: L2||L3-app, multi-editor AppGraph, ACC||T14R-final, gates before freeze, delivery before all gates.

## Stability ruling exec-2a0bed42, 2026-12-01T21:19:36Z (after machine crashes #1/#2)
- **Revert to SERIAL** for the FR chain (overrides the 18:20Z parallelism where host load is implicated): one lane seat at a time; T14R on ONE AVD at a time; sequential Gradle build→install→verify; no concurrent heavy host jobs; enable host memory/swap/kernel-crash logging for the T14R phase; parallelism reconsidered only after a clean serial T14R.
- Orchestrator transition ruling (logged): the two in-flight API-bound seats (L2 completion, L3-UI instance 1) are allowed to LAND (near-finished, near-zero host load; killing them wastes work); everything after = serial.

## Stability ruling LIFTED exec-90152f7c, 2026-12-01T21:20:14Z
- Client-confirmed: the 2 crashes were a FIXED hardware fault; resources increased. exec-2a0bed42 (serial) is LIFTED; the 18:20Z speed ruling exec-9ad16ff2 is the binding load plan again.
- L2+L3-UI land; batched review -> L3-app -> ONE ACC -> ONE T14R (exactly 2 AVDs, staggered 60-90s, no third) -> APK -> SMTP.
- Gradle stays workers=8/maxParallelForks=2/heaps 4g-3g (no mid-run retuning). Caution: monitor RAM/CPU/disk + emulator logs during the first concurrent T14R; any anomaly -> halt cleanly, preserve evidence, rerun serially.

## FR-7..FR-10 wallclock ruling exec-767dd836, 2026-12-02T08:11:37Z
- L1 (S06 ghost, serial internally) ∥ L2-diagnostics (read-only outside its own files) parallel; AppGraph/PdfSignerApp edits deferred until L1 merges. L0 = one dedicated seat NOW with fail-before evidence (orchestrator pins 702651c + checks evidence). ONE consolidated DeepSeek review of the integrated diff; ONE ACC pass (S06p light/dark x activated/IME); ONE T14R on the frozen SHA. ETA 12:45-14:45Z (reserve 16:00Z). Reuse AVDs/fixtures; pre-stage captures; no unrelated refactors.
