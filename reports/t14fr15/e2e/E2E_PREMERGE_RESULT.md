# FR-15 pre-merge E2E result (2026-12-03 16:20 UTC) — RED, escalated

Protocol: reports/FR15_E2E_PLAN.md Phase R/V (condensed ladder run, fw4.pdf p1, emulator-5560,
MTInject pinch 2/step, 5 s settle, host screencap, content band y264–2604).

- Build A (prefix, delivered de2b4342): 6 pinches ink 208 370 px, glyph 49, 0 uniform blocks;
  10 pinches ink 230 138, 0 blocks. CLEAN at every step (2/4/6/8/10).
- Build B (L1 fix, 7f577a7e): 6 pinches uniform WHITE block y423–1836 × x111–1125
  (1 432 736 px, >97 % fill), ink 33 151, glyph 27; persists at 8/10 pinches and after a swipe.
- Position control: A vs B top-150 rows pixel-identical (0 ink-mask disagreements), same ink-row
  range → same viewport position/scale. A shows 175 219 ink px inside B's blank band; B shows 0.
- Audit (B): zoom 8.0, visible 9→2, cachedVisible == visible, pending 0, healRounds 0,
  cacheBytes 73 411 584 (< 128 MiB bound).
- Renders (B): all tiles outcome=ok, 1024×1024, 3–12 ms, queue drains to 0. No blank, no exception.

Verdict: RED — the L1 change set introduces a white-area regression at mid zoom that the prefix
build does not show at the same protocol point. Not the client's defect signature (his is
placeholder-gray churn / device native); this is cached-ok tiles + white screen + no swipe recovery.

Action per client order: ONE escalation to a Kimi K3.1 Pro expert seat (exec-b2c3c456) — iterate on
its findings; L1 merge is HELD. Captures: r{0,2,4,6,8,10}_A.png, v{2,4,6,8,10}_B.png, v6_B_swipe.png.

## Addendum (16:35 UTC) — the white block is NOT L1-only; it exists in the DELIVERED build A
- Build A under the OLD protocol (fy=778, 22 chained pinches, the exact reproduction from the
  FR-12 chain): uniform white block 1 432 736 px, 1413x1014, y423-1836 x111-1125 — IDENTICAL
  rectangle and IDENTICAL residual ink (33 151 px, glyph 27) to B's 6-pinch state.
- Consequence 1: last night's "page whitespace" conclusion (v1_after_fix + FR12DBG instrumentation)
  is now DOUBTED for that state: B at 6 pinches shows the same 33 151-ink state while A at the SAME
  6-pinch protocol point shows 175 219 ink px in that band (B's ink rows are a strict SUBSET of A's
  with identical row range — same position, missing middle).
- Consequence 2: the defect class exists in the DELIVERED build (appears at deeper zoom / other
  focal) — matching the client's report ("from a certain zoom level") — and the L1 change set makes
  it appear EARLIER (6 pinches) in the new protocol. Not a clean regression, not a clean fix.
- White rect x111-1125 ~= the FIT-MODE page window width — the geometry is suspicious of a
  fit-rect/clip/stale-viewport artifact rather than tile content.
- Both findings go to the escalation expert (already running) + lane.

## E2E RERUN after escalation iteration (17:05 UTC) — GREEN
Build C = fr15-zoomfix @ afd321c (root-cause viewport fix + review P1 + canary correction), APK d45d6c220c735ff3.

| Check | Build A (delivered) | Build B (L1 pre-escalation) | Build C (L1 post-escalation) |
|---|---|---|---|
| Ladder 2/4/6/8/10 pinches (fy=900) | clean (ink 192k→230k, 0 blocks) | WHITE block from 6 on, no swipe recovery | **clean: ink 192k/230k/236k/257k/230k, glyph 15/27/49/89/32, 0 WHITE, 0 PLACEHOLDER** |
| Off-centre pans (3 directions, post-ladder) | — | — | **0 uniform blocks, ink 233 099** |
| OLD 22-pinch protocol (fy=778, the defect repro) | **WHITE block 1 432 736 px, ink 33 151** | same | **0 blocks, ink 247 681, glyph 34** |

Verdict: GREEN — the client's defect class (white page areas at zoom) is reproduced on the
emulator in A/B and fixed in C. The fix chain: Kimi escalation ruling exec-b2c3c456 (pre-existing
viewport conversion bug, masked by 256-pt over-enumeration, exposed by 128-pt segmentation) +
DeepSeek review P1 (fallback wrong-rect). Next: focused delta review of the three fixes, then merge.
