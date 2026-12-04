# Review — FR-16 ACC findings F1 + F3 repair (branch `fr16-acc-fixes`)

- Reviewer seat: complex code review, **author ≠ reviewer** (repair lane: visual-implementation seat).
- Target: branch `fr16-acc-fixes` (worktree `wt/fr16fix`), commits `a0d1aa7` (F1), `f1e8e58` (F3), `201b3e9` (report),
  base `65d24f9`.
- Report under review: `reports/FIX_FR16_ACC_F1F3.md`. Order: deputy ruling exec-4c8e4e7e (option A).
- Standard: frozen masters `docs/design/S02_fullwidth_light.svg` / `_dark.svg` (as amended on main, `ca8c913`),
  ACC evidence `reports/ACC_FR16.md`.
- Method: `git diff`/`git show`, blob hashes, source reading of every jump call site, master SVG coordinate
  extraction, gate-log and test-result XML inspection. Read-only; no code touched.

## Verdict: **PASS_WITH_CHANGES**

F1 and F3 are both **master-correct and witnessed**; FR-15 is byte-identical; the gate evidence is complete,
honest and traceable. No P0/P1. One reachable **P2** (smooth jump onto a *short* page can announce the
successor page in the readout — one-line unit fix, not geometry) plus three P3 owed items and one merge instruction.

---

## 1. Real delta vs. the reported one (merge safety — read first)

`git merge-base main fr16-acc-fixes` = `65d24f9`; main is now `2d3ff7c` (`ca8c913` master amendment + 6
watchdog-log commits sit between the base and main). Consequences:

- `git diff main fr16-acc-fixes` shows **11 files**, but the lane changed **7**
  (`git diff --stat 65d24f9 fr16-acc-fixes`: SurfaceTransform, 3 test files, BottomBar, DockPagerGlyphWitnessTest,
  lane report — 730/27). The other 4 entries are **phantom**: the deletion of
  `docs/design/S02_FULLWIDTH_MASTER_AMENDMENT_2026-12-04.md`, the "reversion" of both SVGs to the pre-amendment
  state, and 4 removed `docs/watchdog_log.md` lines. The lane did **not** revert F2 — its base simply predates it.
- **Merge instruction (binding for the orchestrator):** integrate by `git merge`/rebase of `fr16-acc-fixes` onto
  current main, **never** by applying the `main..branch` diff or a squash-patch. A patch application would silently
  undo `ca8c913` (the F2 master amendment) and truncate the watchdog log. Nothing else in this review depends on it.
- Reported ACC scope is unaffected: F3's master coordinates are identical in the amended and the original master.

## 2. F1 — aligned jump stop (verified correct)

`SurfaceTransform.scrollTargetForPage` (`SurfaceTransform.kt:186`) is now `layout.pageTop[page]`; the centring
branch is gone. All jump call sites were traced and every one produces the aligned stop:

| Path | Route | Result |
|---|---|---|
| "Go to page…" dialog | `AppGraph.jumpToPage` (coerces 1..pageCount) → `scrollToPage(target)` `AppGraph.kt:530` | top-aligned |
| Pager prev/next arrows | `BottomBar.kt:126/133` (`coerceIn/coerceAtMost`) → `AppGraph.jumpToPage` | top-aligned |
| Quick-jump clamping | `jumpToPage` `coerceIn(1, maxOf(pageCount,1))` | in-range, top-aligned |
| Immediate jump | `DocumentSurface.scrollToPage(smooth=false)` → `scrollTo(…, targetY)` + `clampScroll` | top-aligned |
| Smooth jump | `scrollToPage(smooth=true)` → `OverScroller` `DocumentSurface.kt:551` | top-aligned ±≤1 px (see P2-1) |
| Page 1 | `scrollTargetForPage(0) = 0`, `minScrollY = 0` | page top at window top = master document start |
| Last page | `scrollTargetForPage(last) = pageTop[last]`, clamped by `maxScrollY = docHeight − visible` | bottom-aligned rest, see P3-1 |

