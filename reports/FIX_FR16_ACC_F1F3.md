# FIX — ACC FR-16 findings F1 + F3 (lane F1+F3 REPAIR, visual implementation)

- Attempt `F1F3-REPAIR-a1` — start 2026-12-04T02:21:10Z, gates done 2026-12-04T03:21:34Z (UTC, `date -u`).
- Worktree `wt/fr16fix`, branch `fr16-acc-fixes` off main `65d24f9`. Order: deputy ruling exec-4c8e7e (option A —
  repair F1 + F3; F2 goes to the design seat as a master amendment; not this lane).
- Standard: the frozen masters `docs/design/S02_fullwidth_light.svg` / `_dark.svg` — **not touched**. Pixel evidence
  and finding numbers: `reports/ACC_FR16.md`.
- `app/…/DocumentSurface.kt` (FR-15 viewport code, P0-taboo): **zero diff**. The fix lives in the pure-Kotlin
  `SurfaceTransform` (page-jump target + page observation) and in `ui/…/chrome/BottomBar.kt`.

## F1 (P1) — page-jump landing geometry → the aligned stop

- Was: `SurfaceTransform.scrollTargetForPage` centred a page shorter than the viewport (`top − (visible − h) / 2`).
  ACC frame: previous page's strip at 88.0–101.3 dp, the page at **111.3–692.7**, next page only **704.0–716.0 = 12 dp**.
- Master (`S02_fullwidth_*` §4.2): page `x 0, y 88, w 412, h 582` (**y 88–670**), **nothing above it**; next-page
  strip `<rect x='0' y='678' width='412' height='38'>` at 40 % (**38 dp band y 678–716**).
- Now: `scrollTargetForPage(page) == layout.pageTop[page]` — the page's top edge at the window top, the very
  position the scroll path shows for a page at a stop (`DocumentSurface.drawPeepDim` paints the band; no second
  geometry). `scrollTo` still clamps: page 1 at the document top; the **last page cannot overscroll** and rests
  bottom-aligned (bottom at the window bottom, master y 716) — unavoidable without overscroll, the master has no
  variant for the document end, and this was already the old rule's result for the last page.
- Measured after the fix (real surface, real 6-page A4 fixture, 1236 × 1884 px @3x): jump to page N (N = 2 … 5) →
  page top at row 0 (its own 1 dp outline), no previous-page pixel above it, next page's top at 1781.3 px = 593.8 dp
  (master frame y 681.8) **inside** the 1770–1883 px band, at 40 % down to the last row — peep 34.2 dp (ACC F4's
  data-driven value for page 1, not the 12 dp of the centred stop). The stop frames of pages 2–5 are equal to the
  page-1 start frame, row for row (≤ 1 level over the whole 1236 × 1884 frame).
- Companion rule (needed by the aligned stop, flagged for the reviewer): `currentPage()` keeps the centre-line rule
  for every page that can reach the centre line when pinned to the top (`h + gap ≥ visible / 2` — all portrait pages
  at fit-width; the manual scroll path's page flips are unchanged). A page that **cannot** (a landscape page at
  fit-width in the portrait window: 291.3 dp + 7.8 dp gap < 314 dp) would be landed on top-aligned and announced as
  its **successor** by the pure centre rule; such a page now stays the readout's page while it owns the window's top
  edge. Half-pixel slack (`TOP_EDGE_SLACK_PX`) absorbs the smooth jump's whole-pixel landing.
- Not changed (pre-existing, recorded in T13.md / AppGraphTest KDoc): at the document end a last page shorter than
  half the window still reads as the page above (bottom-aligned, centre rule). Outside F1; not charged by ACC.

## F3 (P2) — pager arrow offset

- Was: `PagerGlyphOffset = DpOffset((−6).dp, (−6).dp)` (the PRE-FR-16 S02 master's quirk `translate(30,658)`,
  reports/T13a.md) → arrows at **21–29 × 736–748** / **79–87 × 736–748** (ACC F3).
- Master (`S02_fullwidth_*` §4.3 row 1): targets `x 8` / `x 64` at `y 724` (48 dp), glyph **centred**:
  `<g transform='translate(20,736)'><path d='M15 6 l-8 6 8 6 z'/>` / `translate(76,736)` → triangles
  **27–35 × 742–754** / **85–93 × 742–754**, centres **(31, 748) / (89, 748)** on the slider axis (track `y 744`, h 8).
- Now: the offset is gone from `ZoomRow`; the 24 dp chevron is centred in its 48 dp target = the master coordinates.
  Scope: dock only. The landscape `SideRail` keeps its two legacy offsets (G8: landscape is outside FR-16; the
  pre-FR-16 landscape master still has the quirk) — pinned so the scope is explicit.

## Witnesses

