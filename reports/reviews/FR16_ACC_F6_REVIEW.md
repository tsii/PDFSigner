# Review — FR-16 ACC iter-2 finding F6 repair (branch `fr16-acc-f6`, worktree `wt/f6fix`)

- Reviewer seat: complex code review, **author ≠ reviewer** (lane: GLM 5.4 visual/non-visual implementation; this is a fresh instance).
- Target: branch `fr16-acc-f6` @ `e105282`, base `affe62f` (`git merge-base main fr16-acc-f6` = `affe62f`).
  Real delta (`git diff affe62f..fr16-acc-f6`): `BottomBar.kt` +9, `app/…/DockPagerTintWitnessTest.kt` +330,
  `ui/…/DockPagerGlyphWitnessTest.kt` +42, `reports/F6_FIX.md` +53, `docs/SESSION_LOG.md` +1 — **5 files, 435/0**.
  No `docs/design/`, `core/`, `app/src/main`, `session/`, `forms/`, `export/` change.
- Authority/context: deputy ruling `exec-ceb198e9` (fix now, rides the FR-17 APK wave); finding `reports/ACC_FR16_ITER2.md` §F6
  (dark P1 `#000000` on `#1D1B20` = 1.23:1, master `#E6E0E9` 13.2:1; light P3 token `#000000` vs `#1D1B20`).
- Method: `git diff/show`, reflog, source reading of every `LocalContentColor` consumer in the dock subtree, master/gate logs,
  test-result XML re-aggregation, APK sha256 re-computation, `git diff main fr16-acc-f6` for merge safety. Read-only.

## Verdict: **PASS_WITH_CHANGES**

Fix correct, minimal and in the established pattern; both witnesses are real and the green numbers in the report are
reproducible from the test XML. **No P0/P1/P2.** Three P3s (provenance/evidence custody), one booking requirement
(owed dark `B0` re-check) and one binding merge instruction. Loop ledger unaffected (P3-only).

---

## 1. Fix correctness and minimality — correct

`ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/BottomBar.kt:78-81,107` adds

```kotlin
val colors = MaterialTheme.colorScheme
CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
    Column( … ) { divider; ZoomRow(…); PageLabelRow(…); ToolPills(…) }
}
```

- **Verbatim pattern:** `TopBar.kt:84` and `:182` are character-identical (`CompositionLocalProvider(LocalContentColor provides colors.onSurface) {`);
  `SideRail.kt:66-69` is the same call fully qualified (the ACC R4 Group-B P1 fix). 2 imports added, nothing else.
- **Scope:** the provider wraps the whole `Column` (all three rows) and nothing outside it — no caller, no scaffold, no theme change.
  `ZoomRow`, `PageLabelRow`, `ToolPills`, all dimension tokens and all masters are byte-identical (diff touches no other hunk).
- **Geometry untouched:** no `glyphOffset`/`DpOffset`/`PagerGlyphOffset` in the dock (`DockPagerGlyphWitnessTest:158` family still green);
  the pixel witness measures the ink bbox at x 81..105 / 255..279, y 2226..2262 px = 27–35 / 85–93 × 742–754 dp, i.e. exactly the
  master triangle, not merely ±1 px. F3 arrow boxes and F1 `SurfaceTransform` are not in the diff at all.
- **Only intended consumer changes:** `grep -rn LocalContentColor ui/src/main` shows the fix + TopBar + SideRail only. In the dock
  subtree the sole consumer is `PdfSignerIconButton` → `Icon(imageVector, …)` **without `tint`** (`Buttons.kt:157-163`), which resolves
  `LocalContentColor`; `Icon` in M3 1.4 applies no `LocalContentAlpha`, so disabled arrows get the same ink as enabled ones (master
  behaviour, ACC note N1). `PdfSignerSlider` paints via `drawBehind` with explicit `colors.primary` / `colors.surfaceContainerHighest`
  (`Slider.kt:101-116`); every `Text` in the dock passes `color =` explicitly. **No non-pager dock element changes ink in either theme** —
  including in light mode, where the previous value was already near-black `#000000` and the new value is the master token `#1D1B20`.
- **One unwitnessed, benign side effect (P3, no action):** the dock's default indication/ripple (`PageLabelRow` `combinedClickable`,
  `ToolPills` `selectable`, the two `clickable` icon circles) also resolves from local content colour; it shifts from `#000000`-based to
  `onSurface`-based — light `#000000 → #1D1B20` at ripple alpha (imperceptible), dark a light ripple instead of a black one (consistent
  with TopBar/SideRail). No interaction frame witnesses it; if the ACC board wants completeness, one dark tap frame covers it.
