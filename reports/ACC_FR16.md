# ACC — FR-16 full-width document viewer (S02 full-width) — UI/UX acceptance, iteration 1

- Board: FR-16 ACC acceptance seat (visual acceptance judge, fresh instance, author ≠ reviewer), 2026-12-04 00:10–02:20 UTC.
  Candidate main `0821389` (candidate content `3e4c1f6`); main HEAD moved to `4d5c2fe` during the run with an empty
  `app/ ui/ core/ ui-preview/` diff against `0821389` — the verdict applies to both.
- Standard: frozen masters `docs/design/S02_fullwidth_light.svg` / `S02_fullwidth_dark.svg` (client directive
  2026-11-27: masters are THE design standard — composition, colour roles, hierarchy, action shapes; whole-screen
  side-by-side, never isolated widgets). Pixel ledger 24 + 56 + 8 + 582 + 46 + 176 + 24 = 916; 56 dp bar, 176 dp dock,
  page window x = 0, w = 412.
- Evidence (committed): `reports/acc_fr16/01…14_*.png` (master left, blue border | app right, red border; 1/2 scale,
  sheet px × 2 = raw px; raw px ÷ 3 = dp), `reports/acc_fr16/SHA256SUMS`.
  Evidence (custody, git-ignored): `artifacts/acc_fr16/` — full-res renders 1236 × 2748 (`renders/`), rasterised
  masters, `facts.txt` (FACTS / SAMPLES / RETURN lines), the harness `AccFr16RenderTest.kt`, `SHA256SUMS` (18).