| File | What it pins |
|---|---|
| NEW `app/…/surface/Fr16JumpStopMathTest.kt` (6) | target = page top for every page; page 2 at window dp 0 (master y 88), not the 22.65 dp centring; middle pages → next page at 593.8 dp inside the 590–628 band (master 678–716), 34.2 dp peep; readout = jumped page; last page clamped (`maxScrollY`, no overscroll, bottom at 716, no peep); landscape page top-aligned + readout, half-pixel landing |
| NEW `app/…/document/Fr16JumpStopWitnessTest.kt` (5, Robolectric, real surface + `fixtures/out/multipage.pdf`) | pixels: page 2 / middle pages (3, 4, 5) / smooth jump → row 0 = own outline, first off-body row = own bottom outline, gap rows in the band = background, strip at 40 % to the last row, nothing opaque in the band; every stop = the page-1 start frame (whole-frame compare); last page = clamp, no peep |
| NEW `ui/…/chrome/DockPagerGlyphWitnessTest.kt` (4) | no `glyphOffset` / `PagerGlyphOffset` / `DpOffset` in `BottomBar.kt`; triangle boxes from the PRODUCTION icon paths vs the master file itself: 27–35 × 742–754 / 85–93 × 742–754, centres (31, 748) / (89, 748) = track axis 748; legacy 21–29 × 736–748 shown as contrast; G8 scope pin |
| REPAIRED `app/…/surface/PageJumpMathTest.kt` | `short pages centre instead of top-aligning` **encoded the off-master centring** (asserted target < page top). Replaced by `short pages top-align at the aligned stop like every other page - and stay the readout's page` (master coordinates as authority, as above). The other 6 tests were written against the top-aligned rule already (comment "page top at viewport top") and are unchanged. |

No master-conformant witness was weakened.

## Gates (full, unfiltered, `--offline`, one at a time; `build/fix_*.log` carry START/END + EXIT + load)

| Gate | EXIT | Tests executed | Load avg start → end (16 cores) | Wall |
|---|---|---|---|---|
| `:ui:testDebugUnitTest` | 0 | 55 (8 classes), 0 failed | 16.6 → 15.3 | 1m 27s |
| `:app:testDebugUnitTest` | 0 | **309** (47 classes; 298 + 11 new), 0 failed | 15.3 → 24.8 | 12m 58s |
| `:app:frHarnessTest` | 0 | 7 (2 classes), 0 failed | 20.0 → 15.1 | 7m 30s |
| `:forms:test` | 0 | 64 (debug + release, 4 classes), 0 failed | 17.2 → 15.0 | 2m 45s (forced rerun) |
| `:export:test` | 0 | 22 (debug + release, 4 classes), 0 failed | 15.0 → 14.2 | 2m 27s (forced rerun) |
| `:session:test` | 0 | 43 (7 classes), 0 failed | 14.2 → 12.5 | 1m 32s (forced rerun) |
| `:app:assembleDebug` | 0 | APK 44,404,181 B, sha256 `4704ab7d…84a651` | 12.0 → 19.9 | 3m 21s |

Honesty notes on the gates: the first pass of `:forms:test` / `:export:test` / `:session:test` was **FROM-CACHE**
(inputs byte-identical to main — no test executed); the three were re-run with `--no-build-cache` after deleting
their test outputs (both passes in the logs, `RERUN-FORCED`). The host was shared with another project's test lane
(load 12–25). Bookkeeping slip, corrected: the runner script was edited while the `:app:testDebugUnitTest` gate was
running, so its END line landed in a stray file name; the line was moved into `build/fix_app_testDebugUnitTest.log`
verbatim (NOTE line there). No source changed between the app gate and the APK. After the gates one comment line in `Fr16JumpStopWitnessTest.kt` was corrected (the
former centring rule's row numbers); no code change — re-checked with a filtered dev run of the three jump test
classes (18 tests, 0 failed; `build/fix_dev_post_gate_comment_check.log`).

## Observations (not charged, not touched)

1. **Placeholder tile seams in the NoTiles frames**: at tile boundaries (rows 531 / 1063 / 1594 at fit-width) the
   neighbouring placeholder rects leave a sub-pixel seam where the white page paint shows through (`EE` vs `E8`, 6
   levels). Test-harness rendering of absent tiles; if it also shows with real bitmaps it is FR-15's tile dst
   abutment (P0-taboo) — for the FR-15 owner to judge. The new witness tolerates ≤ 10 levels for that scan only.
2. Peep at every aligned stop = 34.2 dp of the 38 dp band (A4 pitch 593.8 dp vs the master's 590) = ACC F4 (P3), data
   driven — unchanged, design seat.
3. Worktree set-up done for the gates (git-ignored): `local.properties` copied from the main checkout;
   `tools/pdfbox_port_assets.sh` run with the pinned AAR copied from the main checkout's `artifacts/cache`
   (sha256 `30277f87…` matched) — the JVM battery needs `artifacts/pdfbox-android-2.0.27.0-assets`.

## Not done here

- No merge to main (per order). F2 (outlined field + "Go" pill) is the design seat's master amendment, not this lane.
- No emulator run (the E2E seat owns emulator-5560); the pixel evidence is Robolectric NATIVE graphics at 3x.