- Cosmetic: the `Column` body was not re-indented under the new brace (`BottomBar.kt:82`), exactly as `SideRail.kt:69`. No ktlint/detekt
  in the build (`grep ktlint|detekt|spotless` on the Gradle files: none), so it is a non-gate.

## 2. Witnesses — sufficient, numbers verified

**Structure (`ui/…/DockPagerGlyphWitnessTest.kt:145-176`)** — RED on `affe62f` (`build/fix6_red_ui.log`: `AssertionError at
DockPagerGlyphWitnessTest.kt:158`, 5 tests / 1 failed, EXIT 1), GREEN now (`ui/build/test-results/…DockPagerGlyphWitnessTest.xml`:
5 tests, 0 failures). It pins: both imports (with trailing newline), the provider line verbatim, `val colors = MaterialTheme.colorScheme`,
**brace-matched** containment of `ZoomRow(`, `PageLabelRow(`, `ToolPills(` inside the provider (`matchingBrace`), the provider as the last
statement of the bar, and `assertFalse(tint = …)` (no per-icon workaround). Structure-only is the right division of labour: it is a cheap,
runtime-free guard; the token/ink proof lives in the app-tier pixel witness. Sufficient.

**Pixel (`app/src/test/java/…/DockPagerTintWitnessTest.kt`)** — production `DocumentBottomBar` in a `ComposeView` under the production
`PdfSignerTheme`, 412 × 916 dp @ 3.0, no M3 `Surface` wrapper (as in `DocumentScreenScaffold`), 2 themes × pages 1/3/6 × prev/next.
Re-aggregated from `app/build/test-results/testDebugUnitTest/*.xml`: 311 tests, 0 failures; the F6 system-out has **12/12** arrow
measurements, all identical to the report:

```
F6 light page 1/6 — prev arrow: ink #1D1B20 on dock #F7F2FA = 15.48:1; full-ink px 396, AA fringe 72, foreign 0, pure-black 0;
   bbox x 81..105 y 2226..2262 px (master triangle x 81..105 y 2226..2262)
F6 dark  page 1/6 — prev arrow: ink #E6E0E9 on dock #1D1B20 = 13.17:1; full-ink px 396, AA fringe 72, foreign 0, pure-black 0; …
```

Asserted in code, not just reported: exact master hexes for `onSurface` and the dark dock fill (`:225-227`), corner pixels on the dock fill,
`ink ≥ 300` full-ink px (`:229`), `pure-black == 0` (`:235`), `foreign == 0` (blend residual ≤ 3/channel, `:236`), `fringe < ink`,
contrast `≥ 12:1` (`:240`), and the ink-bbox-equals-master-triangle window (`:245-252`). The measured `13.17` / `15.48` are printed, not
literal — but since the colours are pinned to the master hexes, the ratio is deterministic from the pinned values; wording should say
"measures 13.17:1, asserts ≥ 12:1 + exact tokens" (P3-3 below). The second test additionally pins the real dock fill pixel and that nothing
is drawn above the dock (frame untouched).

**RED baseline coverage:** the RED run failed exactly at `DockPagerTintWitnessTest.kt:229`, i.e. the onSurface full-ink count assertion —
the F6 signature — on the unfixed tree (EXIT 1, `build/fix6_red_app.log:177-203`). The exact RED values quoted in the report
(`0 onSurface / 396 black / 72 fringe`) are not themselves preserved in a kept artefact (see P3-2); they are, however, independently
corroborated by the ACC board's own dark frames (396 `#000000` px per triangle, `reports/ACC_FR16_ITER2.md` §F6).

## 3. Gates — merge-sufficient

Re-verified where artefacts exist: `:ui` 56/0 (8 classes), `:app` 311/0 (48 classes), `:app:frHarnessTest` 7/2 classes, `:session`
43 `PASSED` lines — all **exact matches** to `reports/F6_FIX.md`; `:app:assembleDebug` APK sha256 recomputed
`27b31500b415983578fd07931e983bba8f49a74bbb52e7e642a113f8e2c980bd`, 44 404 181 B, matching the report.
`:forms:test` and `:export:test` logs show the test tasks executed and `BUILD SUCCESSFUL` / `EXIT=0`; their per-test counts (32+32,
11+11) are not re-derivable because those modules' `build/` dirs no longer exist in the worktree — acceptable as evidence of green
(`--rerun-tasks`, no build cache), noted as P3-4.

