# ACC — FR-16 full-width viewer, RE-ACCEPTANCE iteration 2 (deputy scope exec-4c8e4e7e)

- Board: FR-16 ACC acceptance seat (visual acceptance judge, fresh instance, author ≠ reviewer — not the author of the F1+F3 repair
  `201b3e9`, nor of the master amendment `28ef729`), 2026-12-04 03:43–04:05 UTC. Iteration 2 of 3.
- Candidate: main `dc5692b` (F1+F3 repair merged via `ae8cec2`; F2 master amendment `28ef729` merged). Empty `app/ ui/ core/`
  diff against the reviewed repair content.
- Standard: the **AMENDED** frozen masters `docs/design/S02_fullwidth_light.svg` / `S02_fullwidth_dark.svg` @ `28ef729` (dock row 2 = plain
  "Go to page: N of 12" indicator; field outline and "Go" pill removed; everything else byte-identical to the frozen `9670f3d`). Whole-screen
  side-by-side, never isolated widgets (client directive 2026-11-27). Ledger 24 + 56 + 8 + 582 + 46 + 176 + 24 = 916 dp; page window
  x 0–412, y 88–716; 1 dp = 3 px.
- Evidence (committed): `reports/acc_fr16_iter2/01…31_*.png` (master left, blue border | app right, red border; 1/2 scale, sheet px × 2 = raw
  px; raw px ÷ 3 = dp), `SHA256SUMS`. Evidence (custody, git-ignored): `artifacts/acc_fr16_iter2/` — full-res renders 1236 × 2748
  (`renders/`, 21 frames), rasterised amended masters (`masters/`, sha256 `e54ea6ce…` dark / `1d54b8f4…` light), `facts.txt` (FACTS / JUMP /
  TAP / SAMPLES / RETURN lines), `measure.txt` (every number quoted below), the harness `AccFr16Judge2Test.kt`, `measure.py`, `SHA256SUMS`.
- Method: identical to iteration 1 (`reports/ACC_FR16.md`): Robolectric whole-screen render harness in the throwaway worktree
  `wt/acc_fr16_judge2` @ `dc5692b` (removed after the run; nothing of it is on main) — PRODUCTION `PdfSignerApp(graph)` over the real
  `AppGraph`, `DocumentSurface` and `PdfRendererTileSource` tile matrix, only the rasteriser backend swapped for pdfbox-android, fixture
  `fixtures/out/multipage.pdf` (6 A4 pages, 841.89 × 595.28 pt; page 582.7 dp, pitch 593.8 dp at fit-width scale 2.076349), 1236 × 2748 @ density 3.0,
  system bars emulated 24 + 24 dp (verified 72 / 72 px in every FACTS line), Compose on a harness-owned `Recomposer` whose `BroadcastFrameClock`
  the test pumps (iteration-1 note), real `MotionEvent` streams — including a **real tap on the composed view** at the next-page arrow
  (89, 748) dp. Throwaway-only build edits as in iteration 1 (`minSdk 37 → 34` in six modules, `isIncludeAndroidResources = true`).
  5 tests, 21 frames, all green, `tiles requested == delivered` asserted per frame, no marker pixel left. The repair's jump witnesses were
  re-run in the same worktree: `Fr16JumpStopWitnessTest` 5, `Fr16PeepWitnessTest` 6, `Fr16JumpStopMathTest` 6, `PageJumpMathTest` 7 = 24 / 24
  green (03:59 UTC, EXIT 0).

## Verdict

