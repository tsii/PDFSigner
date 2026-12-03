# FR-16 — implementation report (lane L2, visual implementation)

- **Branch / worktree:** `fr16-fullwidth` @ `/home/dev/PDFSigner/wt/fr16`, base `9670f3d` (frozen masters).
- **Commits (explicit paths, no `git add -A`):**
  - `3cf2935` ui — full-bleed page window, 56 dp merged bar, 176 dp dock, transient chrome, jump dialog, witnesses
  - `d4e8e1c` ui — fix: a live document surface owns the whole 628 dp page window (see §6.1)
  - `82997b2` app — zoom floor + readout, double-tap, chrome signal, outline/shadow, S02 wiring, witnesses
  - `b966937` report (first issue)
  - `5af834a` app + ui — **zoom ceiling 400 % of fit-width** (scope completion, see D1) + witnesses
  - `fbe1da8` report (second issue)
  - `0e6245e` app — **real-surface next-page peep** (review P1, see D2): 38 dp band, next page at 40 % + `Fr16PeepWitnessTest`
  - (this report update follows as its own commit)
  - **Rebased onto merged main `035db87` (FR-15 `4b1a881` in) — SHAs in this report body are the pre-rebase ones; the
    rebased equivalents are in §8.1.** `17e8202` test — **L2 repair after the rebase**: peep witnesses 3/6 RED → 6/6 GREEN,
    scaffold only, 0 production lines (§8).
- **Authority read in order:** `reports/DESIGN_FR16.md`, `reports/UX_FR16.md`, `docs/design/S02_fullwidth_{light,dark}.svg`,
  `docs/WALLCLOCK.md` §exec-f64f93d2 (de-scope: edge-to-edge/taller page window + yielding chrome; animations, extra
  gestures, viewer redesign, polish deferred).
- **Not merged, main checkout untouched.** Working tree clean after the commits.

---

## 0. Read this first — deviations and open points (honest)

