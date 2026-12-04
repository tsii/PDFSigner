# BOARD C4 — OWED-ACC-B0-DARK: whole-screen dark B0 confirmation (F6 fix, post-merge)

- **Seat:** UI/UX acceptance board, fresh instance (author ≠ reviewer; spawned as GLM 5.4). Read-only on product code.
- **Attempt:** `BOARD-C4-B0-DARK-A1`, started 2026-12-04 12:40:13 UTC (`reports/close_c4/attempt.log`).
- **Inputs (pinned):** `reports/t14fr17/e2e/s4_01_dark.png` sha256 `fa965005a9b50665bee5c9d336553d9ee98c7562b1da88a649ed58c749808c5e`
  (1236 × 2748, FR-17 spot-E2E step 4) · `reports/t14fr17/e2e/xml/s4_01_dark.xml` ·
  `docs/design/S02_fullwidth_dark.svg` @ `28ef729` sha256 `464a0bd6…adf29be` (amended master, working tree clean) ·
  ledger `reports/DESIGN_FR16.md` §Q4 / §4.3 · E2E report `reports/E2E_FR17_CANDIDATE.md` step 4 + honest note 3 ·
  `reports/F6_FIX.md` · `reports/ACC_FR16_ITER2.md` §F3/§F6.
- **Side-by-side evidence (cited below):** `reports/close_c4/B0_dark_whole_screen_sbs.png` (WHOLE master | WHOLE frame, 1:1),
  `B0_dark_dock_band_sbs.png`, `B0_dark_arrows_closeup.png`; measurement logs and scripts alongside; `SHA256SUMS`.

## Verdict

**CONFIRM-CLOSE.** The F6 defect is absent in the whole-screen dark device frame; every chrome element carries the master's
tokens and geometry. The ledger y-row delta (742–754 vs 718–730) is a **report-correction**, not a residual layering finding:
the whole dock is translated by exactly −24.0 dp because the capture device reports a 48 dp 3-button navigation inset while
the master's 916-dp ledger assumes the 24 dp gesture inset. Re-based by that inset, the arrows sit at 742.0–754.0 dp —
0.0 dp residual. **No new finding; OWED-ACC-B0-DARK can be closed by bookkeeping.** This is *not* a whole-screen dark
conformance claim for the page window: **OWED-DARK-PAGE (pre-existing P1, closeout C1) is unchanged and stays open.**

## 1 · Whole-screen judgement (judged first, on the whole master beside the whole frame)

Viewed: `B0_dark_whole_screen_sbs.png` (left master, right frame, both 412 × 916 dp @ 3x).

| Aspect | Judgement | Evidence (px ÷ 3 = dp) |
|---|---|---|
| **Composition** | Same zones, same order, same proportions: status scrim over an edge-to-edge top bar, 8 dp gap, full-bleed page window from 88 dp, next-page peep, three-row dock, system inset. Top bar and window top are on the master's rows. The dock block sits **24.0 dp higher** (692–868 instead of 716–892) and the exempt system band is 48 dp instead of 24 (§3). | top bar `#1D1B20` rows 23.0–80.0 dp both; gap `#141218` 80.0–88.0 both; page from row 264 px = 88.0 dp; dock outline rows 2076–2078 px = 692.0–693.0 dp |
| **Colour roles** | Surface / on-surface / on-surface-variant / outline / secondary-container / primary roles all = master tokens. **Deviation:** page window paper is white `#FFFFFF` with no `#49454F` outline, and the peep is paper-light (`#FEFAFF`) where the master draws `#2B2930` paper + outline + 40 % dark peep → **OWED-DARK-PAGE** (pre-existing, booked as C1). | top bar `#1D1B20`, title `#E6E0E9`, subtitle `#CAC4D0`; dock `#1D1B20`, outline `#49454F` × 3708 px exact; track/pills `#37343E`; thumb `#D0BCFF`; window: master `#2B2930` × 1.84 M px vs frame `#FFFFFF` × 2.10 M px |
| **Hierarchy** | Title 16 sp over subtitle 12 sp; dock rows read controls → plain-text page indicator → tool pills; identical to the master. | title ink from x 65 dp (master 64.7), subtitle to y 72.7 both; dock row anchors 748 / 810 / 860 ledger dp (frame 724 / ≈ 785 / 836) |
| **Action shapes** | Back / share / overflow glyphs on the master's boxes; mirrored 12 dp isosceles pager triangles at x 27–35 / 85–93; 8 dp slider track 120–316 dp with 20 dp `#D0BCFF` thumb; three 48 dp full-stadium pills 16–137 / 145–266 / 274–396; amended row 2 as one plain-text indicator (no field, no pill). | back 24.0–40.0 × 44.0–60.0 both; share 319–337 × 42–62 both; overflow 377.7–382.3 × 43.7–60.3 both; track 130.0–316.0 × 720.0–728.0 (ledger 744–752); thumb x 110.3–130.0, y 738–756 ledger, cx 120.2; pills frame 16.0–137.3 / 145.3–266.7 / 274.7–396.0 vs master rects 16–137 / 145–266 / 274–396 (≤ 0.7 dp), y 836.0–884.0 ledger exact |