Geometry agrees with the master: at 1236 × 1884 px (412 × 628 dp @3x, fit-width 2.0764 px/pt) the page top lands
at window row 0 (`= master y 88`), page bottom at 582.7 dp (`master 670`, master ledger rounds 582), next page top
at 593.8 dp → inside the 38 dp band (590 → master 678). `PageJumpMathTest` 7/7, `Fr16JumpStopMathTest` 6/6,
`Fr16JumpStopWitnessTest` 5/5 and `:ui` 55/55 all green (test-result XML inspected).

**Last page (lane-flagged as unavoidable):** the bottom-aligned rest is arithmetically forced (`h = 582.7 dp <
window = 628 dp` ⇒ `pageTop[last] > maxScrollY`), the old rule produced the same position, and no overscroll exists
in this surface. **Master-acceptable**, but it does leave 34.2 dp of page N−1's bottom undimmed above page N (the
peep only dims pages *after* the readout page) — legally a "previous-page strip" the master has no variant for.
→ **P3-1, owed to the UI/UX board**, not chargeable to this lane.

## 3. Companion rule in `currentPage()` (verified, with one behaviour change to record)

`SurfaceTransform.kt:166-172`: centre rule, plus "if the top-edge page is short (`h + gap < visible/2`) and is an
ancestor of the centre page, it is the current page"; slack `TOP_EDGE_SLACK_PX = 0.501` (`:266`).

- Math is right: `pageAtDocY` attributes a gap to the page above (`PageLayout.kt:78-83`), so the top-edge probe
  never picks up a page that has not started; for tall pages pinned to the top the centre always lands in the same
  page, so the exception is inert (A4 at fit-width: 582.7 + 11.1 = 593.8 dp ≥ 314 dp).
- No contradiction between readout and peep band can arise *by construction*: `drawPeepDim` (`DocumentSurface.kt:743`)
  reads the same `currentPage()`, so "never dim the page being read" holds for short pages too.
- Page 1 of a landscape-first document is correct (`scrollY = 0`, top page 0, centre in page 2 → returns 0), which
  is the exact failure the exception exists for.
- Recorded behaviour change (not a defect against the master, which has no short-page variant): for **wide/short
  pages** the readout now flips at the *top edge* instead of the centre on the **manual scroll path** as well — with
  an all-landscape document the readout trails the centre by up to ~3 pages. The KDoc sentence "the manual scroll
  path keeps its centre-line page flips" is therefore only true for taller pages. → **P3-2**: document it in
  `reports/UX_FR16.md`/the FR-17 note and inform the UI/UX board; no witness covers the manual-scroll flip on a
  short-page document.

## 4. Findings

### P2-1 — `TOP_EDGE_SLACK_PX` is a *pixel* constant applied in *document-point* space: the smooth jump onto a short page can announce the successor

- `SurfaceTransform.kt:169`: `pageAtDocY(scrollY + TOP_EDGE_SLACK_PX / scale)` with `TOP_EDGE_SLACK_PX = 0.501`
  (`:266`). In doc units the tolerance is `0.501 / scale`; at fit-width (`scale = 2.0764 px/pt`) that is
  **0.241 pt**.
- The OverScroller is **not** pixel-quantised: `scrollToPage` (`DocumentSurface.kt:547-551`) does
  `startScroll(scrollX.roundToInt(), scrollY.roundToInt(), 0, targetY.roundToInt() - startY, …)` — start and
  target are rounded **document points** (same unit convention as `onFling`, `:901-906`). The landing therefore
  differs from `pageTop[page]` by up to **0.5 pt = 1.04 px**, i.e. **up to 4× the slack**.
- Effect: for a jump onto a *short* page (landscape at fit-width) whose `pageTop` has a fractional part in
  ≈ (0.24, 0.5) — roughly a quarter of such pages — `scrollY = pageTop − δ`, `δ > 0.241 pt`, the top-edge probe
  misses the page, `topPage == centrePage − 1` fails the height test and the readout reports **page N+1** right
  after "Go to page N". The frame is correct to ~1 px (0.2–1.0 px of the gap shows at row 0); only the readout is
  wrong. The lane's own test pins the failure mode as expected behaviour:
  `Fr16JumpStopMathTest` "…whole-pixel landing" asserts `currentPage() == 2` at `pageTop[1] − 1 px / scale`
  — but models the landing error as *pixel*-quantised (`0.4 / scale`, `1 / scale`), which is the scale factor
  (~2.08) too small; the same class comment claims the slack absorbs "the smooth jump's whole-pixel landing".