| # | State (sheet) | Light | Dark |
|---|---|---|---|
| 1 | Fit-width fresh open, "Page 1 of 6", 100 % — `01` / `06` | **ACCEPT** (P3 F4, P3 arrow ink token) | **not conformant — F6 P1 (pre-existing): pager arrows #000000 on #1D1B20**; every other non-page region = master; OWED-DARK-PAGE unchanged |
| 2 | Jump landing N ≥ 2 (pager tap → 2; `jumpToPage` 3 / 4; non-smooth 3; page 4 after a scroll) — `02` / `03` / `04` / `29` / `26` / `07` | **ACCEPT** — F1 cleared: page top 88.0, own outline 88.0–88.3, nothing above, peep of the next page to 716 | same as row 1 (F1 geometry cleared; F6) |
| 3 | Jump landing LAST page "Page 6 of 6" — `05` / `08` / `18` | **ACCEPT** as the booked P3 (bottom-aligned clamp; see §Last page) | same |
| 4 | Zoom 400 % at rest — `09` / `10` / `30` | **ACCEPT** (P3 F5 re-noted) | ACCEPT (P3 F5) |
| 5 | Chrome yield / return / cap / single-finger scroll — `19`–`25`, `27`, `28` | **ACCEPT** (byte-identical to iteration 1 except the F3 arrow box) | ACCEPT (`21`) |

**Against the deputy-ordered scope (exec-4c8e4e7e): ACCEPT.** F1 cleared (aligned jump-stop geometry for every N ≥ 2, jump function green),
F2 cleared (implementation = amended master), F3 cleared in geometry (exact master coordinates), regression sweep clean (pixel-identical to
iteration 1 outside the moved arrow glyphs), F4 / F5 re-noted as the non-gating P3s they are, last-page boundary stays the booked P3.

**Escalation for routing (outside the ordered scope, NOT a regression):** one **pre-existing P1 in dark** surfaced in this pass — **F6: the dock
pager arrows are drawn `#000000` in both themes**; in dark that is black on the `#1D1B20` dock (contrast 1.23 : 1; master `#E6E0E9`, 13.2 : 1),
i.e. the page-pager is effectively invisible in dark mode. Byte-identical in iteration 1's frames (missed there: "dark non-page regions = master"
was wrong for these 840 px). The project already rates this defect class P1 (ACC R4 Group B iter-2, `SideRail.kt` comment). Iteration 1's
verdict table is thereby corrected for the dark resting states; the F1–F3 result of this pass is unaffected.

Whole-screen result per theme, in the three-word vocabulary: **LIGHT ACCEPT** (P3 notes only) · **DARK REJECT on F6** (one pre-existing P1,
not a regression; every other dark region = master, OWED-DARK-PAGE excluded as before). Deputy scope: ACCEPT.

## Findings

| # | Finding | Deputy scope | Iteration 2 result | Class |
|---|---|---|---|---|
| F1 | Jump stop N ≥ 2 must be the master's top-aligned stop (page top 88, 38 dp next-page peep, no previous-page strip) and the jump function green | must clear | **CLEARED** — see §F1 | closed |
| F2 | Dock row 2 = plain "Go to page: N of 12" indicator, no outlined field, no Go pill, implementation = amended master | must clear | **CLEARED** — see §F2 | closed |
| F3 | Pager arrows at master coordinates (27–35 / 85–93 × 742–754, centres (31, 748) / (89, 748)) | must clear | **CLEARED in geometry (exact)** — see §F3 | closed |
| — | Last page bottom-aligns (arithmetically forced) | judge: booked P3 or new P1 | **stays the booked P3** — not a P1, not a regression — see §Last page | P3 owed |
| F4 | Peep 34.3 dp vs 38 (page pitch 593.8 vs 590) | does not gate | unchanged: next-page top at 681.7–682.3 at every aligned stop (page 1 … 5) | P3 owed |
| F5 | At 400 % the thumb (306–326) touches the zoom label box (from x 320) | does not gate | unchanged: label ink box 320.0–355.0 × 739.0–757.0 at 400 % (325.0–355.0 × 743.0–752.7 at 100 %) | P3 owed |
| **F6** | **Pager arrow colour: `#000000` in both themes (master `#1D1B20` light / `#E6E0E9` dark); enabled and disabled arrows identical** | not in scope | **pre-existing, byte-identical to iteration 1; NEWLY RECORDED here** | **dark: P1** (control effectively invisible) · light: P3 (token) |
| N1 | Disabled pager arrow has no disabled tint (page 1 prev, page 6 next look enabled) | — | no master variant; note for the UX/design seat | note |
| REG | No new P0/P1 vs iteration 1's conformant regions | must confirm | **CONFIRMED** — 8 frames pixel-identical (max Δ 0) outside the arrow boxes; see §Regression sweep | closed |

