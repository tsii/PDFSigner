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