- **Fix (one line, not FR-15):** express the slack in doc units (`0.501f` compared against `scrollY` directly), or
  use `max(0.501f, 0.5f) / 1f` i.e. a doc-point constant derived from the scroller's quantisation; keep the
  px-domain 0.501 only if the scroller is also moved to pixels. Add one witness: mixed document, `smooth = true`
  jump onto the landscape page, `currentPage() == that page` after `stepAnimation()`.
- Severity rationale: readout-only, reachable only for short pages, no master geometry violated → **P2, not
  blocking** for the re-ACC (ACC's F1 scenario is a portrait document), but it must be filed with an owner.

### P2-2 (process) — branch base predates `ca8c913`
See §1: merge, never patch. No lane defect.

### P3-1 — last page: 34.2 dp of the previous page undimmed above the page (document end)
Forced by the scroll bound; recorded in the lane report and in the witness KDoc. Owed to the UI/UX board with the
document-end question, not to this lane.

### P3-2 — short-page readout on the manual scroll path
See §3. Documentation/board item.

### P3-3 — peep depth 34.2 dp of the 38 dp band
A4 pitch 593.8 dp vs the master's implied 590 (master gap 8 dp vs the 16 pt layout gap) — identical to the
pre-fix value and already ACC F4 (data-driven, design seat). Unchanged, correctly not "fixed" here.

### P3-4 — tile-seam observation (lane's item 1): **not** confirmed as a harness artefact
The lane is right that the tolerance-10 scan is legitimate, but the mechanism is production code: neighbouring
tile **destination rects** abut sub-pixel, and the page's white paint shows through the seam (grey placeholder vs
white page paint = 6 levels, rows 531/1063/1594 = tile pitch). With real tiles the same seam would leak *paper*
through a *content* tile — a faint 1 px light line at every tile boundary, not only an artefact of absent tiles.
`DocumentSurface` is FR-15/P0-taboo, so: **owed to the FR-15 owner** as a diagnostic (real-tile render at a tile
boundary, e.g. via the `rasterize` path in `MainActivityMultipageWitnessTest`), classification "potential real
P3 render seam, severity ≤ P3, out of scope here". The lane's classification "harness artefact" is too generous.

## 5. F3 — pager arrows (verified exact)

`BottomBar.kt:126/133`: `glyphOffset` removed from both pager buttons, `PagerGlyphOffset` and the `DpOffset` import
deleted; the 24 dp chevron is now centred in its 48 dp target by `PdfSignerIconButton`'s default
(`Buttons.kt:148 glyphOffset = DpOffset.Zero`). Master extraction
(`docs/design/S02_fullwidth_light.svg:46-49`): targets `x='8'`/`x='64'`, `y='724'`, 48 dp; glyph groups
`translate(20,736)` / `translate(76,736)` with the same path data as the production icons →
**triangles 27–35 × 742–754 and 85–93 × 742–754, centres (31, 748)/(89, 748) on the track axis (track `y=744`, h 8)**.
That is exactly the master and exactly what the lane claims; `DockPagerGlyphWitnessTest` (4/4) computes it from the
production icon paths *and* the master file, with the legacy 21–29/79–87 box as a contrast assertion.
No collateral: `SideRail.kt:88/104` keeps both legacy landscape offsets (G8) and is pinned by its own test; the row-2
indicator, slider, pills and sidebar geometry are untouched (the only diff hunks in `BottomBar.kt` are the two
`glyphOffset` lines, the constant, the import and the KDoc).

## 6. Witness repair — legitimate, and stronger