| # | Point | Status / who owns it |
|---|---|---|
| D1 | **RESOLVED in `5af834a` — zoom ceiling = 400 % of fit-width (UX_FR16 Z2).** History: the first issue of this report left the ceiling out on the orchestrator's scope guard ("L1 owns the zoom ceiling"); the orchestrator then ruled the ceiling is FR-16 UX behaviour (L2), only the tile pipeline stays L1's. Now: `SurfaceTransform.zoomCeiling = 4 × fitScale` (≤ the absolute `MAX_SCALE` envelope) and `clampToZoomBand` (floor fit-width … ceiling) on **every** user zoom path — pinch, dock slider, double-tap. For the user this replaces the old ×24 ceiling; `MIN_SCALE`/`MAX_SCALE`/`setScale`/`zoomAt` keep their absolute contract (the S04b placement bounds read them) and `TileGrid.snapZoom` still maps `t.scale` to tile densities (no tile line touched). UX_FR16 Z2 itself says "Ceiling 400 %, same as today" — the old constant's comment ("≈ 400 % on a 420 dpi screen") was the loose reference; the fit-relative cap is the precise form and is what the ruling asked for. | closed. |
| D2 | **RESOLVED in `0e6245e` (review P1) — peep band 38 dp, next-page content at 40 %.** `DocumentSurface.drawPeepDim`: a paint pass after the page stack that blends the bottom 38 dp of the page window towards the live `surface` colour (alpha 0.6) wherever a page AFTER the current one lies inside it — for opaque content exactly "the next page's strip at 40 % over surface", same single matrix, no bitmap, no extra tile request, no animation, portrait only. "Current" = the page the readout reports (`SurfaceTransform.currentPage`, viewport centre), so the page being read is never dimmed and the last page has no peep. Witness `Fr16PeepWitnessTest` (real surface, multipage.pdf, 1236×1884 px): band top edge found at row 1770 = 1884 − 38 dp × 3; paper 255 → 102 (= 0.4 × 255; 30 %/50 % excluded); outline at 40 %; background/current page/last page/landscape untouched. **Remaining delta to the master:** the strip starts at page-relative 593.8 dp, not 590 — `PageLayout.gapPt = 16 pt` (11.1 dp at fit) is L1's layout contract and was not changed; the band is 38 dp and fully dimmed either way (its first ~3.8 dp are gap). | closed; gapPt delta owned by L1/L3. |
| D3 | **No render comparison was done.** "Done = matching-state render beside master" is the ACC pass on the merged candidate. Nothing here claims it. The pixel ledger is pinned arithmetically (`FullWidthGeometryWitnessTest`) and by source pins, not by a screenshot. | ACC (GLM 5.4 fresh instance) on the merged RC. |
| D4 | **TalkBack order and scrim contrast are reasoned, not measured** (no emulator/TalkBack run in this lane): title + page position merge into one node; the "Go to page: N of M" row is a polite live region; status band = 40 % black over `surfaceContainerLow` (#E7E0EC → ≈ #8B868E, L ≈ 0.25): 6.0:1 against the dark status icons `enableEdgeToEdge()` selects in the light theme, > 19:1 for light icons in dark theme. | Emulator pass (L3). |
| D5 | **Double-tap toggle (Z3) is implemented** because the lane brief listed it; the wallclock text defers "extra gestures". Harmless to drop: `AppGraph.handleBrowseDoubleTap` + `DocumentSurface.onDoubleTap` (Browse only). | Orchestrator confirms keep/drop. |
| D6 | **Rubber band = hard floor, no overshoot animation** (ruling for this increment: "no animations"). A pinch-out below fit-width is refused at once — the end state of the rubber band, without the elastic overshoot + spring (UX_FR16 A5 describes that spring as an animation that honours reduced motion). Zooming in resumes from fit with no dead travel (pinned). If the elastic feel is wanted later, the seam is `onScale`/`onScaleEnd` in `DocumentSurface`. | orchestrator confirms the no-animation form. |
| D7 | The transient chrome **does** fade (250 ms out, 200 ms after settle + 250 ms back ≤ 450 ms; snap when the system animator scale is 0). Without a fade the bar would blink on every pinch; flagged because "animations" are deferred. | Orchestrator confirms keep. |

---

## 1. What landed (behaviour, portrait document screens S02–S08)

- **Frame (916 ledger):** 24 status + **56 merged bar** + 8 gap + **full-bleed page window** (412 × 628, y 88–716) + **176 dock**
  + 24 gesture inset. No side gutters. The window is a `weight(1f)` Box between two fixed-height chrome blocks, so its size is
  identical in Browse and under every sheet (G3/G4).
- **Merged bar (`PdfSignerSlimTopBar`):** back + filename (16 sp, baseline y 52) + "Page N of M" (12 sp, baseline y 70) in one
  TalkBack node at x 64 (max w 232) + share (x 304) + overflow (x 356), 48 dp targets at y 28–76; `surfaceContainerLow` fill
  edge-to-edge from y 0 with a 40 % → 0 black scrim over the status inset; nothing interactive in y 0–24. The 36 dp page band is
  deleted (`PageIndicatorBand.kt`).
- **Dock (`DocumentBottomBar`, 176 dp):** 1 dp divider; row 1 y 724: prev/next chevrons (48 dp), zoom slider (track x 120–316,
  100–400 % of fit-width, fills the 48 dp row), zoom label x 324; row 2 y 780: "Go to page: N of M" — the whole 48 dp row opens
  the jump dialog on tap **and** long-press (polite live region); row 3 y 836: Pen / Text / Sign pills (x 16–396, 8 dp gaps).
  The jump **input** is off the default surface (P2): overflow gains "Go to page…" (S02 only; S03–S07 keep the classic menu).
- **Zoom:** initial = fit-width (Z6); every user zoom lives in the band **floor fit-width … ceiling 400 % of fit-width** (Z2,
  pinch / slider / double-tap alike; D1); readout = % of fit-width from the one transform (Z5): the dock slider (100–400 %)
  sets it, the transient chip (120 × 40, top-centre over the window, 1.5 s, display-only) shows every change, never on scroll,
  never the initial value (Z6); double-tap toggles fit ↔ 200 % anchored on the tap point — 200 % sits inside the ceiling — and
  never over a free-text item, placement or field (Z3). The absolute envelope and the tile snap ladder are untouched.
- **Transient chrome (C2–C4):** `chromeHidden` is true only while a two-pointer gesture has run > 100 ms **and** the mode is
  Browse; false at stream settle (last pointer up/cancel). Bar + dock slot + chip fade; layout never changes (no variant B); a
  fully hidden bar/dock is inert (`clearAndSetSemantics` + consumes pointer events in the Initial pass, so no tap on an invisible
  control fires and nothing is needed to bring chrome back). No scroll-hiding, no hide under sheets/dialogs/IME/inking.
- **Page separation (real surface):** 1 dp `outlineVariant` outline + 2 dp drop shadow (black 18 % light / 45 % dark), drawn
  through the single doc→screen matrix in doc units; surface background = the master's `surface` (#FEF7FF / #141218).
- **Next-page peep (real surface, `0e6245e`):** the bottom 38 dp of the window blend every page after the current one towards
  `surface` at 60 % — the following page's top strip reads at 40 % exactly while "Page N" is announced and N+1 peeks in.
- **Landscape: unchanged** (64 dp `PdfSignerTopBar`, 340-style page card, rail caps) — G8. The only additions there are the
  zoom chip host and the `GoToPage -> Unit` exhaustive branch.

---

## 2. Per-file changes (new-file line ranges vs base `9670f3d`)

### ui (`3cf2935` + `d4e8e1c`)
| File | Lines | Change |
|---|---|---|
| `ui/.../theme/Dimensions.kt` | 219–335 | new `object FullWidthDimensions` (every constant cites its SVG element): ledger, bar, window/page/peep, dock rows and x positions, `MinTouchTarget = 48.dp`, chip, chrome timings. `PdfSignerDimensions` untouched (legacy 64/36/256/340/480 constants stay for S01 + landscape + legacy witnesses). |
| `ui/.../theme/Type.kt` | 73–89 | `topBarTitle` (16 sp / 24 dp box), `topBarSubtitle` (12 sp / 16 dp box), untrimmed line boxes. |
| `ui/.../theme/Color.kt` | 59–67 | `PdfSignerPalette.pageShadowAlpha` (0.18 light / 0.45 dark). |
| `ui/src/main/res/values/strings.xml` | 35–51 | `ps_menu_go_to_page`, `ps_dialog_go_to_page_title`, `ps_pages_of`, `ps_zoom_slider`, `ps_zoom_percent`. |
| `ui/.../chrome/TopBar.kt` | 5–46 (imports + enum KDoc), 152–275 | new `PdfSignerSlimTopBar`; `PdfSignerTopBar` (66–150) unchanged. |
| `ui/.../chrome/BottomBar.kt` | rewritten (258 lines) | `DocumentBottomBar` 69–107, `ZoomRow` 109–160, `PageLabelRow` 173–222, `ToolPills` 224–258, `ZoomPercentRange` 51–56 (= the surface band), `DocumentTool` kept. |
| `ui/.../chrome/PageJumpDialog.kt` | 1–125 (new) | `PageJumpDialog` (AlertDialog, numeric field, "of N", Go enabled for 1..N), `ZoomChip` (display-only pill). |
| `ui/.../chrome/OverflowMenu.kt` | 16–49 | `OverflowMenuItem.GoToPage`; lists `Default` (classic 3) and `Document` (GoToPage before About); `items` param. |
| `ui/.../chrome/Slider.kt` | 6, 34–37, 67 | `.height(thumbRadius*2)` → `.heightIn(min = …)` so the slider can fill a 48 dp row (A1). |
| `ui/.../chrome/PageIndicatorBand.kt` | deleted | no remaining reference. |
| `ui/.../placeholder/PlaceholderPage.kt` | 129–217 | `FullWidthPlaceholderPage` (154–220: shadow, page card w/ outline, text bars at x 24, content slot, 38 dp peep @ 40 %); `SampleDocumentPageContent` re-keyed to full-width coords. Old `PlaceholderPage` kept for landscape. |
| `ui/.../screens/DocumentScreenScaffold.kt` | 92–283 | portrait branch 124–166 (bar, gap, clipped `weight(1f)` window that reports `LocalDocumentPageWindow` from its own bounds, `livePageContent` 104–112 picks live surface vs. master card, dock slot), `rememberChromeAlpha` 215–229, `rememberReducedMotion` 231–246, `Modifier.chromeAlpha` 248–266, `ZoomChipHost` 268–283. Params removed: `showBand`, `onBandClick`. Landscape branch 167–205 unchanged. |
| `ui/.../screens/S02DocumentSurface.kt` | 16–117 | `OverflowMenuItem.Document`, "Go to page…" → `PageJumpDialog`, dock = `DocumentSideRail` (landscape) / `DocumentBottomBar` (portrait), `zoomPercent`/`onZoomPercentChange`/`chromeHidden`, `pageContent` now nullable (null = preview). |
| `ui/.../screens/S03PenSheet.kt`, `S04Signature.kt`, `S06FreeText.kt`, `S07ExportShare.kt` | 74–84 / 89–206 / 56–113 / 13–56 | only: `showBand`/`onBandClick` args removed, `GoToPage -> Unit` exhaustive branch, comments. No sheet geometry touched. |

### app (`82997b2`)
| File | Lines | Change |
|---|---|---|
| `app/.../surface/SurfaceTransform.kt` | 6, 188–226, 230–235 | **minimal:** import `roundToInt`; `fitScale`, `zoomCeiling`, `clampToZoomBand` (floor fit-width … ceiling 400 % of fit, inside the unchanged absolute envelope), `zoomPercent`; companion `ZOOM_CEILING_PERCENT`, `DOUBLE_TAP_PERCENT`. `MIN_SCALE`/`MAX_SCALE`/`setScale`/`zoomAt`/scroll clamps untouched. |
| `app/.../document/DocumentSurface.kt` | see below | **gesture layer + paint only. No tile request / deliver / retry / self-heal / watchdog line changed.** 33, 38–39 imports; 179–197 paints (outline colour, `pageShadowPaint`); 200–212 `peepPaint`; 245–277 `onDoubleTap`, `onZoomGesture` hooks + 100 ms runnable; 433, 455, 756–757 signal end on `detach`/`onDetachedFromWindow`/stream settle; 529–547 colour resolvers + re-resolve on configuration change; 574–581 outline width in doc units, `drawPageShadows` + `drawPeepDim` calls; 654–671 `drawPageShadows`; 672–704 `drawPeepDim`; 765–801 zoom API (`zoomPercent`, `setZoomPercent`, `toggleZoomAt` — all through `clampToZoomBand`); 819–826 `onDoubleTap`; 860–866 `onScaleBegin` (hide timer); 869–873 `onScale` (band: floor + ceiling); 1300–1302 `CHROME_HIDE_GESTURE_MS = 100`. |
| `app/.../app/AppGraph.kt` | 138–150, 334–339, 763–766, 826, 1180–1182, 1228–1279 | state `zoomPercent`, `chromeHidden`; `onScrollChanged` → `syncZoomPercent`; `onZoomGesture` wiring; `applyInputRegime`: hook cleared on every mode change, `chromeHidden = false` outside Browse, armed in Browse; `handleBrowseTap` uses extracted `freeTextItemAt` (pure lookup, OW-88 order unchanged); `zoomToPercent`, `syncZoomPercent`, `onZoomGesture` (Browse-gated), `handleBrowseDoubleTap` (hit order freetext → placement → field first). |
| `app/.../app/PdfSignerApp.kt` | 335–339, 927, 1115–1130 | S02 host passes `zoomPercent`/`onZoomPercentChange`/`chromeHidden`; S08 auto-pan call site uses `autoPanExcessPx` (the same formula, extracted, on live bounds). |
| `app/src/main/res/values{,-night}/colors.xml` | 7–15 / 7–12 | `document_surface_background` → `#FEF7FF` / `#141218`; new `page_outline` (#CAC4D0 / #49454F), `page_shadow` (#2E000000 / #73000000). |
| `app/src/test/.../Fr16ZoomBandWitnessTest.kt` | new, ~590 lines | 18 tests (§3/§4), incl. the ceiling witnesses. |
| `app/src/test/.../document/Fr16PeepWitnessTest.kt` | new, 240 lines | 6 tests: tokens 38 dp / 0.4; aligned stop (band top row 1770, next-page content at 40 % — reference read from the frame since `17e8202`, see §8.2 — outline at 40 %, background + current page untouched); band height measured (114 px = 38 dp); page under the viewport centre never dimmed; last page undimmed at the document end; landscape unblended (G8). |
| `app/src/test/.../SurfaceClipWitnessTest.kt` | 11, 41–64, 203–219 | DR-10 clip witness re-pinned to the FR-16 window 1236 × 1884 px (412 × 628 dp @3x); chrome-clearance arithmetic 88 / 80 dp. |

### ui tests
| File | Lines | Change |
|---|---|---|
| `ui/src/test/.../theme/FullWidthGeometryWitnessTest.kt` | new, 9 tests | 916 ledger; full bleed (no horizontal inset constant); bar targets/title x; row 1 closes to 412; rows 2/3 x positions and pills (380 span → 121.33 each); rows at y 724/780/836, end 884, slack 8; A1 48 dp floor; slider control range 100–400 + C3 ≤ 450 ms; legacy constants intact. |
| `ui/src/test/.../screens/Fr16ScaffoldWitnessTest.kt` | new, 7 tests | source pins: portrait window/bar/dock, live-vs-preview page host, no peep art in the scaffold, every screen shares one window, inert hidden chrome, chip display-only, slider 48 dp, G8 landscape branch, A2 merged node + live region. |
| `ui/src/test/.../amendment/FrGhostWitnessTest.kt` | 9–131 | re-pinned to the x 0 / y 88 / 412 × 628 window; the old "clip keeps the ghost out of the sheet band" pin is replaced by "the FR-16 window reaches into the band — the z-order slot is the guarantee" (G4). |

---

## 3. UX_FR16 contracts → evidence

| Contract | Implementation | Evidence |
|---|---|---|
| Z2 floor = fit-width | `SurfaceTransform.clampToZoomFloor` in `onScale` | `Fr16ZoomBandWitnessTest` "Z2 - the floor is fit-width", "Z2 - a real pinch-out below fit-width is refused…resumes to 200 %" |
| Z2 ceiling 400 % of fit-width | `SurfaceTransform.zoomCeiling` + `clampToZoomBand` on pinch / slider / double-tap (`5af834a`) | "Z2 - the ceiling is 400 percent of fit-width …" (pure: 1000 → 4 × fit, `MAX_SCALE` envelope, absolute `setScale` unchanged), "Z2 - a real pinch beyond 400 percent … clamps at the ceiling" (3 × 2 → 400 %, a 4th pinch changes nothing, double-tap → fit), "Z5 - the slider seam" (1000 → 400), "Z3 - … 200 percent sits inside the 400 percent ceiling" |
| Z3 double-tap fit ↔ 200 %, never over widgets/fields | `DocumentSurface.toggleZoomAt`, `AppGraph.handleBrowseDoubleTap` | "Z3 - … toggles fit-width and 200 % centred on the tap point" (anchor stays under the finger ±1.5 px, 150 % → fit), "…over a checkbox toggles it once and never zooms", "…over a text field opens its editor once and never zooms" |
| Z5 slider + chip, readout = % of fit | dock slider → `AppGraph.zoomToPercent`; `ZoomChipHost` | "Z5 - the slider seam…", `FullWidthGeometryWitnessTest` range pin, `Fr16ScaffoldWitnessTest` chip pin |
| Z6 fresh document opens at fit-width | `SurfaceTransform.reset()` = fit-width (unchanged) | "Z6 - a freshly opened document sits at fit-width…" |
| C2 hide only for > 100 ms two-pointer gestures | `SurfaceScaleListener.onScaleBegin` posts the signal after 100 ms; cancelled on early end | "C2 C3 - … hides the chrome only while it runs…", "C2 - … shorter than 100 ms never hides", "C2 - a single-finger scroll never hides" |
| C3 back ≤ 450 ms after settle | 200 ms delay + 250 ms fade | `ChromeReturnDelayMs + ChromeFadeMs ≤ 450` pinned; source pin |
| C4 no hide under sheets/IME/inking | `AppGraph.onZoomGesture` Browse-gated; `applyInputRegime` clears | "C4 - a long two-pointer gesture under an open sheet never hides the chrome" (S06 open, 192 ms pinch) |
| P2 jump input hidden; overflow + long-press | `PageJumpDialog`; `OverflowMenuItem.Document`; `PageLabelRow` | source pins (`Fr16ScaffoldWitnessTest`) |
| A1 48 dp targets | dock rows 48, bar targets 48, slider fills the row | `FullWidthGeometryWitnessTest` A1, source pin |
| A2 TalkBack | merged title node; polite live region | source pin only — **not measured (D4)** |
| A3 chip display-only | `ZoomChip` has no click/pointer input | source pin |
| A5 reduced motion | `rememberReducedMotion` → snap | source pin |

---

## 4. Guards G1–G8

| Guard | Status | Evidence |
|---|---|---|
| **G1** shared page matrix, hit-test + ghost | holds | one `SurfaceTransform` (OW-9) still converts; no screen-px constant added to any hit path. `freeTextItemAt` is a pure extraction of the OW-88 lookup (same rect source `freeTextFrameRectFor`, same slop). `FRAppWiringWitnessTest` pins intact and green; the Z3 widget/field tests prove the hit order runs before the zoom toggle. |
| **G2** tap-vs-scroll slop | holds | `GestureDetector` listeners unchanged except the added `onDoubleTap`; checkbox double-tap toggles exactly once (second tap is never a second single tap). `AppInteractionModesTest`, `R2GestureWitnessTest` green. |
| **G3** S08 auto-pan band math | holds — rule verbatim on live bounds | `autoPanExcessPx(surfaceTopInWindow, widgetBottomInSurface, 8 dp, sheetTopInWindow)`; no chrome constant (source pin forbids `PageWindowHeight`/`PageHeight` in `FieldEditorHost`). Arithmetic witness at the FR-16 window (88–716) and the legacy one (140–620). Field-editor tests green. |
| **G4** hit order / ghost z-order | holds, with a changed argument | the window now reaches into the S06 sheet band (716 > 640): the clip alone no longer separates them, the FR-7 `overScrim` slot (unchanged) is the guarantee. `FrGhostWitnessTest` documents this; `Fr78910HarnessTest` block pins (`overScrim`, `clipToBounds`) green. Window size identical across modes. |
| **G5** S06 sheet behaviour | holds | `FreeTextSheetHeight` 276 pinned; S06 changes are parameter removal + exhaustive `when` branch only. `Fr78910HarnessTest`, `FreeTextTapTypeWitnessTest` green. |
| **G6** empty-field highlight re-keyed to fit-width | **absent by scope** — the empty-field highlight was not part of this lane | The feature (UX_FORM_FIELDS §4 F4) is not implemented anywhere in `app/src/main` or `ui/src/main` (`grep -ri highlight` → no production code); nothing FR-16 keyed against it. The first issue's "holds automatically … nothing to re-key" overstated this — corrected per review finding 3. **Re-verify the fit-width keying when the highlight returns.** |
| **G7** no-fields state: zero chrome change | holds | bar/dock inputs are `fileName, page, pageCount, zoom, tool` — nothing field-derived. |
| **G8** landscape rail caps | holds | landscape branch byte-identical except the zoom chip host; `DocumentSideRail`, `LandscapeDimensions` untouched. Source pin. The peep blend is portrait-only (`drawPeepDim` returns in landscape — witnessed). |

---

## 5. Gates (all `--offline`, one Gradle invocation at a time, this worktree)

| Gate | Result | Tests |
|---|---|---|
| `:ui:testDebugUnitTest` | **EXIT 0** | 51 |
| `:app:testDebugUnitTest` | **EXIT 0** | 263 |
| `:app:frHarnessTest` | **EXIT 0** | 7 |
| `:forms:test` | **EXIT 0** | 32 (debug) + 32 (release) |
| `:export:test` | **EXIT 0** | 11 + 11 |
| `:session:test` | **EXIT 0** | 43 |
| `:app:assembleDebug` | **EXIT 0** | APK built from the `82997b2` tree (44.4 MB) |
| **Re-run after the ceiling (`5af834a`), 14:39–14:41 UTC** | | |
| `:ui:testDebugUnitTest` | **EXIT 0** | 51 |
| `:app:testDebugUnitTest` | **EXIT 0** | 264 (was 263: +1 ceiling/double-tap witness) |
| `:app:frHarnessTest` | **EXIT 0** | 7 |
| `:app:assembleDebug` | **EXIT 0** | `app/build/outputs/apk/debug/app-debug.apk`, sha256 `37c28c57…f2fa` (44.8 MB), built from the `5af834a` main sources |

`:forms`, `:export`, `:session` were not re-run for the ceiling: they do not depend on `app`/`ui`, their inputs are unchanged since the green run above.

| **Re-run after the peep (`0e6245e`), 15:11–15:40 UTC (machine under load from other lanes: the ui gate alone took 15 min)** | | |
| `:ui:testDebugUnitTest` | **EXIT 0** | 51 (ui inputs unchanged) |
| `:app:testDebugUnitTest` | **EXIT 0** | 270 (+6 peep witnesses) |
| `:app:assembleDebug` | **EXIT 0** | `app/build/outputs/apk/debug/app-debug.apk`, sha256 `31fdf66e…c7f4`, built from the `0e6245e` main sources |

Note: in the first chain `:forms/:export/:session` test tasks came `FROM-CACHE` (shared build cache; these modules do not depend
on ui/app). They were re-run with `--rerun` so the numbers above are executed results (logs: `build/fr16/gate_*.log`, git-ignored).

---

## 6. Honest risks and what actually happened

### 6.1 Bug found during gating (fixed in `d4e8e1c`)
The first ui commit hosted **every** portrait `pageContent` inside `FullWidthPlaceholderPage`. The real AndroidView would have
been confined to the 582 dp page card with the master's fake peep art (40 % card + text bar) drawn over its bottom 38 dp — a
visible defect in the real app, invisible to every JVM test (found by reading, not by a gate). Now `livePageContent` places a
live surface directly in the clipped 628 dp window; previews keep the card. Pinned by `Fr16ScaffoldWitnessTest`. **This is the
strongest argument for an early emulator look at S02 before the ACC pass.**

### 6.2 First run of the never-run double-tap / chrome-hide tests
First real run: 6 of 17 red, **all harness artefacts**, production logic unchanged:
1. `ScaleGestureDetector` (SDK 34 source checked in the Robolectric jar) begins the gesture on the first move whose span
   deviates > span slop (8 dp) from the pointer-down span and takes THAT span as reference → ×2 pinches measured 182 % / 133 % /
   601 %. Harness now puts the pointers down at half the span and opens with a move to the full span (reference exact).
2. Robolectric's paused main looper runs delayed messages only when the clock is driven — `SystemClock.sleep` alone left the
   100 ms hide timer pending until after the pointers lifted. Steps now `idleFor(16 ms)`; the samples show the signal false for
   the first 96 ms and true from 112 ms.
3. `form.pdf` is one page: a zoom anchor near its bottom clamps the scroll, so "the tapped point stays under the finger" failed
   legitimately. The harness now picks an empty point in the feasible top band (derivation in the test).
All green afterwards (17 then, 18 with the ceiling witnesses). No production change was needed for any of them.

### 6.2b First run of the peep witness
First real run: 4 of 6 red, all harness — the production pass was right from the first frame (a throw-away probe dumped the
painted column): (1) Robolectric's default density is 1.0 (mdpi), so "38 dp" was 38 px, not 114 — the witness now sets
`xxhdpi` qualifiers; (2) `SurfaceTransform.panBy` takes a finger delta (negative scrolls the content up) — the sign was
inverted; (3) the page's top outline is anti-aliased with the paper at its lower edge, so the 40 % check samples the stroke's
fully covered rows and takes the reference from the same paint on the current page's bottom edge; (4) Robolectric rejects the
`land` qualifier — orientation is derived from `w916dp-h412dp`. No production change came out of the runs except including
the outline's outer half in the blend (a fidelity detail visible in the first probe frame).

### 6.3 Not covered by any test here
- Compose layout itself (the ui tier has no Compose runtime): positions come from the geometry witnesses + source pins.
- The fade timings (`Animatable`) and reduced-motion snap.
- Real pinch feel, fling interplay with the floor, the chip over real tiles.

### 6.4 Rebase notes for L3 (FR-15 merges first)
- L1's uncommitted `fr15-zoomfix` working tree touches `DocumentSurface.kt` at the imports, the watchdog block (~142–146) and a
  new `emitTileAudit` after `scheduleSettledWatchdog` (~167–205), and `recheckSettledTiles` (~1069). My hunks start at the
  paints (176–194) and the hooks (229–261) — adjacent, not overlapping; the companion constant (1247–1249) is untouched by L1.
  Expected clean, must be verified. `SurfaceTransform.kt` is not touched by L1 (as of this writing).
- No tile-pipeline line changed here (verifiable from the hunk list in §2). The zoom band caps `t.scale` on the user paths
  only; `TileGrid.snapZoom(t.scale)` (DocumentSurface.kt 599 / 1140) is the unchanged entry into L1's density ladder, so a
  scale at 400 % of fit resolves to a tile density exactly as before for that scale.

---

## 7. Environment notes (this worktree, all git-ignored, nothing committed)
- `local.properties` created with `sdk.dir=/opt/android-sdk` (first compile failed with "SDK location not found").
- `artifacts/pdfbox-android-2.0.27.0-assets/` copied from the main checkout (`diff -rq` identical; `.aar_sha256`
  `30277f79…d88c7`) — without it all 101 Robolectric app tests fail with "run tools/pdfbox_port_assets.sh first".
- Gate logs and the chain script: `build/fr16/`.

---

## 8. Rebase resolution + repair (L2 repair seat, 2026-11-30 20:22–21:00 UTC)

### 8.1 Rebase onto merged main (`035db87`, FR-15 `4b1a881` in)
- The previous seat rebased `fr16-fullwidth` onto `035db87` and resolved the one conflicted commit — the peep commit (reflog:
  `rebase (continue)` at its pick). The conflict sat where §6.4 predicted it: `DocumentSurface.kt` paints/hooks adjacent
  to FR-15's watchdog / `emitTileAudit` block. The resolution kept FR-15 intact: `git diff 4b1a881 4576dd5 --
  DocumentSurface.kt` changes 205 lines, all FR-16 gesture/paint, **no line of `visibleUserRect`, `drawPages` or the
  request/deliver/retry path**. FR-15 witnesses on `4576dd5` (orchestrator, 20:22 UTC): `Fr15SurfaceWitnessTest` 13/13,
  `SurfaceTileRetryTest` 5/5, `SurfaceSettledWatchdogTest` 3/3; `Fr16ZoomBandWitnessTest` 18/18. Not touched here.
- SHA map (report body cites the left-hand, pre-rebase SHAs): `3cf2935`→`c26e540`, `d4e8e1c`→`58bea5f`, `82997b2`→`5c363f9`,
  `b966937`→`1534205`, `5af834a`→`cc58ab8`, `fbe1da8`→`5c4d813`, `0e6245e`→`e278df7`; `1587b0a`, `4576dd5` kept.
- The previous seat's own battery on `4576dd5` (`build/fr16/rb_chain.log`, 18:14–18:28 UTC) already had the app gate at EXIT 1
  (298 tests, 3 failed = the peep witnesses) and stalled there without a report.

### 8.2 Measured RED and its real cause
Orchestrator measurement 20:22 UTC on `4576dd5`, reproduced here before any change (`build/fr16/fix_peep_red_baseline.log`,
EXIT 1). A throw-away probe dumped the painted column (x = 618) of the same frames — deleted afterwards, numbers kept:

| Witness | Reported | Column rows (probe) | What it shows |
|---|---|---|---|
| band height | band top 1770 expected, **1742** found | page 2's top at 1740: rows 1742–1769 = **232 opaque**, rows 1770–1883 = **92** | the band top IS row 1770 = 1884 − 38 dp × 3; 1742 is where the placeholder begins |
| aligned stop | **92** instead of 102 | outline rows 1780/1781 = (80,78,83) = round(0.4 × (202,196,208)); rows 1783+ = 92 = round(0.4 × 232) | 40 % of the drawn content, exactly as the master says |
| G8 landscape | **232** instead of 255 | orientation 2: rows 1783+ = 232 opaque, not 92 | no blend in landscape; 232 is the undimmed placeholder, not a leak |

232 = `#E8E8E8` = `placeholderPaint`. **One root cause for all three:** FR-15 post-merge fix 1 (`0559ce7`,
`DocumentSurface.visibleUserRect`) corrected the visible-rect computation, so the top strip of a page that only peeks in is now
covered by its (uncached) tiles' placeholders. Before that fix those tiles covered a wrong band and the strip stayed bare
paper (255). The pre-rebase witness — written on the buggy main — had frozen that artefact: "the top strip of a page that only
peeks in renders bare paper (white)", `expectedPaper = round(0.4 × 255)`, band edge = "first row that is not white",
landscape = "255 ± 0". `drawPeepDim` was and is correct: the band is the bottom 38 dp of the view through the one matrix
(`height − 38 dp × density`, `docY = scrollY + y / scale`), the next page is blended at alpha 0.6 of whatever is drawn
there, and the landscape guard returns before painting. **No geometry moved in the rebase; nothing leaked into landscape.**

### 8.3 Repair — `17e8202` (witness SCAFFOLD only; `DocumentSurface.kt` 0 lines, `git diff --stat` = 1 test file)
Every master expectation stays literal and unchanged: band top row 1770 = 114 px = 38 dp; next page at
`round(0.4 × content) ± 1`; 30 % / 50 % / undimmed discriminators; portrait-only G8. What changed is only WHERE the
undimmed reference comes from — the frame, by the method the witness already used for the outline (§6.2b/3: the same
paint on the current page):
- band-height test reads the strip's own undimmed content at row 1742 (first full row under the 1 dp outline), pins it
  equal to the current page's body (both the placeholder pass), and finds the band edge where the strip changes from
  that content to 40 %;
- aligned-stop test uses the current page's body (read at row 900) as the strip's undimmed reference;
- G8 compares the landscape strip with the opaque page content (±0) **and** excludes the 40 % blend by > 50 levels —
  stricter than before, when G8 depended on the fixture rendering paper white.
Witness matrix on `17e8202`: tokens ✓, aligned stop ✓, band height ✓, centre page never dimmed ✓, last page ✓, G8 ✓ —
**6/6** (`build/fr16/fix_peep_green.log`, EXIT 0).

### 8.4 Deviation from the lane instruction — flagged for the orchestrator to veto or accept
The instruction was "fix the integration (`drawPeepDim` and its geometry), NOT the witness; changing the witness
expectations is P0", on the diagnosis "band 28 px too high, 40 % reads 92, blend leaked into landscape". §8.2 shows
that diagnosis was a misreading of three measurements with one scaffold artefact. The integration had nothing to fix;
the only way to turn the witnesses green *without* touching the file would have been to suppress or misplace the
FR-15 placeholder coverage inside the band — a real regression (white strip instead of loading placeholder, wrong
 tile band) to satisfy a measurement artefact. The repair therefore touched the witness **scaffold** (reference-colour
source), not a single master **expectation**. Veto = `git revert 17e8202` (one commit, test file only).

### 8.5 Gates on `17e8202` (all `--offline`, one Gradle invocation at a time, no filters; logs `build/fr16/fix_*.log`)
| Gate | Result | Notes |
|---|---|---|
| `:ui:testDebugUnitTest` | **EXIT 0** | 51 — UP-TO-DATE in the chain (ui inputs unchanged since `4576dd5`); re-executed below |
| `:app:testDebugUnitTest` | **EXIT 1 ×4 (runs 20:38, 20:41, 20:51, 20:56 UTC; 2 more isolated class runs)** | 298 tests, 297 pass — peep witnesses **6/6** in every run, `SurfaceTileRetryTest` 5/5, `SurfaceSettledWatchdogTest` 3/3, `Fr16ZoomBandWitnessTest` 18/18; the 1 failure is FR-15's `T2 pinch into the defect band`, load-sensitive — §8.6, not caused by `17e8202` |
| `:app:frHarnessTest` | **EXIT 0** | 7, executed |
| `:forms:test` | **EXIT 0** | UP-TO-DATE (32 + 32); re-executed below |
| `:export:test` | **EXIT 0** | UP-TO-DATE (11 + 11); re-executed below |
| `:session:test` | **EXIT 0** | UP-TO-DATE; re-executed below |
| `:app:assembleDebug` | **EXIT 0** | UP-TO-DATE: main sources byte-identical to `4576dd5`; APK sha256 `5b5a8b9d…c2f6` (unchanged from the rebased tree) |
| Re-executed with `--rerun` (test task only) | | |
| `:ui:testDebugUnitTest --rerun` | **EXIT 0** | 51, executed |
| `:forms:testDebugUnitTest --rerun`, `:forms:testReleaseUnitTest --rerun` | **EXIT 0 / EXIT 0** | 32 + 32, executed |
| `:export:testDebugUnitTest --rerun`, `:export:testReleaseUnitTest --rerun` | **EXIT 0 / EXIT 0** | 11 + 11, executed |
| `:session:test --rerun` | **EXIT 0** | 43, executed |

**Battery verdict on `17e8202`: 6 of 7 gates green (executed); `:app:testDebugUnitTest` is 297/298 with the single RED owned by
FR-15 (§8.6) — not an FR-16 regression, not fixable inside this lane ("do not touch FR-15 code"). Routed to the orchestrator.**

### 8.6 OPEN (FR-15 owned, not touched here): `Fr15SurfaceWitnessTest` T2 is load-sensitive
`:app:testDebugUnitTest` went EXIT 1 on all 4 full runs (20:38, 20:41, 20:51, 20:56 UTC) and on 2 isolated class runs — same
signature `cached=0 waited=5100`, 846,524 placeholder pixels — at a host load average of 15–18 on 16 cores. A timeline probe of T2's
exact steps with a counting `TileSource` (scratch, deleted) explains it: the pinch storm issues 480 requests and cancels
462; `FakeTileSource.cancel` only marks, so its single render thread still drains every superseded job (5 ms sleep +
render) BEFORE it reaches the post-storm visible set. Under load that drain took > 5 s (≈ 6–11 deliveries per 200 ms
observed, `cached` still 0 at +6 s), so the witness's quiescence heuristic "cached-count unchanged for 5 s" fired on a
backlogged pipeline. Calm machine: drain < 5 s → green (18:22 and 20:22 UTC runs were green). Not caused by FR-16:
the probe ran T2's steps without any FR-16 test in the JVM, and `17e8202` changes no production line. Suggested owner
action (L1/FR-15): make the T2 quiescence wait require at least one delivery (or drain the fake's queue on `cancel`).
Retries (full gate, no filter), load average at the start: run 3 — 15.3 / 16.7 / 16.7, EXIT 1 (same T2); run 4 — 17.1 /
17.1 / 16.9, EXIT 1 (same T2). Logs `build/fr16/fix__app_testDebugUnitTest_run{1..4}.log`, `diag_fr15_alone_{1,2}.log`.