- Method: no emulator was touched (E2E seat owns emulator-5560). Robolectric screenshot harness in the throwaway
  worktree `wt/acc_fr16_judge` @ `0821389` (removed after the run; nothing of it is on main): the PRODUCTION
  `PdfSignerApp(graph)` over the real `AppGraph`, `DocumentSurface` and `PdfRendererTileSource`; only the renderer
  backend is swapped (platform `PdfRenderer` does not exist under Robolectric) for pdfbox-android behind the
  production tile matrix; fixture `fixtures/out/multipage.pdf` (6 A4 pages). 1236 × 2748 @ density 3.0 = 412 × 916 dp,
  system bars emulated as 24 dp status + 24 dp navigation (px 72 / 72, verified in `facts.txt`), real two-pointer and
  single-pointer `MotionEvent` streams, Robolectric clock driven in 16 ms frames. Compose runs on a harness-owned
  `Recomposer` whose frame clock the test pumps (the platform `AndroidUiDispatcher`/Choreographer path does not tick
  under Robolectric's paused looper — compositions stayed stale; root-caused and documented here for the next seat).
  Throwaway-only build edits (never on main): `minSdk 37 → 34` in six modules, `isIncludeAndroidResources = true`.
  5 tests / 14 frames, all green; `tiles requested == delivered` asserted for every frame.

## Verdict

| # | State (sheet) | Light | Dark |
|---|---|---|---|
| 1 | Fit-width portrait, document start, 100 % — `01` / `03` | **PASS_WITH_CHANGES** (P1 dock row 2, P2 pager arrows, P3 peep height) | **PASS_WITH_CHANGES** (same; non-page regions = master) |
| 2 | Page-aligned stop after the page jump ("Page 3 of 6", "Page 4 of 6") — `02` / `04` / `11` | **REJECT** (P1 jump-stop composition + P1 dock row 2) | **REJECT** (same) |
| 3 | Zoomed 200 % mid-pinch, chrome yielded — `05` / `06` | **ACCEPT** (no master variant; resting master used for the slots) | **ACCEPT** (same) |
| 4 | Chrome return after settle, 400 % cap, beyond-cap, slider seam, back to fit — `07` / `08` / `12` / `13` / `14` | **ACCEPT** (P3 thumb/label touch at 400 %) | not judged (same code path; `06` covers the dark yielded state) |
| 5 | Gesture younger than 100 ms, single-finger scroll — `09` / `10` | **ACCEPT** | not judged (same code path) |

**Overall: REJECT** — two P1 master deviations in the resting fit-width states (jump-stop page composition; dock row 2
without the outlined field and "Go" pill). The FR-16 contract itself — 56 dp bar with status scrim, 176 dp dock,
full-bleed page window, yielding chrome (> 100 ms two-pointer only, slots kept, return ≤ 450 ms), 400 % cap,
fit-width start — is visually and functionally proven in both themes. Dark non-page regions equal `S02_fullwidth_dark`.

## DARK RULE (deputy exec-8b475b48, 2026-12-03 21:20 UTC — applied verbatim)

> Judge full-width geometry, yielding chrome, and every non-page region strictly against frozen S02_fullwidth DARK.
> White PdfRenderer bitmaps are legitimate paper content and must not be inverted or failed. For exposed
> pagePaint/placeholder areas, explicitly record white versus master #2B2930 with #49454F outline as an open
> PRE-EXISTING P1, linked to docs/OWED_ITEMS.md; exclude only that legacy page-region colour mismatch from tonight's
> FR-16 gate. Do not call the page region master-conformant, approve the dark treatment, or close/waive the P1; any
> new FR-16 geometry or chrome mismatch still fails.

Applied: **OWED-DARK-PAGE stays an open PRE-EXISTING P1** (`docs/OWED_ITEMS.md`, deputy exec-8b475b48). In frames `B0`
/ `B_fit` / `06` the page region is white (#FFFFFF, paper bitmaps and the white `pagePaint` behind them, raw px
e.g. (300, 600) in `B0`) where the master draws the page body **#2B2930** with a **#49454F** outline; the app's page
outline IS #49454F (rows 264–265 = 88.0–88.3 dp and 2011–2013 = 670.3–671.0 dp at x = 3), the body colour is not
master-conformant. Excluded from this gate only; not waived, not approved. The dark peep strip reads #727074
(white @ 40 % over #141218) where the master reads #1D1B21 (#2B2930 @ 40 %) — same open item. Every other dark region
was judged strictly: see the table below.

## Pixel findings (dp; raw px in brackets; x = 3 / x = 600 columns and rows sampled by script, `artifacts/acc_fr16/`)

### P1 — F1. Page-aligned stop after the page jump centres the page instead of the master's top-aligned stop (states 2, both themes)
- Master (`S02_fullwidth_*`, DESIGN_FR16 §4.2): page x 0–412, **y 88–670**; 8 dp gap; **46 dp next-page peep 670–716
  (38 dp band 678–716) at 40 %**; nothing above the page.
- App after `scrollToPage(n)` for n ≥ 2 (frames `A_fit_light_p3_aligned`, `D2_fit_light_p4_aligned`,
  `B_fit_dark_p3_aligned`; "Page 3 of 6" / "Page 4 of 6" in bar and row): previous page's bottom strip **y 88.0–99.0**
  white [264–297] + its outline 99.3–101.3 [298–304] (#CAC4D0 / #49454F) — an element the master does not have;
  gap 101.7–110.0; **page 111.3–692.7** [334–2078] (581.3 dp ✓ height, but 23.3 dp lower than the master's 88.0);
  outline 693.0–695.3; gap 695.3–703.7; next page only **704.0–716.0 = 12 dp** at 40 % (#FEFAFF light / #727074 dark)
  instead of 38 dp.
- Cause (source): `SurfaceTransform.scrollTargetForPage` centres a page shorter than the viewport
  (`top − (visibleDocH − h) / 2`): 628 dp window − 582.7 dp page = 45.3 → 22.65 above and below. The rule predates
  FR-16 but the FR-16 master defines the jump stop; page 1 only matches the master because the clamp pins it to 0.
- Not covered by the witnesses: `Fr16PeepWitnessTest` pins the aligned stop at scroll 0 (page 1) and a manual pan.

### P1 — F2. Dock row 2 lacks the master's outlined page field and "Go" pill; "of N" sits where the pill belongs (all resting states, both themes)
- Master / DESIGN_FR16 §4.3 row 2: "Go to page:" x 24 baseline 810; **page field x 132–188 × y 780–828, 1 dp #79747E
  outline**; **"Go" pill x 196–260 × y 780–828, filled primary**; "of 12" at x 268.
- App (every frame with chrome, e.g. `D2`): label ink 24.7–94.7 × 799.0–812.0 ✓; page value ink 156.3–164.3
  (centred 160 ✓) drawn as **plain text — no field outline anywhere in 128–192 × 778–832**; **no "Go" pill in
  190–270 × 778–832** (dock fill #F7F2FA / #1D1B20 throughout); "of 6" ink at **196.7–219.7** — the master's pill
  position.
- Origin: deliberate de-scope (UX_FR16 §4 P2 "hide by default"; `BottomBar.kt` `PageLabelRow` KDoc). The frozen
  master was not amended. Binding = master (precedent: ACC_FR121314 it-1, "Cancel absent from the master" = P1).
  For the orchestrator to route: restore the outlined field + "Go" pill, or have the design seat amend the frozen
  master first. Not a code defect; charged as an unamended master deviation.

### P2 — F3. Dock pager arrows 6 dp left / 6 dp above the frozen master (all resting states)
- Master triangles: prev 27–35 × 742–754, next 85–93 × 742–754 (centres (31, 748) / (89, 748) = on the slider axis
  y 748, inside the 48 dp targets x 8 / x 64, y 724).
- App (filled triangles, shape ✓): prev **21–29 × 736–748**, next **79–87 × 736–748** [63–87 × 2208–2224] — centres
  (25, 742) / (83, 742): **−6 / −6 dp** in both axes, visibly above the thumb axis (cy 748).
- Cause: `PagerGlyphOffset = DpOffset((−6).dp, (−6).dp)` reproduces the OLD master's quirk
  (`S02_document_surface_*` `translate(30,658)`; reports/T13a.md). The FR-16 frozen master does not have that quirk.

### P3
- F4. Peep height at the document start: next page 681.7–716.0 = **34.3 dp** at 40 % (#FEFAFF = white @ 40 % over
  #FEF7FF ✓; dark #727074) vs master 38 dp (678–716); page 88.0–670.7 ✓, gap 8.3 dp (master 8), page pitch 593.8 dp
  (master 590). ≤ 4 dp, data-driven (A4 582.7 dp); note for the design seat.
- F5. At 400 % the thumb (centre ≈ 316, r ≈ 10: 306–326 × 738–758; row 2271 primary 313–319) touches the zoom
  label ("4" stroke from x 325.0): inherent in the master
  geometry (track end 316 + r 10 > label x 324); design note, not charged.

## Matching — measured equal to the masters (light / dark unless stated)
- Frame: status scrim 0–24 gradient #959297 → #F7F2FA at 0 → 24 dp (master 0.4 black over #F7F2FA = #949196, Δ1);
  dark #111013 → #1D1B20 ✓. **Bar 24–80 (56 dp) #F7F2FA / #1D1B20**, edge-to-edge behind the status band ✓.
  Gap 80–88 (8 dp) surface #FEF7FF / #141218 ✓. **Page window y 88–716 (628 dp), x 0.0–412.0 full-bleed** (row 400 non-
  surface columns 0 → 412 in every frame) ✓. Dock divider 716.0–717.0 #CAC4D0 / #49454F ✓. **Dock 717–892 (176 dp with
  the divider) #F7F2FA / #1D1B20** ✓. Navigation band 892–916 surface (24 dp inset applied) ✓.
- Top bar glyphs = master to the pixel: back 24–40 × 44–60 [72–120 × 132–180], share 319–337 × 42–62, overflow
  377.7–382.3 × 43.7–60.3 (master: identical boxes). Title block x 65.0–163, cap top 39.0 (master 39.7), baseline ≈ 52,
  16 sp; subtitle 65.0–124.7 × 60.7–72.7 = master rows 60.7–72.7 exactly, 12 sp #49454F / #CAC4D0.
- Zoom row: track 744–752 (h 8) #E6E0E9 / #37343E; thumb r ≈ 10 (#6750A4 / #D0BCFF) centred on cy 748 at x = 120
  (100 %), 172.3 (180 %), 185 (200 %), 316 (400 %) — linear over the master track 120–316, thumb centre = active end ✓;
  label ink 325.0–355.0 × 743.0–752.7 ("100 %" / "180 %" / "200 %" / "400 %", master "75 %" x 324 baseline 752) ✓.
- Row 2 label ✓ (see F2 for the rest). Row 3 pills: **16.0–137.3 / 145.3–266.7 / 274.7–396.0 × 836–884** (master
  16–137 / 145–266 / 274–396, h 48, rx 24) ✓, labels centred 76.8 / 205.8 / 335.0 (master 76.5 / 205.5 / 335),
  fill #E6E0E9 / #37343E, text #1D1B20 / #E6E0E9 ✓ (unselected roles).
- Document start page geometry (state 1): page 88.0–670.7 with 1 dp #CAC4D0 / #49454F outline at 88 and 670.3,
  peep at 40 % — see F4.

## Function verified from the renders (`artifacts/acc_fr16/facts.txt`)
| Check | Evidence | Result |
|---|---|---|
| Fit-Breite start at 100 % | `A0`, `B0`: zoom = 100, scale = fit = 2.076349 | ✓ |
| Chrome yields only in a two-pointer gesture older than 100 ms | `SAMPLES`: 0…95 ms `chromeHidden = false` (frame `C1` at 31 ms / 180 %: bar + dock fully drawn), 111 ms `true` (frame `C2`: bar, scrim, divider, dock, pills all = surface #FEF7FF / #141218, i.e. alpha 0; window 88–716 unchanged — slots kept, no expansion) | ✓ |
| Never on a single-finger scroll | `D1` (scroll to page 2): `chromeHidden = false`; bar #F7F2FA, scrim #959297, dock #F7F2FA drawn | ✓ |
| Chrome returns ≤ 450 ms after settle | `RETURN` (dock fill at (200, 730) after the fingers lifted): 79/143/207 ms surface, 301 ms fading #FDF6FE, **425 ms #F7F2FA** | ✓ |
| 400 % cap reachable | `C4`: zoom = 400 (scale 8.305396 = 4 × fit) after further real × 2 pinches, each clamped at the cap | ✓ |
| Beyond the cap unchanged | `C5` after one more × 2 pinch: zoom = 400; frames `C4`/`C5` byte-identical (sha256 `a7d00e29…`) | ✓ |
| Slider seam | `D3`: slider → 400, `D4`: back to 100 (scale = fit); label and thumb follow | ✓ |
| Peep band at aligned stops, 38 dp | page 1: 34.3 dp at 40 % (F4, P3); jump stops n ≥ 2: 12 dp (F1, P1) | ✗ (F1) |
| BottomDock intact | all three rows at master positions in every non-yielded frame; divider 716; nav inset 24 | ✓ (F2/F3 charged) |
| Live recomposition | `recomposeChanges` rises per state, `recomposerActive = true`; labels follow zoom/page in every frame | ✓ |

## Not charged (state, data or harness — no design delta)
- Status-bar glyphs ("09:30", "5G 100 %") and the navigation gesture pill are SystemUI; Robolectric draws neither.
- Master shows Pen selected (#EADDFF / #4F378B); the app opens in Browse with no mode pill selected — state variant.
- Master placeholder art vs the real fixture content; white `PdfRenderer` paper in dark = legitimate content.
- Transient zoom chip ("Page N of M", 1.5 s) is not part of the resting master; absent at rest as specified.
- Status-bar icon contrast while the chrome is yielded is not verifiable without SystemUI (open note for device testing).
- Robolectric text rasterisation (fallback font LiberationSans for Helvetica) — glyph widths of the fixture text only.

## Harness notes for the next seat
- Compose under Robolectric's paused looper: the platform frame path (`AndroidUiDispatcher` → Choreographer vsync)
  delivers frames seconds apart or never, leaving compositions stale (labels/alpha stuck) while the View tree still
  draws. Compose under a harness `Recomposer(Dispatchers.Main.immediate + BroadcastFrameClock)` and pump
  `sendFrame` per 16 ms clock step; the coroutine that runs `runRecomposeAndApplyChanges()` must itself carry the
  frame clock in its context, or it dies with "A MonotonicFrameClock is not available".
- Emulated system bars: set `ViewRootImpl.mLastWindowInsets` and push the same `WindowInsetsCompat` into Compose's
  `WindowInsetsHolder.viewMap[AndroidComposeView].update(…)` before each frame; capture after an inline
  `sendFrame` + manual measure/layout, never after a platform traversal (which recomputes zero insets).
- Each two-pointer `ACTION_MOVE` costs one 15 ms Robolectric frame of clock; sub-100 ms frames must be taken with
  zero-time frames. The 200 ms + 250 ms chrome return needs ~30 pumped frames after the fingers lift.

## Open items for the orchestrator
1. F1 (P1) — jump-stop composition: align the page top to the window top for the jump (and the dock pager), or amend
   the frozen master; engine change in `SurfaceTransform.scrollTargetForPage` + `Fr16PeepWitnessTest` extension to
   n ≥ 2.
2. F2 (P1) — restore the outlined field + "Go" pill or have the design seat amend `S02_fullwidth_*` (deputy ruling
   required; UX_FR16 §4 P2 vs frozen master).
3. F3 (P2) — drop `PagerGlyphOffset` for the FR-16 dock (master has no quirk there).
4. OWED-DARK-PAGE (pre-existing P1) — unchanged, open, excluded from this gate only.