State and content variants, not defects: document title, "1 of 6", 100 % with the thumb at the track start, a placed WIP
signature on page 1 (frame is mid-session after step 3 "Done", not a fresh open), and **no mode pill selected** (the app
opens in Browse; the master depicts Pen active — already classified a state variant by `ACC_FR16.md:136`,
`ACC_FR16_ITER2.md:177`; the ACC's own B0 frame shows the same). The frame's status bar and navigation bar are SystemUI.

## 2 · F6 — pager arrow ink on the dark dock (confirmed fixed on device)

| Check | Master (rsvg @3x) | Frame `s4_01_dark.png` | Result |
|---|---|---|---|
| prev triangle | x 27.0–35.0, y 742.0–754.0 | x 81–104 px, y 2154–2189 px = **27.0–35.0, 718.0–730.0** | x exact; y = ledger − 24.0 |
| next triangle | x 85.0–93.0, y 742.0–754.0 | x 255–278 px, y 2154–2189 px = **85.0–93.0, 718.0–730.0** | x exact; y = ledger − 24.0 |
| shape (per-row x-extent) | rows 2226 / 2232 / 2238 / 2244: 103–104 / 95–104 / 87–104 / 81–104 | rows 2154 / 2160 / 2166 / 2172: 103–104 / 95–104 / 87–104 / 81–104 | identical slope and size |
| full-ink px | 396 `#E6E0E9` + 72 AA per triangle | **396 `#E6E0E9` + 72 AA per triangle** (468 non-background) | = master, = F6 witness |
| pure-black px | — | **0** in both touch targets `[60,2136][132,2208]` / `[228,2136][300,2208]` and in the ledger boxes (uniform `#1D1B20`, 925 px each) | B0 signature (396 `#000000`) absent |
| AA fringe hue | blends of `#E6E0E9` over `#1D1B20` | `#DFD9E2 #C3BDC6 #9A969D #69656C #403E43 #242227 #1F1D22` — all on the same blend line, no foreign hue | pass |
| contrast | 13.2 : 1 | `#E6E0E9` on `#1D1B20` = **13.17 : 1** | ≥ 12 : 1 witness threshold |
| disabled state | prev drawn like next | prev (disabled on page 1) drawn like next, 396 px each | as the master draws it |

E2E step 4's readings (exactly `#E6E0E9`, 0 pure-black px, x-extents 27–34 / 85–92) are reproduced; the glyph rows
2154–2189 px are the same rows the E2E seat reported as "718–729" (inclusive index). See `B0_dark_arrows_closeup.png`.

## 3 · Classification of the ledger y-row: report-correction (no layering finding)

**The ledger row is not stale and the dock layout did not change.** Every dock element is shifted by the same −24.0 dp
with its internal geometry intact, and the shift equals the difference between the capture device's navigation inset and the
master's:

| Element | Master ledger (dp) | Frame (dp) | Delta |
|---|---|---|---|
| dock top outline `#49454F` | 716.0 | 692.0 | −24.0 |
| pager arrow rows | 742.0–754.0 | 718.0–730.0 | −24.0 |
| slider track rows | 744.0–752.0 | 720.0–728.0 | −24.0 |
| zoom label ink | 742.3–752.3 | 718.7–728.7 | −23.6 (≤ 0.4 dp after re-basing: rasteriser) |
| row 2 label "Go to page:" ink | 799.7–813.0 | 774.7–788.0 | −25.0 = inset 24 + text sitting 1 dp above the master baseline (same 13.3 dp height) |
| "of N" ink | 799.3–810.3 | 774.3–785.3 | −24.0 |
| pill boxes | 836.0–884.0 | 812.0–860.0 | −24.0 |
| dock bottom | 892.0 | 868.0 | −24.0 |
| system band | 892–916 (24 dp, gesture) | 868–916 (48 dp, 3-button) | +24 |

Cause, evidenced three ways: (1) the frame shows a **3-button navigation bar** (back / home / recents glyphs at 884–900 dp on a
`#17171E` contrast scrim) in rows 2604–2747 px; (2) the E2E's own dump `xml/s4_01_dark.xml` records
`android:id/navigationBarBackground bounds=[0,2604][1236,2748]` — the same bounds in all 18 dumps of that wave that carry
it; the FR-15/16 wave's frames show the same dock position (`reports/t14fr1516/e2e/s1_fitwidth_start.png`: dock 693–868 dp); (3) the app consumes exactly that inset
(dock bottom 868.0 = 916 − 48, no extra padding), while the JVM witnesses with 24 dp insets applied reproduce the ledger row
exactly (`DockPagerTintWitnessTest`: 2226–2262 px; ACC iteration 2 §F3: 27.0–35.0 × 742.0–754.0). The master scopes this band as
"system gesture inset 892–916: exempt surface" and `DESIGN_FR16.md` §Q4 names GrapheneOS **gesture** nav as the ledger, so the
ledger is right for its own declared device class and the build honours both insets.

**Report-correction (for the E2E seat / orchestrator to apply; not edited by this seat):**
- `reports/E2E_FR17_CANDIDATE.md` step 4 ("the ledger's y row does not intersect the arrows in this build") and honest note 3
  ("the dock row moved up in the current layout"; "ledger y-row is stale for this build") → should read: *the capture device
  reports a 48 dp 3-button navigation inset (`navigationBarBackground [0,2604][1236,2748]`) against the master's 24 dp gesture
  ledger, so the entire dock is translated −24.0 dp; the arrows sit at dp (27,718)-(35,730) / (85,718)-(93,730) = ledger
  742–754 minus 24; the ledger row itself is exact.*
- Step 4 prose "bottom bar (55,52,62)": the system band is `#17171E`; `#37343E` is the pill / track token (consistent with a
  probe taken at ledger coordinates, which lands 24 dp off).
- `docs/PLAN_CLOSEOUT_2026-12-04.md` C4 evidence ("ledger's y-row is stale") and Q4: resolved as above.

Quantitative cross-check (`build_evidence.log`): re-based by 72 px, the dock band 716–892 dp is 89.92 % pixel-identical to the
master; every differing component falls in a state/content slot (slider position 8 056 px, "100 %" vs "75 %", "1" vs "3",
"of 6" vs "of 12", Pen pill unselected 48 151 px) or in same-text glyph anti-aliasing ("Go to page:", "Text", "Sign":
same position within 0.4 dp, different rasteriser) or pill end-cap AA ≤ 2 px. No structural component elsewhere.

## 4 · Observations (no P-level; nothing re-opened, nothing new raised)

- **O1 — 48 dp navigation-inset layout is not a frozen variant.** On 3-button devices the dock sits at 692–868, the page
  viewport is 24 dp shorter and the peep shrinks (≈ 20 dp instead of 38 dp at the same stop). Behaviour is correct for
  edge-to-edge; whether a 3-button variant should be frozen is a design-seat question of the same family as C3 (last-page
  variant). Routed via the orchestrator if wanted; not a defect against the declared ledger.
- **O2 — OWED-DARK-PAGE unchanged.** White paper, no `#49454F` page outline, paper-light peep in dark mode; same root cause as
  booked (`pagePaint` white). No dimmed ink is visible in this peep band (page 2's top ≈ 20 dp is blank margin).

## 5 · Limits

Device frame captured mid-session (WIP present), so page content is not the master's fixture; SystemUI bars are exempt;
rsvg-vs-Android glyph rasterisation differs by ≤ 1 dp on text edges; the judgement of shapes and colours was made by this seat
on the attached renders plus the pixel census in `reports/close_c4/*.txt`.

## 6 · Bookkeeping proposed (not applied by this seat)

`docs/OWED_ITEMS.md` → OWED-ACC-B0-DARK: **CLOSED — board confirm 2026-12-04** (`reports/BOARD_C4_B0_DARK_CONFIRM.md`, attempt
`BOARD-C4-B0-DARK-A1`): whole-screen dark frame vs amended `S02_fullwidth_dark`: F6 fixed on device (arrows `#E6E0E9`,
396 px each, 0 pure-black, 13.17 : 1), chrome = master tokens and geometry; y-row delta −24.0 dp = capture device's 48 dp
3-button nav inset vs 24 dp gesture ledger — report-correction, not a layering finding; OWED-DARK-PAGE stays open under C1.

## OPEN_QUESTIONS

- Whether the 3-button navigation-inset layout (O1) should get a frozen variant — design seat, optional.
- Whether the client's GrapheneOS device runs gesture or 3-button navigation (real-device step; decides if O1 is ever visible).