## F1 — aligned jump stop (CLEARED)

Pixel evidence at x = 1 dp and x = 200 dp (both columns identical in every frame; raw px = 3 × dp):

| Frame | Above the page (80–88) | Page top outline | Page body | Page bottom outline | Gap | Next page | Peep to 716 |
|---|---|---|---|---|---|---|---|
| Master (amended) | surface | 87.7–88.3 | 88.7–669.3 | 669.7–672.0 | 672.0–677.3 | top edge 678 (outline 677.3–678.7) | 678.7–715.3 @ 40 % (38 dp band) |
| `A0` page 1 start | surface #FEF7FF | **88.0–88.3** #CAC4D0 | 88.7–670.0 | 670.3–672.7 | → 681.0 (8.3) | 681.0–682.0 #E8E2EC | 682.3–716.0 #FEFAFF (34.3 from 681.7 = F4) |
| **`A2` jumpToPage(3) "Page 3 of 6"** | **surface, no strip** | **88.0–88.3** | 88.3–670.0 | 670.0–672.3 | 672.7–681.0 | 681.0–682.0 | 682.3–716.0 |
| `A1` real tap on the next arrow → "Page 2 of 6" | surface, no strip | 88.0–88.3 | 88.7–670.0 | 670.3–672.7 | → 681.0 | 681.0–682.0 | 682.3–716.0 |
| `A3` jumpToPage(4) "Page 4 of 6" | surface, no strip | 88.0–88.3 (#D3CFD8: the 1 dp outline straddles 0.23 dp) | 88.3–669.7 | 670.0–672.3 | 672.7–681.0 | 681.3–682.0 | 682.3–716.0 |
| `A5` non-smooth `scrollToPage(2)` (iteration-1 state 2 replay) | surface, no strip | 88.0–88.3 | 88.7–670.0 | 670.3–672.7 | → 681.0 | 681.3–682.0 | 682.3–716.0 |
| `D2` page 4 non-smooth after a single-finger scroll | surface, no strip | 88.0–88.3 | 88.7–670.0 | 670.3–672.7 | → 681.0 | 681.3–682.0 | 682.3–716.0 |
| `B1` dark jumpToPage(3) | surface #141218, no strip | 88.0–88.3 #49454F | 88.7–670.0 | 670.3–671.0 | → 681.0 | 681.3–682.0 #29252D | 682.3–716.0 #727074 (OWED-DARK-PAGE family) |
| **Iteration 1 before the repair** (`A_fit_light_p3_aligned`) | **page 2 strip 88.0–99.0 + outline 99.3–101.3** | 111.0–111.3 | 111.7–692.3 | 693.0–695.3 | 695.3–703.7 | — | **704.0–716.0 = 12 dp** |

- The previous-page strip (iteration 1's 11 dp white + outline above the page) is gone at every N ≥ 2; the page's own 1 dp outline is the first
  non-surface row at 88.0 (sheets `03`, `15`, `16`, `17`).
- `A5` vs `A0` (non-smooth page 3 vs page-1 start): the window's outline-edge column x 0–8 dp is **pixel-identical (max Δ 0 over 45,792 px)** and the
  x = 1 dp class string is identical — the repair's "every stop = the page-1 start frame" claim holds for the geometry (content differs by page).
- Smooth jumps land within 0.08–0.23 dp (0.23–0.69 px) of the exact target because the fling scroller works in whole pixels (`scrollY` 858.0 /
  1716.0 / 2574.0 vs targets 857.89 / 1715.78 / 2573.67 pt): outline AA ≤ 28 levels over 165 px in the 8 dp edge column, page top still at 88.0 dp
  — sub-pixel, not visible, not charged. The half-pixel slack keeps the readout on the jumped page (`currentPage()` = 1 / 2 / 3 / 5 in FACTS).
- Function: `TAP view=AndroidComposeView at dp=(89,748) → animating=true` → landed "Page 2 of 6" (scrollY 858, target 857.89); `jumpToPage(3/4/6)`
  smooth → landed; `scrollToPage(n, smooth=false)` → landed instantly; readout ("Page N of 6" in bar and row 2) follows in every frame;
  prev arrow enabled / next disabled at the ends. Witness tests 24 / 24 green (above).
- Dark: the same geometry; the page body stays white (OWED-DARK-PAGE, pre-existing P1, excluded from this gate only — not waived).

## F2 — dock row 2 (CLEARED against the amended master)

| | Master amended | App (every resting frame, light / dark) |
|---|---|---|
| "Go to page:" ink | x 24.7–94.3 × y 800.0–813.0 | x 24.7–94.7 × y 799.0–812.0 (dark 798.7–812.0) |
| Page value "3" ink, centred | x 156.3–163.3, centre 160.0 | x 156.7–163.3, centre 160.0 (dark 156.7–163.7, centre 160.2) |
| Outlined field 132–188 × 780–828 | absent | absent — only the digit's AA fringe (33 px within ±20 of the outline colour; an outlined 56×48 field would be ≈ 400) |
| "Go" pill 196–260 × 780–828 | absent | absent — 0 primary-colour pixels in 190–270 × 778–832 |
| "of N" ink | x 196.7–227.7 × 799.3–810.3 ("of 12") | x 196.7–219.7 × 798.3–809.3 ("of 6") — same x start 196.7 |

Composition = the amended master: label, centred value, "of N" where the pill used to be (sheets `13`, `14`; whole-screen `01`–`08`). Font
rasterisation differs by ≤ 1 dp (rsvg vs Robolectric fallback), as in iteration 1.

## F3 — pager arrows (CLEARED in geometry; colour → F6)

| | Master | App iteration 2 | App iteration 1 (before) |
|---|---|---|---|
| prev triangle | 27.0–35.0 × 742.0–754.0, centre (31.0, 748.0) | **27.0–35.0 × 742.0–754.0, centre (31.0, 748.0)** | 21–29 × 736–748 |
| next triangle | 85.0–93.0 × 742.0–754.0, centre (89.0, 748.0) | **85.0–93.0 × 742.0–754.0, centre (89.0, 748.0)** | 79–87 × 736–748 |
| dark (same geometry) | 27–35 / 85–93 × 742–754 | 27.3–35.0 × 742.3–753.7 / 85.0–92.7 (the black AA fringe is invisible on the dark dock) | — |

Exactly the master coordinates, on the slider axis (track rows 744.0–752.0 at x 250 dp). Sheets `11`, `12` (1:1 row + 3× zoom), `31`.

## F6 — NEW RECORD, pre-existing: pager arrow ink `#000000` (dark: P1)

- App: both triangles `#000000` in **both** themes, 396 full-ink px each (+ AA); identical in `A0 … A6`, `B0 … B3`, `C1`, `C3`–`C5`, `D1`–`D4`.
  Enabled and disabled arrows are identical too (page 1 prev = page 6 next = enabled glyph; `clickable(enabled)` does not tint the `Icon`).
- Master: `#1D1B20` (light) / **`#E6E0E9` (dark)**. Dark app contrast **1.23 : 1** (master 13.2 : 1) — the pager is not findable in dark mode.
  Light: 19.0 : 1 vs 15.5 : 1 — invisible difference, token deviation only (P3).
- Cause (source, `dc5692b`): `DocumentBottomBar` / `ZoomRow` (`ui/…/chrome/BottomBar.kt`) use `PdfSignerIconButton` → `Icon` with the default
  `LocalContentColor` tint and provide no `LocalContentColor`; the default is `Color.Black`. `TopBar.kt` (l. 84, 182) and `SideRail.kt` (l. 64–69)
  do provide `colors.onSurface` — the SideRail comment cites the precedent verbatim: "ACC R4 Group B iter-2 P1: the icon buttons must inherit the
  theme's onSurface … untinted icons rendered #000000 on the dark rail, contrast 1.2:1".
- Pre-existing proof: iteration-1 frame `B0_initial_fit_dark` @ `0821389` has the same 840 near-black px in dock row 1 at the old arrow position
  (regression sweep below: only the arrow box differs, by the move). Device corroboration of the class (emulator, dark, pre-FR-16 dock):
  `reports/t14/raw/C36_dark_live.png` — 840 near-black px in the dock arrows on `#1D1B20`.
- Not a regression of the repair (the F3 commit `f1e8e58` moved the glyphs; the tint predates FR-16), outside the deputy's F1–F3 order, but inside
  the "dark non-page colours" region this pass was asked to confirm. For the orchestrator to route (deputy, Automodus ON): fix before the APK
  (one `CompositionLocalProvider(LocalContentColor provides colors.onSurface)` in `DocumentBottomBar`, as the rail/top bar, + a dark-tint witness)
  or book as an owed P1 alongside OWED-DARK-PAGE. The dark resting states are not master-conformant until then.

## Regression sweep — iteration 2 vs iteration 1 (same harness, same states, RGB max channel diff)

| Frame pair | status 0–24 | bar 24–80 | gap + window 80–716 | divider | row 1 arrows box | row 1 rest 112–412 | rows 2–3 | nav 892–916 |
|---|---|---|---|---|---|---|---|---|
| `A0` light fresh open | 0 | 0 | 0 | 0 | **1842 px** (F3 move) | 0 | 0 | 0 |
| `B0` dark fresh open | 0 | 0 | 0 | 0 | **1842 px** (F3 move) | 0 | 0 | 0 |
| `C1` early pinch, chrome visible | 0 | 0 | 0 | 0 | 1842 px | 0 | 0 | 0 |
| `C2` 200 % yielded (light) | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `C2` 200 % yielded (dark) | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `C3` chrome returned 200 % | 0 | 0 | 0 | 0 | 1842 px | 0 | 0 | 0 |
| `C4` 400 % cap | 0 | 0 | 0 | 0 | 1842 px | 0 | 0 | 0 |
| `C5` beyond cap | 0 | 0 | 0 | 0 | 1842 px | 0 | 0 | 0 |
| `D1` single-finger scroll | 0 | readout digit differs (harness timing: fling scrollY 416 → 296, "2 of 6" → "1 of 6") | content offset differs (same) | 0 | 1842 px | 0 | readout digit (403 px) | 0 |

(max Δ 0 = pixel-identical.) The only intended change is the arrow box; everything iteration 1 found conformant is unchanged to the pixel:
bar 24–80 #F7F2FA / #1D1B20 with the status scrim #959297 / #111013 → #F6F1F9 / #1D1B20; gap 80–88 surface; window 88–716 full-bleed (x 0–412);
divider 716.0–717.0 #CAC4D0 / #49454F; dock 717–892 #F7F2FA / #1D1B20; track 744–752 #E6E0E9 / #37343E, track + thumb on row 748 x 110–316 at
100 % (thumb 110.3–129.7, r 10, centre 120), active track primary at 400 %, thumb to 325.7; zoom label 325.0–355.0 × 743.0–752.7; pills
16.3–137.0 | 145.7–266.3 | 275.0–395.7 × 836–884 (#E6E0E9 / #37343E); bar glyphs back 24–40 × 44–60, share 319–337 × 42–62, overflow
377.7–382.3 × 43.7–60.3 (ink #1D1B20 / #E6E0E9 = master); nav band surface; 24 dp insets applied.

## Chrome-yield behaviour (function, `facts.txt`)

| Check | Evidence | Result |
|---|---|---|
| Yields only in a two-pointer gesture older than 100 ms | `SAMPLES`: 0 / 15 / 31 / 47 / 63 / 79 / 95 ms `chromeHidden = false` (`C1` bar + dock drawn at 180 %), 111 ms `true` (`C2`: bar, scrim, divider, dock, pills all surface) | ✓ (= iteration 1) |
| Returns ≤ 450 ms after settle | `RETURN` dock fill at (200, 730) dp: 79 / 143 / 207 ms surface, 301 ms fading `#FDF6FE`, **425 ms `#F7F2FA`** | ✓ |
| Never on a single-finger scroll | `D1`: `chromeHidden = false`, bar / scrim / dock drawn | ✓ |
| 400 % cap, beyond unchanged | `C4` zoom 400 (scale 8.305396 = 4 × fit); `C4` / `C5` sha256-identical (`cbee74d3…`) | ✓ |
| Slider seam | `D3` 400 % → `D4` 100 % (scale = fit), label and thumb follow | ✓ |

## Last page (jump landing "Page 6 of 6") — stays the booked P3, not a P1

- Rendered (`A4` / `B2`, sheet `05` / `08` / `18`): page 5's bottom strip 88.0–121.7 (33.7 dp white) + its outline 121.7–124.0, gap 124.3–132.7,
  **page 6 outline 133.0–133.7, body 134.0–715.3, bottom outline 715.7–717.0 on the divider, no peep**; readout "Page 6 of 6"; prev enabled,
  next disabled. `scrollY = maxScrollY = 4223.98` (target 4289.45 pt is 65.5 pt = 45.3 dp beyond the maximum: the window is 628 dp, the last page
  the window is 628 dp, the last page 582.7 dp — a top-aligned last page would need 45.3 dp of overscroll).
- Judgement: (1) arithmetically forced without overscroll — identical to the manual scroll end and to the pre-repair result (the old centring
  target 4256.7 was already clamped to 4224.0); (2) not a regression of the repair; (3) the master defines no document-end state, so there is no
  standard to deviate from — no element hidden, the window/bar/dock intact, function correct; (4) the only alternatives (overscroll padding →
  a 45 dp blank band above the dock, or the pre-repair centring that was equally clamped) match no master either. **Not a P1.** Remains the
  review's booked P3 "last-page variant" for the design seat (OWED_ITEMS).

## Not charged (state, data or harness — no design delta)
- Master placeholder art vs the real fixture content; white paper in dark = legitimate content (OWED-DARK-PAGE excluded from this gate only).
- Master shows "Page 3 of 12" / 75 % / Pen selected; the app shows the fixture's "N of 6", 100 %, no mode pill selected — state variants.
- Status-bar glyphs and the navigation pill are SystemUI (not drawn under Robolectric). Robolectric font fallback (fixture text only).
- Transient zoom chip absent at rest (1.5 s) as specified. Fling distance of `D1` differs from iteration 1 (Robolectric frame timing).
- Smooth-jump sub-pixel landing (≤ 0.69 px), see §F1.

## Harness notes for the next seat (additions to iteration 1)
- A real tap on Compose chrome works under the harness: dispatch DOWN / UP to `ComposeView.getChildAt(0)` (`AndroidComposeView`) at dp × 3,
  one 16 ms frame between; the `clickable` fires synchronously on UP (`TAP` line: `animating=true`).
- `scrollToPage(smooth = true)` runs on the `OverScroller`; the settle loop's `stepAnimation()` per 16 ms frame completes the 250 ms jump.
- Measure arrows with the dock-fill difference > 60 (light) — in dark the black AA fringe vanishes; use > 25 and expect a 0.3 dp tighter box.

## Open items for the orchestrator
1. **F6 (dark P1, pre-existing, newly recorded)** — route to the deputy: fix before the APK (one-line `LocalContentColor` provider in
   `DocumentBottomBar` + dark-tint witness; the SideRail/TopBar pattern) or book as an owed P1 (OWED_ITEMS) next to OWED-DARK-PAGE.
   Until then the dark resting states of S02 are not master-conformant (iteration-1 table corrected).
2. F4 / F5 (P3, owed, unchanged) and the last-page variant (P3, owed) — design seat; N1 disabled-arrow tint — UX note.
3. OWED-DARK-PAGE (pre-existing P1) — unchanged, open, excluded from this gate only.
