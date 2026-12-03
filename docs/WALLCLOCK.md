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

## Wallclock acceleration ruling exec-6cb8c549, 2026-12-02 (~10:55Z) — pre-staging (client: no cost optimization, preemptive work allowed)
- All four pre-staging strands START NOW in parallel with the live lane: (a) ACC: rasterize master SVGs, finalize sheet/side-by-side scripts, warm up PreviewActivity on emulator-5560, capture current activated/IME renders as REHEARSAL (explicitly non-binding); final S06p captures only on the final SHA; NO ACC seat before captures exist (§4.3a). (b) T14R: boot second SDK-37 AVD staggered, stage fixtures + capture/runner scripts, full dry-run on the current integrated SHA (no final evidence from it). (c) Review: the DESIGNATED China-Deepseek-v4-pro seat gets a NON-BINDING pre-lecture/risk analysis of the merged L0+L1+L2 diff now (no verdict, no review round); after reconciliation the binding review on the pinned total candidate may proceed delta-focused but must verify unchanged areas and issue the verdict for the ENTIRE integrated diff (an old or pure-delta verdict is inadmissible). (d) Build/delivery: Gradle daemon + dependency cache warm-up now, probe-assemble current SHA, mail skeleton + SMTP dry-run prep; no delivery before all gates.
- Schedule after reconciliation: battery/smoke green → binding review (prepared seat) → review PASS → merge/final SHA → S06p final captures on 5560 → ACC board; simultaneously install same APK hash + final fixtures on second AVD → ACC ACCEPT → freeze → final T14R series sharded on BOTH AVDs (60-90 s stagger) → pin APK/SHA → send prepared mail.
- (e) binding ACC ∥ final T14R remains PROHIBITED (ACC corrections would invalidate SHA + T14R evidence); only ACC/T14R PRE-staging and dry-runs may overlap; the two T14R shards themselves run in parallel after ACC.
- Expected saving (not additive, overlap-adjusted): review 20-40 min, ACC 10-20 min, T14R 15-30 min, build/mail 5-10 min → realistic 45-75 min, best case ~90 min vs strict serial.

## Concurrency cap ruling exec-349113e1, 2026-12-02 (~11:05Z) — client approval: writer cap 6→24
- Normal operation: 24 writers / 6 parallel Gradle runs; strictly 1 Gradle run per working tree (unchanged); per-run settings 4g/3g, workers.max=8, maxParallelForks=2 unchanged.
- Backpressure stage 1: MemAvailable <12 GiB immediately OR 1-min load >24 in 2 consecutive ticks → Gradle cap 6→3, stagger starts 60 s, running builds not aborted. Stage 2: trigger persists 2 further ticks → writer cap 24→12 (suspend pre-staging + newest non-critical writers first; prefer rec/main-battery/ACC/T14R). Provider 429: pause new writers, stagger retries; Gradle cap only with an additional RAM/load trigger. Restore 24/6 after MemAvailable ≥20 GiB AND load ≤18 for 3 consecutive ticks, no 429s, ramp 1 start/60 s.
- Gradle priority on reduction: wt/rec → main battery/APK → ACC gate/T14R. AVDs: exactly 2, boots staggered 60-90 s, settle 25-40 s, no third AVD; on instability immediately serial T14R. ACC acceptance → final T14R stays SERIAL (never ACC ∥ final T14R); pre-staging may overlap.
- Documented in ORCHESTRATOR_HARNESS.md admission policy (supersedes the 2026-11-29 6/3 rule and its ladder).

## FR-11 plan + wallclock ruling, 2026-12-02 (~17:00Z)
- Planner (exec-8bf55960): anchor/padding divergence — ghost text at frame-left+20dp (PlacementFrame.kt:270-274) vs committed text at anchorX (PdfSignerApp.kt:424-445); freeTextFrameRectFor left=anchorX (AppGraph.kt:1421-1438) though the contract anchor is the text left baseline (FreeTextPlacement.kt:27-30); predicted jump 20dp x density. Lanes: D (read-only diagnosis, confirm + rule out pt/dp + export-position stability), R (fail-before unit pin: frame.left + 20dp x density == committedTextAnchorX, fresh/re-edit/zoom), F (minimal fix: subtract leading padding in the shared freeTextFrameRectFor origin mapping — NO changes to position/drag/export/style/paddings/caption/alpha/border), E (client-mandated emulator E2E on 5560: before/after DONE ink-bbox left edge <=2px, re-edit + zoom, export anchor equivalence), one consolidated review, re-delivery.
- Wallclock (exec-d011d408): D ∥ R ∥ S (staging: remark.pdf fixture, uimode dark, host-screenshot + ink-segmentation skeleton on 5560; serialize 5560 access with D) parallel on disjoint trees; F only after R's RED evidence; E only after F's rebuild + reinstall + green unit battery; review may start parallel to E, PASS only with full E2E evidence; no 5562; no ACC re-judge if visual immutability is evidenced. Re-delivery gate: archived RED→GREEN, FR-7..11 + DR battery green, E2E <=2px, export anchor equivalence, review PASS, new APK + report + mail. ETA 3-4h clean run.

