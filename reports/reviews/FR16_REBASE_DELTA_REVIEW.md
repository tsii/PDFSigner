# FR-16 — L2 rebase + repair delta review (complex review, author ≠ reviewer, read-only)

- **Reviewer seat:** L2 complex-code review, fresh instance; no line of the reviewed delta was written by this seat.
- **Target:** `/home/dev/PDFSigner/wt/fr16`, branch `fr16-fullwidth` @ `e505ade` (HEAD).
- **Delta under review:** (a) the rebase-resolution range pre-rebase `ce5e060` → rebased `4576dd5` (conflict resolution of
  `DocumentSurface.kt` against merged FR-15), (b) repair `17e8202` (peep witness scaffold) + report `e505ade`.
- **Authority read:** merged main (`4b1a881` FR-15 viewport fix; main head `8f3a0e4`), `docs/design/S02_fullwidth_{light,dark}.svg`
  (frozen masters), `reports/UX_FR16.md` G1–G8, `reports/FR15_L1_DELTA_REVIEW.md`, `reports/FR16_IMPL.md` §8, and the earlier
  `reports/reviews/FR16_L2_REVIEW.md` (this seat).
- **Not re-litigated (orchestrator-verified):** full `:app` suite 298 tests / 297 green, the single RED is FR-15's
  `Fr15SurfaceWitnessTest>T2` under load (test-only, FR-15-owned, fix in flight elsewhere).

## Verdict: **PASS_WITH_CHANGES**

No P0. The rebase resolution is clean (FR-15 byte-intact), the zoom band still holds on all three user paths, and the peep
witness deviation is **accepted** — with the conditions below. One carried P1 (pre-existing, not delta-introduced) still blocks
the ACC dark comparison, and one open product question (peep content at quiescence) must be answered by a named E2E check.

## 1. FR-15 preservation through the rebase — **INTACT (P0 check: none)**

Measured, not asserted from the report text:

| Probe | Result |
|---|---|
| `git diff main..HEAD -- .../document/DocumentSurface.kt` | 203 insertions / **3 deletions**, all FR-16: the old `pageBorderPaint` comment+colour (→ themed tokens), and `onScale`'s `t.zoomAt(…, t.scale * detector.scaleFactor)` (→ clamped form). No hunk in the FR-15 regions. |
| Rebase-overlap analysis: `git diff --name-only 9670f3d..035db87` ∩ `git diff --name-only 035db87..HEAD` | **exactly one file** — `DocumentSurface.kt`, i.e. the single conflicted file. Nothing else FR-16 touches was touched by the FR-15 merge, so no silent textual drop was possible elsewhere. |
| FR-15-owned regions in HEAD, byte-identical to main | `scheduleSettledWatchdog` 192–206, `emitTileAudit`/audit dedupe 208–229, `requestVisibleTiles` (cancel+dedupe, hit 1231–1272), `visibleUserRect` (both call sites, request 1258 / draw 691; helper 1285–1310), fallback request 1337–1360, `cropToOriginalRect` 1429, fallback delivery/heal 1383–1440, `recheckSettledTiles` 1477. |
| FR-15-owned tests | `Fr15SurfaceWitnessTest`, `SurfaceTileRetryTest`, `SurfaceSettledWatchdogTest` not modified by the delta (`git diff --name-only main..HEAD`). |

The one place the resolution had a real choice — `docRectOf` visibility (`private` in pre-rebase `0e6245e`, `internal` in FR-15's
witness-B seam) — resolved to FR-15's `internal` (`DocumentSurface.kt:786`). Correct direction.

## 2. Zoom band post-rebase — **HOLDS on all three paths, clamp before the tile request**

`clampToZoomBand` = `coerceIn(fitScale, zoomCeiling)`, `zoomCeiling = min(4 × fitScale, MAX_SCALE)` (`SurfaceTransform.kt:207–221`,
+46 lines, **0 deletions** in that file vs main ⇒ `MIN_SCALE`/`MAX_SCALE`/`setScale`/`zoomAt`/scroll clamps unchanged).

- pinch: `DocumentSurface.kt:922–930` — clamp inside `zoomAt`, then `afterScrollChanged()` → `requestVisibleTiles()` (`:1490–1491`);
- dock slider: `:831–836`;
- double-tap: `:842–856`.

Tile pipeline untouched: `TileGrid` not in the diff; `git diff main..HEAD` on `.../document/surface/` = `SurfaceTransform.kt`
only; draw path still `TileGrid.snapZoom(t.scale)` (`:678`, and `:1247` in the request path) exactly as merged main. Ordering is
"clamp → set scale → request", so no tile request can be issued for an out-of-band scale.

## 3. The peep scaffold deviation (`17e8202`) — **ACCEPTED**