`PageJumpMathTest` "short pages centre instead of top-aligning" did encode the off-master centring
(`assertTrue(t6 < top6)`). The replacement pins the master semantics with **equality** tolerances
(`pageTop[6]`, `0f`; `scrollY == pageTop[6]`; readout `6` after the jump, `6` while it owns the top, `7` at page
7's stop) and the report says so explicitly. Not a weakening — a tighter assertion against the correct authority.
The 15 new tests (6 + 5 + 4) do witness the master values, not the implementation: `Fr16JumpStopMathTest` compares
dp positions against the master frame (682.7/590/628, master 678–716), `Fr16JumpStopWitnessTest` draws the **real
surface** (real 6-page PDF, 1236×1884, NATIVE graphics) and pins row 0 = the page's own outline, the first
off-body row = its own bottom outline, gap rows = untouched background, the strip at 40 % to the last row, and
whole-frame equality of every stop against the page-1 start frame (rejecting the ACC's 111.3–692.7 / 12 dp frame),
`DockPagerGlyphWitnessTest` reads the master SVG. Weaknesses noted (not blocking): the smooth-jump tolerance
`topTolerancePx = 0.5` is tuned to this fixture's rounding (0.5 pt = 1.04 px is the real bound, see P2-1), and the
whole-frame comparison cannot distinguish page content (all pages are placeholder grey by design — geometry is
what it witnesses).

## 7. Gates — sufficient

`build/fix_*.log` (7 gates, `EXIT=0`, START/END UTC + load, one at a time):
`:ui:testDebugUnitTest` 55/0, `:app:testDebugUnitTest` 309/0, `:app:frHarnessTest` 7/0, `:forms:test` 64/0,
`:export:test` 22/0, `:session:test` 43/0, `:app:assembleDebug` → APK 44,404,181 B.
Checked, not taken on trust: no `FROM-CACHE` line in the app/ui/harness logs; the three cached modules carry an
explicit `RERUN-FORCED` block (`MODE=--no-build-cache, test outputs deleted first`) after the cache pass — correct
handling, and the FROM-CACHE fact was disclosed rather than hidden. The stray-END bookkeeping slip is documented
verbatim (`build/fix_app_testDebugUnitTest.log:190` NOTE) and is cosmetic. The post-gate edit is proven to be
**comment-only and confined to one test file**: `stat` shows `SurfaceTransform.kt` 02:33, `BottomBar.kt` 02:30,
`PageJumpMathTest` 02:31, `Fr16JumpStopMathTest` 02:43, `DockPagerGlyphWitnessTest` 02:36 — all *before* the last
gate (03:21:34); only `Fr16JumpStopWitnessTest.kt` is at 03:23, and the post-gate re-run executed exactly that
content (test-result XML: 18 tests = 5+6+7, 0 failures, matching `build/fix_dev_post_gate_comment_check.log`).
Working tree clean, everything committed. **Sufficient for merge** (the instrumented E2E gate stays with the
emulator seat — the androidTest suite has no centring assertion and `scrollToPage(5) → currentPage == 5` still
holds, so no E2E risk detected).

## 8. FR-15 integrity — confirmed

`git rev-parse main:…/DocumentSurface.kt` = `fr16-acc-fixes:…` = `65d24f9:…` = `ebb55f19…` — **byte-identical**.
No other FR-15/FR-16 surface file is touched (`SurfaceTransform`, `PageLayout` is untouched as well).

## 9. Owed / follow-ups (in order)

1. **P2-1** `TOP_EDGE_SLACK_PX` unit fix + one smooth-jump-onto-short-page witness — owner: FR-16 repair/FR-17 lane,
   one-line change in `SurfaceTransform` (not FR-15).
2. **P3-2** short-page manual-scroll readout: record in the FR-17 note and with the UI/UX board.
3. **P3-1** document-end composition (previous page's strip undimmed above the last page): UI/UX board question.
4. **P3-4** tile-seam diagnostic with real tiles — the FR-15 owner.
5. **P3-3** peep depth 34.2 dp vs the 38 dp band — unchanged ACC F4, design seat.
6. Orchestrator: merge (not patch) so `ca8c913` and the watchdog-log commits survive.
