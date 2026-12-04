# F6 FIX — dock pager arrow ink `#000000` → `onSurface` (lane F6, worktree wt/f6fix, branch fr16-acc-f6)

Attempt `2cb7938b`, 2026-12-04 04:07–04:36 UTC. Base: main `affe62f` (BottomBar.kt content identical to the ACC
iteration-2 candidate `dc5692b`). Finding: `reports/ACC_FR16_ITER2.md` §F6 (dark P1, light P3 token). Authority:
deputy ruling exec-ceb198e9 (fix now, rides the FR-17 APK wave).

## Diff — ONE provider, the TopBar / SideRail line verbatim (`ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/BottomBar.kt`, +9 lines)

`DocumentBottomBar` now reads `val colors = MaterialTheme.colorScheme` and wraps its whole `Column` in
`CompositionLocalProvider(LocalContentColor provides colors.onSurface) { … }` (2 imports, 4 comment lines, the
provider's open + close brace — same structure as `TopBar.kt` l. 84 / 182 and `SideRail.kt` l. 66–69).
Nothing else changes: masters untouched; `SurfaceTransform` / `scrollTargetForPage` untouched; the arrow
glyphs keep the merged F3 geometry (no offset token introduced, no `DpOffset`); `ZoomRow` untouched.

## Witnesses (both RED on the unfixed tree, GREEN after)

- **Pixel witness (new, :app battery)** `app/src/test/java/de/ii/pdfsigner/ui/app/DockPagerTintWitnessTest.kt` —
  the PRODUCTION `DocumentBottomBar` in a real `ComposeView` under the production `PdfSignerTheme`, at its master
  position (dock y 716–892 of 412 × 916 dp, density 3.0 ⇒ 1236 × 2748 px), Robolectric native graphics, no M3
  `Surface` around it (as in production). Inside each 24 dp glyph box every non-background pixel must be
  `colors.onSurface` (≥ 300 full-ink px) or an anti-alias blend of it over the dock fill (residual ≤ 3 / channel);
  ZERO pure-black px; measured contrast ≥ 12:1; ink bbox = master triangle ± 1 px. Both themes × pages 1 / 3 / 6
  (disabled arrows inked like enabled ones — as the master draws them).
  - RED on `affe62f` (`build/fix6_red_app.log`, EXIT 1): `light page 1/6 — prev arrow: full-ink px of onSurface
    #1D1B20 = 0 (≥ 300) — pure-black px = 396, other non-background px = 72` — the exact ACC signature (396 `#000000`).
  - GREEN after the fix (2/2): dark `#E6E0E9` on `#1D1B20` = **13.17 : 1** (master 13.2), light `#1D1B20` on
    `#F7F2FA` = **15.48 : 1** (master 15.5); per triangle 396 full-ink px, 72 AA fringe, 0 foreign, 0 pure-black;
    bbox x 81..105 / 255..279, y 2226..2262 px = 27–35 / 85–93 × 742–754 dp (F3 geometry byte-identical).
  - Harness limit, disclosed: app resources are OFF in the JVM battery (`Resources$NotFoundException`), so the dock is
    composed under a context whose string table answers app ids with a placeholder (labels never enter the glyph boxes).
- **Structure witness (extended, :ui battery)** `DockPagerGlyphWitnessTest` → `F6 - DocumentBottomBar wraps all three
  rows in the onSurface LocalContentColor provider …` (brace-matched: provider opens before `ZoomRow(`, closes after
  `ToolPills(`, no per-icon `tint =`). RED on `affe62f` (`build/fix6_red_ui.log`, EXIT 1) → GREEN (5/5).

## Gates — full, unfiltered, one at a time, `--offline` (JVM-module and assemble gates `--rerun-tasks` so nothing was
served FROM-CACHE), EXIT + load in `build/fix6_<gate>.log` (git-ignored)

| Gate | Result | Tests | Load (1/5/15 min, start → end) |
|---|---|---|---|
| `:ui:testDebugUnitTest` | EXIT 0, 3 s | 56 / 0 failed (8 classes) | 8.90 → 8.90 |
| `:app:testDebugUnitTest` | EXIT 0, 2m06s | 311 / 0 failed (48 classes; +2 = this witness) | 7.23 → 6.05 |
| `:app:frHarnessTest` | EXIT 0, 18 s | 7 / 0 failed (2 classes) | 5.28 → 4.69 |
| `:forms:test` | EXIT 0, 6 s | 32 debug + 32 release / 0 failed | 3.34 → 3.55 |
| `:export:test` | EXIT 0, 7 s | 11 debug + 11 release / 0 failed | 4.68 → 5.35 |
| `:session:test` | EXIT 0, 2 s | 43 / 0 failed (7 classes) | 5.53 → 5.53 |
| `:app:assembleDebug` | EXIT 0, 1m01s | APK `app-debug.apk` sha256 `27b31500b415983578fd07931e983bba8f49a74bbb52e7e642a113f8e2c980bd` (44 404 181 B; pre-commit build of this tree, not a deliverable) | 6.22 → 13.11 |

Environment, not code: the FIRST `:app` run failed 114 / 311 with one cause — `run tools/pdfbox_port_assets.sh first`
(the fresh worktree lacked the git-ignored pdfbox port assets; `build/fix6_app_envfail.log`, EXIT 1). Fixed by copying the
sha256-pinned AAR (`30277f87…`) from the main checkout's `artifacts/cache/` and running the idempotent script; the
re-run above is green. `local.properties` (SDK dir) copied likewise (see `docs/SESSION_LOG.md`).

Not merged (lane instruction). Open for the ACC board: whole-screen dark re-check of `B0` (dock row 1) against the master.