Scope verified: `git show --name-only 17e8202` = **one test file** (`Fr16PeepWitnessTest.kt`), 0 production lines; `e505ade` =
`reports/FR16_IMPL.md` only.

Master semantics, still literally pinned after the change (file read, not report text):
38 dp → band top row 1770 = 1884 − 114 px (`assertEquals(bandTop, boundary)`, `114 px`, `38.00 dp ±0.01`); 40 % ±1 of the
**content** (`expectedPaper = round(0.4 × content)`); 30 %/50 %/undimmed discriminators kept (`abs(paper − content×0.5) > 10`,
`…×0.3 > 10`, `paper×2 < content`); centre-page-never-dimmed and last-page-no-peep untouched; G8 now **stricter** (strip ==
opaque body ±0 *and* > 50 levels from the 40 % blend) instead of depending on the fixture rendering paper white.
Where the undimmed reference comes from is a scaffold choice, not an expectation: it is read from the frame (the same
placeholder pass that the band-height test cross-pins at row 1742, where the strip is still above the band).

Root-cause claim independently supported: I ran the same classes on HEAD at load 2.3 —
`Fr16PeepWitnessTest` **6/6**, `Fr15SurfaceWitnessTest` **13/13** (T2 green on a calm host, consistent with the load-flake
diagnosis), `SurfaceTileRetryTest` 5/5, `SurfaceSettledWatchdogTest` 3/3, `Fr16ZoomBandWitnessTest` 18/18; `:ui:testDebugUnitTest`
EXIT 0, 51 tests (7 classes). The FR-15 fix-1 placeholder coverage (0559ce7) legitimately paints the peeking strip, so 232 is a
*loading* state and not a peep property — the pre-rebase witness had frozen the pre-fix artefact.

Why I do not reject it: the only integration change that would have turned the old witness green is moving or suppressing the
FR-15 placeholder band in the peep strip — i.e. re-breaking FR-15 fix 1 — which is a real regression, not a fix. The deviation
is instruction-level, not spec-level, and is flagged for veto (`git revert 17e8202`, one test commit).

## 4. OPEN product question for the candidate E2E — **explicitly flagged**

**Robolectric shows dimmed PLACEHOLDER grey in the peep band because no tile is served (NoTiles fixture).** On the real emulator
at quiescence the band **must show the actual next-page content** (dimmed paper + ink, as the masters draw it: light
`<rect fill='#FFFFFF' stroke='#CAC4D0'>` plus a `#CAC4D0` line; dark `fill='#2B2930'` plus `#49454F` line, group `opacity='0.4'`).
Mechanism check: `requestVisibleTiles` iterates **every page intersecting the viewport** (`DocumentSurface.kt:1258–1272`) and the
draw path uses the same `visibleUserRect` per page (`:684–691`), so the peeking page's sliver *is* in the visible request set.
A permanently grey band would therefore be a genuine P1 (tiles never cached / retries exhausted for the peek sliver), not a
cosmetic difference.