**Environment caveat — judged sound.** The first `:app` run failed 114/311 for one cause: the fresh worktree lacked the git-ignored
pdfbox port assets (`build/fix6_app_envfail.log`). Repair path is offline and reproducible (copy the sha256-pinned
`artifacts/cache/pdfbox-android-2.0.27.0.aar` from the main checkout + idempotent `tools/pdfbox_port_assets.sh`), the re-run is 311/311
green, and both steps are logged in `docs/SESSION_LOG.md:60`. No test was skipped, excluded or weakened to get there — this is worktree
provisioning, not a code or gate deviation. Merge-sufficient.

**Caveat on gate provenance (P3-4):** all seven logs record `head=affe62f` because the gates ran on the still-uncommitted tree
(gates 04:26–04:35, commits `6e637d3`/`e105282` at 04:37:17/18). The worktree is clean now, so committed content == built content and the
green results transfer; a one-line note in the report would spare a later reader the re-derivation.

## 4. Owed item — booked, but only in the lane report

`reports/F6_FIX.md:53` states: "Open for the ACC board: whole-screen dark re-check of `B0` (dock row 1) against the master." That is
the right content, but it exists **only there** — `grep -rn F6 state/ docs/ADVISORY_LOG.md docs/DECISIONS_FOR_CLIENT.md` finds no booking,
and a lane report is not a ledger. **Requirement for the orchestrator:** book it (ACC iteration-3 scope and/or the duty ledger) before
closing FR-15/16, so the item cannot be dropped when the F6 lane is archived. Not silently dropped by the lane — just not yet durable.

## 5. Scope sweep — clean

`git diff affe62f..fr16-acc-f6 --name-only` = the 5 files above. Taboo surfaces untouched: `SurfaceTransform.kt`,
`scrollTargetForPage`, F1 jump geometry, F3 arrow offsets, `docs/design/S02_fullwidth_*.svg`, all FR-15 code — none appear.
The `SideRail` G8 legacy offsets are unchanged (pinned by the existing test, green).

## Findings

| # | Finding | Evidence | Class |
|---|---|---|---|
| — | Fix correct, minimal, verbatim TopBar/SideRail pattern, scoped to the dock `Column`; no other dock ink changes | `BottomBar.kt:78-81,107`; `TopBar.kt:84,182`; `SideRail.kt:66-69`; `Buttons.kt:157`; `Slider.kt:101-116` | **clear** |
| P3-1 | The cited "attempt `2cb7938b`" is **not a reachable git object** (no such commit in the repo or the reflog; the branch has 2 commits). Report/SESSION_LOG should name `6e637d3`+`e105282` or mark it as the harness attempt id | `git rev-parse 2cb7938b` → unknown; `git reflog` = base, fix, test | doc only |
| P3-2 | RED baseline values (`0`/`396`/`72`) are quoted but not preserved in a kept artefact — the RED test-results XML/HTML were overwritten by the green re-run and the gate log has no test logging; only `AssertionError at :229` survives | `build/fix6_red_app.log:177-183`; no `full-ink px … = 0` in any `build/*.log` | doc/evidence custody |
| P3-3 | `13.17` / `15.48` are measured+printed; the test asserts the exact master tokens plus `≥ 12:1`. Report wording implies literal assertion | `DockPagerTintWitnessTest.kt:225-257` | doc only |
| P3-4 | Gate logs carry `head=affe62f` (gates ran pre-commit); `:forms`/`:export` per-test counts no longer artefact-verifiable | `build/fix6_*.log` GATE lines; missing `forms|export|session/build/test-results` | note |
| P3-5 | Dock ripple/indication ink shifts with the provider (light `#000000→#1D1B20` at ripple alpha; dark black→`#E6E0E9`) — unwitnessed | no `LocalIndication`/`ripple(` override in `ui/src/main` | note, no action |
| — | Owed dark `B0` whole-screen re-check exists only in the lane report | `reports/F6_FIX.md:53`; absent from `state/`, advisory log | **book it** |

## Merge instruction (binding for the orchestrator)

`git diff main fr16-acc-f6` shows **3 phantom deletions of `docs/watchdog_log.md` lines** (the branch base `affe62f` predates
`e21d8d6`, `afb800e`, `7810aa3`). Integrate by **merge/rebase onto current main**, never by applying the `main..branch` diff or a squash
patch — that would truncate the watchdog log. No code conflict exists (the only main-side changes since the base are watchdog-log commits);
`BottomBar.kt`, the two test files and the report are main-unique.