## FR-12..14 wallclock + de-scoping ruling (exec-9833d113, 2026-12-03 ~01:15Z)
- Client guidance (directve 176357b): fast build, uncomplicated outcome, outcome > project size; operator decisions → Kimi deputy.
- Parallel NOW: L0 (obtain fw4.pdf bytes, dump MediaBox/CropBox/Rotate, reproduce FR-12, verify 12a/12c first) ∥ L1 (FR-13: /DA + exported /AP audit, A-/A+ size logic) ∥ L2 (FR-14 flow removal + Previous/Next stepper + minimal witness conversion) ∥ Muse (S05 master amendment + NEW S08_field_fill master incl. light/dark, IME, stepper states).
- Merges: FR-12 independently after targeted unit tests; L1+L2 merge into L3 together after S08/S05 design freeze; then common UI integration, freeze SHA, SERIAL L4: unit/forms/export gates → exactly ONE ACC → exactly ONE T14R on 5560.
- Rulings: (a) NO PSSE v4 — A-/A+ sizes in-memory only, reopen resets to computed default (prominent delivery note; no v3 hack); (b) fix ONLY proven FR-12 causes (12a/12c first; if they explain the defect, 12b cache rework DROPPED; if 12b measured, smallest effective fix only); (c) old FR-14 witnesses converted minimally, no test-structure rebuild; (d) one review/ACC/T14R pass each, pre-staged captures, no double/early runs; (e) zoom-ceiling 12d decided by the Kimi deputy, not wallclock; no ceiling change until then (not on critical path). Previous/Next fully in scope, no extra lane — stepper states belong in S08.
- ETA from fw4 bytes in hand: 3.5-5h clean, 5-7h with one iteration.

## FR-15/FR-16 wallclock ruling (exec-f64f93d2, 2026-12-03 13:05 UTC)
- 3 lanes: **L1** FR-15 fix (non-visual, GLM 5.3 Verda; blocked until the diagnostic report) — only the defensive clamp/segmentation + per-tile fallback + delivery note, NO further speculative pipeline rewrite. **L2** FR-16 design-freeze → visual implementation (GLM 5.4); the frozen master is NOT waived — geometry spec must be packaged as the single frozen matching-state master before GLM 5.4 starts; freeze within ~20–30 min of designer/UX return. **L3** integration/release owns merges, final emulator run, APK.
- FR-16 de-scope: edge-to-edge/taller page window + yielding chrome only; defer animations, extra gestures, unrelated viewer redesign, cosmetic polish.
- Review per lane in parallel (DeepSeek V4 Pro both), author ≠ reviewer, 2 failed P0/P1 loops → Kimi escalation; merge when green, FR-15 first on a tie, second lane rebases + reruns affected tests; if the diagnosis stalls, FR-16 may merge first rather than idle.
- One fresh GLM 5.4 ACC + one full T14R/emulator pass on the merged release candidate; deliver only green, with the honest FR-15 real-device retest request.
- ETA ~4–6 h end-to-end (FR-15 ~1.5–2.5 h after report; FR-16 ~2.5–4 h; ACC/T14R/APK ~45–75 min; +60–90 min per failed review loop).

## FR-15/FR-16 execution ruling (exec-db171d64, 2026-12-03 ~14:10 UTC)
- Now→0:20: E2E plan arrives; L1/L2 continue; lane reviews (DeepSeek V4 Pro) start immediately per ready lane, parallel, 30–45 min.
- L1 gate (~0:45–1:30): **full FR-15 E2E pre-merge on wt/fr15z**, parallel with L1 review + L2 work — fails fast without delaying the critical path.
- Failure branch: hold L1 merge → **one fresh Kimi K3.1 Pro escalation** (client-ordered) → implement findings → rerun E2E + focused review (+60–120 min), then resume.
- ~1:30–1:40: merge FR-15 (review + pre-merge E2E green required).
- ~1:40–2:15: L2 rebases, reruns full tests/emulator suite, delta review; merge FR-16 second when green.
- ~2:15–2:25: build frozen release candidate.
- ~2:25–3:10: on the candidate, **full FR-15 E2E again** + fresh GLM 5.4 ACC + full T14R — with one stable emulator, serialize E2E→T14R (+30–45 min).
- ~3:10–3:25: deliver APK + honest FR-15 note only when all three candidate gates are green.
- **Total ~3h25 green path (range 2h45–4h)** plus any failure loop; no idle wallclock waits.
- E2E de-scope: one emulator/API + existing fixtures; scripted flows with exit-code/logcat assertions; omit extra APIs/devices, visual comparison, performance and soak matrices.