**The discriminating E2E check — add as `L2.4` to `reports/FR15_E2E_PLAN.md` (Phase L2 has no peep check today):**
*"peep-band settled-content check"* — page-aligned stop, fit-width, settled ≥ 5 s, audit line `pending=0` and
`cachedVisible == visible` for the peeking page; capture at +5 s and +10 s. In the band (window-relative y 590–628 dp = screen
678–716 dp) inside the next page's horizontal extent:
- **FAIL (permanent placeholder):** band is uniform (`max − min` luminance < 8) **or** equals the placeholder signature
  `0.6 × surface + 0.4 × #E8E8E8` (the value this review's Robolectric frame shows), at +5 s **and** +10 s;
- **PASS (settled content):** ≥ 2 luminance clusters spread ≥ 40 levels **and** the band matches
  `0.4 × (same page rendered undimmed) + 0.6 × surface` against the oracle capture (scroll page N+1 alone to the top, capture
  undimmed, apply the 40 % transform);
- **PASS (not an in-flight frame):** the +5 s and +10 s captures are pixel-identical in the band.

Until that check runs, the candidate must not claim master equality for the peep band.

## 5. G1–G8 re-hold after the rebase — **hold, with two wording/attribution P3s (see findings)**

Unchanged by the delta (the rebase touched only paints/hooks adjacent to FR-15, none of the guard seams): G1 one
`SurfaceTransform` (`:629` save/concat/restore, `scratch` `:875` double-tap goes through `screenToUser`), G2 `GestureDetector`
except `onDoubleTap`, G3 `autoPanExcessPx` on live bounds, G4 `overScrim` slot (window bottom 716 > sheet top 640, as re-argued),
G5 S06 `FreeTextSheetHeight` 276, G6 absent-by-scope (highlight), G7 no field-derived chrome, G8 landscape branch + portrait-only
peep guard (`drawPeepDim` returns in landscape, `:740`). Geometry tokens themselves are master-pinned by
`FullWidthGeometryWitnessTest` (412 / 56 / 8 / 628 / 582 / 46 / 176) — 9/9 green.

## Findings

| # | Class | Finding | Evidence |
|---|---|---|---|
| 1 | **P1 (carried, NOT delta-introduced)** | Dark-theme page fill is hardcoded white against the frozen dark master `#2B2930`, and FR-16's new peep band makes the error conspicuous exactly where the master draws content: master band ≈ `0.4 × (43,41,48) + 0.6 × (20,18,24)` ≈ 29; ours ≈ `0.6 × (20,18,24) + 0.4 × 255` ≈ 114 (Δ ≈ 85). Pre-existing line (`pagePaint … Color.WHITE`), untouched by main and by both delta commits, but the whole-screen ACC comparison will fail in the band on the dark master. Owner L1/L3 (page-fill token), must be ruled before ACC. | `DocumentSurface.kt:242` (`pagePaint … Color.WHITE`); `docs/design/S02_fullwidth_dark.svg:37–41`; also the light master's band is near-invisible paper-over-surface, so a wrong page fill is only visible in dark. |
| 2 | P2 | The peep band's *content at quiescence* is unproven by any gate (Robolectric cannot serve tiles). Add E2E `L2.4` as specified in §4 of this review; a permanent grey band is a P1 defect. | `reports/FR15_E2E_PLAN.md:146–156` (no peep check); `DocumentSurface.kt:740–763`; `Fr16PeepWitnessTest` header "Tiles are absent on purpose". |
| 3 | P3 | `SurfaceClipWitnessTest` now derives **both** sides of the chrome-clearance inequality from the production dimension tokens (`24 + TopBarHeight + PageTopGap` vs `24 + TopBarHeight`, 88 ≥ 80), so the inequality is arithmetic and can no longer catch a wrong token. Acceptable only because the token values are master-pinned separately; keep the pin and add a note. | `app/src/test/.../SurfaceClipWitnessTest.kt` (viewport/chrome block); `FullWidthGeometryWitnessTest` 412/56/8/628. |
| 4 | P3 | Terminology collision: the peep witness calls its landscape test "**G8**", but UX_FR16 G8 is the *landscape rail cap*; the peep guard is a FR-16 design item, not G8. Also `FR16_IMPL.md` §4 still maps **G6** to "empty-field highlight", while UX_FR16 G6 is the auto-pan/clipped-edge re-test at fit-width — the evidence for that sits in the G3 row. Retitle, so the guard ledger is not read as "G6 absent". | `Fr16PeepWitnessTest.kt:250`; `reports/UX_FR16.md:139`; `reports/FR16_IMPL.md` §4 G3/G6. |
| 5 | P3 | Repair witness preconditions are fixture-scoped and should say so: `assertNear("the strip above the band is the current page's content", body, content, 1)` holds only because *both* pages are the placeholder pass under NoTiles (it equates the next page's strip with the current page's body). Discriminators are still valid; the label overstates a production invariant. | `Fr16PeepWitnessTest.kt` (band-height test, precondition block). |
| 6 | P3 | D2's residual geometry delta survives the repair unchanged and still needs an ACC ruling: next page starts at page-relative 593.8 dp (master 590) because `PageLayout.gapPt = 16 pt` is L1's contract ⇒ the band's first ~3.1 dp are inter-page gap, not page. | `reports/FR16_IMPL.md` §D2 + §8.3; masters `y='678'` = window-relative 590. |

## Scope discipline (focus 6) — clean

No tile-pipeline line or file touched: only `SurfaceTransform.kt` in the `document/surface/` package (+46, −0); `TileGrid`,
`TileCache`, `PageLayout`, `PdfBoxDocumentSource` and the render/audit/fallback/heal bodies are byte-identical to merged main.
The two delta commits are exactly as stated: `17e8202` = 1 test file, `e505ade` = 1 report. The three non-FR-16 files that
legitimately moved in the wider FR-16 range (`SurfaceClipWitnessTest`, `FrGhostWitnessTest`, `PageIndicatorBand.kt`) are the
re-pin/removal consequences of the new frame, and their original properties are retained (no-paint-above + no-over-clip;
ghost z-order re-argued with the numbers shown).

## Loop ledger / recommendation

- **Merge order:** nothing in the delta blocks a merge of `fr16-fullwidth` into main *after* the FR-15 T2 test fix lands (the
  branch's only RED is that fix's target).
- **Before the ACC/DoD gate:** finding 1 (dark page fill) must be fixed or explicitly ruled, and E2E `L2.4` (finding 2) must be
  run — the "matching-state render beside the master" gate cannot pass in dark otherwise.
- **Accepted deviation:** `17e8202` stands as-is; no revert requested. Veto remains a one-commit test-only revert if the
  orchestrator prefers the literal instruction over the measurement.
