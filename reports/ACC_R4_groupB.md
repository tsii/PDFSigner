# ACC R4 — Group B (landscape masters S02, S03, S04b; DR-11) — UI/UX acceptance, iteration 1

- Board: UI/UX acceptance, China-GLM5.4, fresh instance (render author = implementation lanes; author ≠ reviewer). Delta restart (abort ledger #15), no prior output existed.
- Method: whole-screen side-by-side (master LEFT / render RIGHT) on the six sheets; boxes/colours measured on the raw renders `artifacts/acc_r4/render_S{02,03,04b}_land{,_dark}.png` (2748×1236 = 916×412 dp @3x; px = 3·dp).
- Sheets (sha256): side_S02_land c8c34de2ff2a2d00 / _dark 7eca070e4cb096fb; side_S03_land 3fe0928c116b40b4 / _dark 6f06982d7283c1d6; side_S04b_land c1410fd55e9f03f1 / _dark e9f3a3be8eaeb991. 2026-12-01 07:28 UTC. Floors per R1_MASTERS_RATIONALE.

| Screen | Light | Dark |
|---|---|---|
| S02 document surface (landscape) | **REQUIRED_CHANGES** | **REQUIRED_CHANGES** |
| S03 pen side sheet (landscape) | **REQUIRED_CHANGES** | **REQUIRED_CHANGES** |
| S04b signature placement (landscape) | **REQUIRED_CHANGES** | **REQUIRED_CHANGES** |

**Common root defect (all six sheets):** the app is a bare 412-dp column floating in the 916-dp viewport — non-background content confined to x[252,664] y[24,388]; samples at y=200 dp: x=50/150/800 dp = pure background (#FEF7FF / #141218); status strip and gesture inset hold 0 non-bg px. Page anchored to the column's left (x=276=252+24), rail/sheet to the column's right (664) → the control surface covers the page in every screen.

**S02 — REQUIRED_CHANGES**
- Document share 14.4 %: page outline x[276,408.3] y[104,372] (268 tall ✓), visible width 132 dp (floor 55 %; master 620 = 68 %). Rail overlays the page rect: rail x[408,664] y[88,388] (256×300 ✓, 28 % ✓) sits on the page; field "Jane Appleseed" cut at x=408 mid-word.
- Top bar 412 wide: title glyphs x[317,435.3], "Page 3 of 12" x[422.7,494.3] → 12.6 dp overlap, "P" drawn over "df" of ".pdf" (no clear centred indicator).
- Matches: pills 216×48 at y 206/262/318 (x[424,640]); Go 63×48 x[584,648] y[150,198]; field 56×48; track 104×8 x[484,588] + thumb; prev/next ≈x 437–447 / 615–623; back/share/overflow present; inset free of controls; colour roles = master palette (dark Go #D0BCFF/#381E72 ✓).

**S03 — REQUIRED_CHANGES**
- Scrim not full-viewport: scrimmed only inside the column x[252,664] (full height; bg×0.68 = (172,167,173)); x<252 and x>664 stay bare. Document share 4.5 %: page visible x[277,318] = 41 dp (floor 55 %; master 520 = 57 %); sheet covers it from x=316.
- Sheet x[316,664] y[88,388] (348×300 ✓, 38 % ✓), left corners rounded / right square ✓, but flush with the column edge — 252 dp dead background to its right. TWO handles 31.3×4 at y[100,104] and y[116,120] (master: one 32×4 at y=100).
- Missing: "3.0 pt" label, velocity preview + caption, Cancel/Done row (no #79747E outline, no second #6750A4 pill in the capture); sheet ends y≈329, ~59 dp blank below. Swatches 45–47 dp, pitch 56 ✓ (1→3), green→purple ≈42–44 (touching).
- Z-order: page ink stroke (unscaled #1D1B20 / #E6E0E9) x[375,605] y[364,412]: 7,769 px inside the sheet rect, 10,623 px over scrim — drawn ABOVE sheet and scrim, enters the inset. Top bar: back, title, overflow, NO share ✓.

**S04b — REQUIRED_CHANGES**
- Document share 4.5 %: page white x[277,318] = 41 dp (floor 55 %; master 520 = 57 %); sheet covers it from x=316. No scrim ✓. Sheet x[316,664] y[88,388] (348×300 ✓), shape ✓, flush with the column edge; handle 31.3×4 y[100,104] ✓; title + two-line hint ✓.
- Placement frame + ink NOT visible: 0 px of #1D4ED8, no #6750A4 dashed frame / corner handles (master frame lies entirely under the sheet).
- Delete/Done: outline x[364,483.7] y[202,250] (119.7×48), filled x[496.3,615.7] (119.3×48), gap 12.6 → 120+13+120, not 142+8+142 (master x=592/742, y=244). Title/indicator collision as S02; share ✓.

**Whole-screen judgement:** no render shows the master composition (document dominant, chrome docked at the viewport's right edge); hierarchy is broken by the title/indicator collision (S02, S04b), ink over the sheet (S03) and the missing action row (S03). Action shapes, pill heights, swatch sizes, rail/sheet dimensions and theme colour roles are right where present.

**Required changes (both themes):** (1) root surface fills the 916×412 window — lane hypothesis: fixed/stale portrait width 412 dp at the root; (2) S02: page 620×268 at (24,104), rail (660,88) 256×300, nothing over the page, "Page 3 of 12" centred at x=458 with master title clearance; (3) S03: full-viewport scrim, page 520 at (24,104), sheet x[568,916], one handle, restore "3.0 pt" + velocity preview/caption + Cancel/Done 142+8+142 at y=316, ink beneath scrim and sheet, nothing in the inset; (4) S04b: page 520, sheet x[568,916], frame + ink + 4 handles visible on the page, Delete/Done 142+8+142 at x=592/742 y=244.

# ACC R4 — Group B (landscape S02, S03, S04b) — UI/UX acceptance, iteration 2 (after harness fix ac37155)

- Board: China-GLM5.4 fresh instance, author ≠ reviewer; 2026-12-01 07:40 UTC. Whole-screen sheets (sha256/16): side_S02_land 09f57723931dbaef / _dark 3348bf2587213992; side_S03_land 31d613ff7edefb48 / _dark ffaf6c75bf60096f; side_S04b_land 423cc82485f0a566 / _dark 1d4e63c856617321; boxes/colours measured on the raw 2748×1236 renders (px = 3·dp).
- Root surface FIXED on all six (iteration-1 common defect closed): content fills the 916×412 window; page x[24,644] / [24,544] y[104,372] with the master text lines at y 128/144/160; chrome docked at the viewport's right edge; status strip free.

| Screen | Light | Dark |
|---|---|---|
| S02 document surface | **ACCEPT** (P3 notes) | **REQUIRED_CHANGES** |
| S03 pen side sheet | **REQUIRED_CHANGES** | **REQUIRED_CHANGES** |
| S04b signature placement | **REQUIRED_CHANGES** (one P2) | **REQUIRED_CHANGES** (one P2) |

**S02** — page 620×268 = 68 %; rail x[660,916] y[88,388] 256×300 = 28 %, nothing over the page; "Page 3 of 12" x[422.3,494.7] centred 458.5, no collision; share x[823,841], overflow x[881.7,886.3]; track x[736,840] 104×8, thumb ⌀19; pills x[676,892] 216×48 at y 206/262/318 (#EADDFF/#E6E0E9 | #4F378B/#37343E); Go #6750A4 | #D0BCFF; inset 0 non-bg px — matches.
- P3 (both): prev/next ink #000000 (master #1D1B20 | #E6E0E9), 8×12 at x[689,697]/[867,875] y[108,120] → centre y 114, 6 dp above the slider axis (120); Go row x[772,828]/[836,900] (56×48, 64×48) 8 dp right of master (766/828) → Go's right edge 900 overshoots the pills' 892; indicator centred at y≈56 (master baseline 66); sample field/checkbox at y 266/324 (master 200/248 — document content, not chrome).
- **Dark P1:** the #000000 arrows sit on the #1D1B20 rail → contrast 1.2:1; prev/next not perceivable.

**S03** — scrim full-viewport ✓ (bg×0.68 at x 0–24 and 544–568, top bar dimmed); page 520×268 = 57 %; sheet x[568,916] y[88,388] = 38 %, 28-dp left corners; top bar back/title/overflow, no share. Swatches ⌀43–44, selection ring 3 dp #6750A4 | #D0BCFF, outlines #CAC4D0 | #49454F, label sizes — match.
- **P1:** Cancel/Done absent from the viewport (no #79747E outline, no second #6750A4 pill); "3.0 pt", velocity preview and caption absent. Cause: content column at x≈617 (pad 48 vs 24) and rhythm ≈1.3× — Pen baseline 155 (134), Colour 188 (160), swatches cy 221 (188), Thickness 269 (230), slider cy 320 (244) — the slider lands where the master holds the action row (316–364).
- **P1:** ink-coloured stroke (#1D1B20 | #E6E0E9, unscaled = above scrim and sheet) x[740,857] y[360,412]: 7,989 px over the sheet, 10,686 px in the gesture inset (inset non-bg 11,308 px; floor 0), 0 px on the page.
- **P2:** two handles 32×4 at y[100,104] and y[116,120] (master and the accepted portrait render: one); swatch pitch 56/56/55.3/42.7 → green x[790.7,832.3] and purple x[832.7,875.7] touching (master 12-dp gaps); slider track 236 wide (master 180).

**S04b** — page 520×268, no scrim, sheet x[568,916] y[88,388], one handle 32×4 at (726,100); "Placed signature" (618,143) + two-line hint (baselines ≈164/179); top bar with share, indicator centred 458.5; inset, page–sheet gap and left margin 0 non-bg px. Placement frame ON the page: dashed #6750A4 | #D0BCFF (≈6/4) x[77,279] y[263,345] = 202×82, four ⌀20 handles with #FFFFFF | #381E72 centre dots, ink #1D4ED8 x[106.7,249] y[288.3,331.7] inside the frame — match.
- **P2 (both):** sheet content padded 48/48 (master 24 left / 32 right) → Delete outline x[616,736], Done filled x[748,868], both y[202,250] = 120+12+120 at y 202 (master 142+8+142 at x 592/742, y 244); floors met (48 tall) but action shape/position deviate and the sheet's lower 138 dp is empty (master 96). P3: frame centre y 304 (master 250) — placement state, not chrome.

**Required changes:** S02 dark (light P3s optional): tint prev/next with on-surface (#E6E0E9 | #1D1B20), centre them on y 120, align the Go row to x 766/828. S03 both: sheet padding 24 and the master rhythm so that "3.0 pt" + velocity preview/caption + Cancel/Done 142+8+142 at y 316 fit the 300-dp sheet; one handle; swatch pitch 56; track 180; pen stroke beneath scrim and sheet, inside the page, nothing in the inset. S04b both: padding 24/32 → Delete/Done 142+8+142 at x 592/742, y 244.

# ACC R4 — Group B (landscape S02, S03, S04b) — UI/UX acceptance, iteration 3 (after 290e20a; final)

- Board: China-GLM5.4 fresh instance, author ≠ reviewer; 2026-12-01 08:21 UTC. Sheets (sha256/16): side_S02_land 06d0da022bdfebde / _dark 09648d960608a620; side_S03_land 6b8540db53becd97 / _dark ab0b494153fe81eb; side_S04b_land a2ff0f3cf57fb004 / _dark d9206fc51795010e; boxes/colours measured on the raw 2748×1236 renders (px = 3·dp; captures 07:59–08:05 UTC, cross-checked against the HEAD code below).
- Harness note (not an app defect): the composite sheets draw the master at 0.54 px/dp (494×222, top-left) beside the render at 1.2 px/dp (1100×494) — not scale-matched; masters were additionally viewed full-size (m_S0*_land*.png 1236×556).

| Screen | Light | Dark |
|---|---|---|
| S02 document surface | **ACCEPT** (P3 notes) | **ACCEPT** |
| S03 pen side sheet | **REQUIRED_CHANGES** (P1 + P2) | **REQUIRED_CHANGES** (P1 + P2) |
| S04b signature placement | **REQUIRED_CHANGES** (two P2, no P0/P1) | **REQUIRED_CHANGES** (two P2, no P0/P1) |

**S02** — page x[24,644] y[104,372] 620×268 = 68 %; rail x[660,916] y[88,388] 256×300 = 28 %; 0 non-bg px in the page–rail gap, margins, status strip and inset; top bar back / title / "Page 3 of 12" x[422.3,494.7] centred 458.5 / share / overflow; pills x[676,892] 216×48 at y 206/262/318; Go 64×48, field 56×48 (#79747E outline); track 104 wide.
- Dark P1 CLOSED: prev/next #E6E0E9 on the #1D1B20 rail (13.2:1); light #1D1B20 = master.
- P3 (on record, unchanged): Go row x[772,828]/[836,900] 8 dp right of master (766/828), right edge overshoots the pills' 892; next arrow x[867,875] (master 859–867; same px as iteration 2); indicator glyph centre y≈57 (master ≈60); placeholder document lines shorter than the master's (document content).

**S03** — scrim full-viewport (bg×0.68 at x 0–24 and 544–568, top bar and inset dimmed); page 520×268 = 57 %; sheet x[568,916] y[88,388] 348×300 = 38 %, 28-dp left corners; ONE handle 32×4 at (726,100); top bar back/title/overflow, no share; z-order CLOSED (0 unscaled ink px outside the sheet, inset 0); swatches ⌀44 + 3-dp ring, pitch 56; track 180; "3.0 pt", preview and caption present; all content down to the caption ends by y 348.
- **P1 (both):** the Cancel/Done row is NOT at y 316–364 as reported: pills x[592.3,733.7] / [742.3,883.7] (142+8+142 ✓) with top y 360.3, cut by the sheet's bottom edge at 388 — 27.7 dp of 48 visible, labels (y 368–379) on the edge; floors targets ≥44 / pills ≥48 not met, master keeps 24 dp below the row. Rhythm drift vs master baselines: Pen 129 (134), Colour 160 ✓, swatch cy 191 (188), Thickness 239 (230), slider cy 260 (244), value 265 (250), preview y 274–328 (250–289; 54 tall vs 39 — `VelocityPreview` hard-codes 54 dp), caption 346 (308), row 360 (316): spacer rhythm, no master-pinned slot.
- **P2 (both):** Cancel FILLED #6750A4 | #D0BCFF, identical to Done (master/portrait sheet: 1-dp #79747E outline + primary label) → no secondary/primary hierarchy. Cause: `PenSheetSideContent` calls `PdfSignerButton` for both without `style = PdfSignerButtonStyle.Outlined`.

**S04b** — page 520×268 = 57 %, no scrim; sheet x[568,916] y[88,388] 348×300, 28-dp corners, one handle 32×4; "Placed signature" (593, baseline 133; master 140) + hint; frame ON the page: corners (78,264)–(277,344) = 200×80 (master size), four ⌀20 handles, ink #1D4ED8 inside; indicator centred 458.5, share ✓; inset/margins/page–sheet gap 0 non-bg px. Delete x[592,734] / Done x[742,884] = 142+8+142 ✓ at insets 24/32 ✓, 48 tall ✓.
- **P2 (both):** row at y 185–233, 59 dp above the master (244–292, reported as reached); 155 dp of empty sheet below it (master 96) — the 10/8/24 spacers are not derived from the master and the one-line hint shortens the stack further.
- **P2 (both, regression vs iteration 2 where Delete was outlined):** Delete FILLED like Done (master: 1-dp #79747E outline + primary label). Same cause: `sheetBodyLandscape` without `style = Outlined`.
- P3: hint wraps to one line (x 593–862; master two lines, baselines 166/182); handle 2 dp left of master (728); frame centre y 304 (master 250) — placement state, not chrome.

**Required changes:** S03 both: pin the content to the master slots (baselines 134/160/188/230/244/250, preview 39 tall, caption 308) so the row sits at y 316–364 fully inside the 300-dp sheet; Cancel outlined. S04b both: Delete outlined; row at y 244–292 (offset after the hint ≈62 dp, or explicit master offsets). S02: P3s optional.

# ACC R4 — Group B (landscape S03, S04b) — UI/UX acceptance, iteration 4 (deputy-authorized, after a2c8105; FINAL)

- Board: UI/UX acceptance, China-GLM5.4 fresh instance, author ≠ reviewer; 2026-12-01 08:41 UTC. Scope S03 + S04b only (S02 light/dark stay ACCEPTED, closed). Sheets (sha256/16): side_S03_land 5d5101946f607d2a / _dark cea807b930bde486; side_S04b_land 92d3d55feefea213 / _dark 8a687571be808881 (captures 08:27–08:29 UTC = a2c8105 working tree; diff cross-checked). Boxes/colours measured on the raw 2748×1236 renders (px = 3·dp); masters judged from the 916×412 SVG spec plus the full-size PNGs (m_S0*_land*.png), additionally in a scale-matched sheet crop (master LEFT / render RIGHT at 3 px/dp).

| Screen | Light | Dark |
|---|---|---|
| S03 pen side sheet | **ACCEPT** (P3 notes) | **ACCEPT** (P3 notes) |
| S04b signature placement | **ACCEPT** (P3 notes) | **ACCEPT** (P3 notes) |

**S03 — every iteration-3 P1/P2 CLOSED (both themes).** Scrim full-viewport (bg×0.68 (172,167,173) at x 0–24, 544–568, status strip and inset; bar×0.68 (167,164,169) | (19,18,21)); page 520×268 at (24,104) = 57 %, dimmed; sheet x[568,916] y[88,388] 348×300 = 38 %, 28-dp left corners (edge x 587→568 over y 89–116); ONE handle 32×4 at (726,100); top bar back x[24,40] y[44,60] / title baseline 64 / overflow x[881.7,886.3], no share, no indicator. Content: "Pen" baseline 134.0 (master 134); "Colour" 156.0 (160); swatches ⌀44 with 3-dp #6750A4 | #D0BCFF ring (selected) / 1-dp #CAC4D0 | #49454F outline, cy 183.2 (188), cx 620.2…844.2, pitch 56 (master 614…838); "Thickness" 219.3 (230); track x[592,772] = 180 ✓, cy 238.3 (244), thumb ⌀20 at x≈682; "3.0 pt" x[782.3,814.7] baseline 243.0 (250); preview #1D1B20 | #E6E0E9 x[618.3,879.7] y[250.3,289.3] = 39 tall ✓ (master 606–870 / 250–289), 5.7–6.7 dp thick, rising left→right; caption baseline 310.7 (308). **Action row: Cancel OUTLINED** — 1-dp #79747E | #938F99 ring (y 315.3–316.0), sheet-coloured fill, label #6750A4 | #D0BCFF centred 663 — x[592,734] y[315.3,363.3]; **Done filled** #6750A4 | #D0BCFF, label #FFFFFF | #381E72 centred 813.3, x[742,884] y[315.3,363.3] → **142+8+142 ✓, 0.7 dp off the master's y 316–364**; 24 dp of clear sheet below the row (master 24). Inset y 388–412: 0 non-scrim px over the full width; 0 unscaled ink px on the page, margins, page–sheet gap, inset and status (z-order holds).
- P3 (both, on record): the mid-group sits 4–11 dp above the master (Colour −4, swatch cy −4.8, Thickness −10.7, track −5.7, value −7) while title, preview slot, caption and row are within 3 dp — "slot-exact" holds for the pinned slots, not for the label baselines: "Thickness" is 2.3 dp under the swatches (master 8.7) and 9 dp over the thumb (master 4). Swatch ring starts x 596.7 (master overhangs the margin at 590.5); preview starts x 618.3 (master 606). Caption descenders end y 313.0, 2.3 dp above the Cancel outline (master 4.7). Handle 2 dp left of master (726 vs 728).

**S04b — every iteration-3 P2 CLOSED (both themes).** No scrim (bg #FEF7FF | #141218 at (10,200); bar and page undimmed); page 520×268 at (24,104); sheet x[568,916] y[88,388], 28-dp corners, ONE handle 32×4 at (726,100); top bar back / title / "Page 3 of 12" x[422.3,494.7] centred 458.5 / share x[823,841] y[42,62] / overflow. Placement frame ON the page: dashed #6750A4 | #D0BCFF (5.7 on / 4.3 off) x[78.3,277.7] y[264.3,343] = 200×80 (master size), four ⌀20 handles with #FFFFFF | #381E72 centre dots, ink #1D4ED8 ≈3 dp x[107,249] y[288.3,331.7] inside the frame, 0 ink px outside. **Delete OUTLINED** — 1-dp #79747E | #938F99 ring at y 244.0–244.7, sheet fill, label #6750A4 | #D0BCFF centred 663.5 — x[592,734] y[244,292]; **Done filled** x[742,884] y[244,292] → **142+8+142 at the master's exact x 592/742, y 244–292 ✓**; 96 dp of clear sheet below (master 96). Inset y 388–412 and status strip: 0 non-bg px over the full width.
- P3 (both, on record): "Placed signature" baseline 133.0 (master 140); hint one line ≈13 sp, baseline 158.0 (master two lines 12 sp, 166/182) — the string fits one line at the content width, leaving 83 dp between hint and row (master 58); frame centre (178,304) vs master (180,250) — placement state, not chrome; indicator glyph baseline 60.7 (master 66; same as accepted S02); handle 2 dp left.

**Whole-screen judgement (FINAL):** both screens reproduce their masters' composition (document dominant at 57 %, chrome docked at the viewport's right edge at 38 %), colour roles, hierarchy and action shapes in both themes; the outlined secondary + filled primary pair reads correctly; all iteration-3 P1/P2 findings are closed with pixel evidence. Remaining deviations are ≤11 dp spacing/typography P3s — no open P0/P1/P2. Group B landscape S03/S04b: ACCEPTED and closed; findings above go to deputy disposition only as P3 notes.
