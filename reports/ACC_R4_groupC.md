# ACC R4 — Group C (portrait regression S02 / S03 / S04b) — UI/UX acceptance, iteration 1

- Board: UI/UX acceptance, China-GLM5.4, fresh instance; render author = R3-RENDER lane (author ≠ reviewer). 2026-12-01 07:15 UTC.
- Method: whole-screen sheets `artifacts/acc_r4/sheets/side_{S02,S03,S04b}_light.png` (sha256 fd01bdb7… / c42416b2… / 85152527…; left = master SVG raster, right = :ui-preview harness render, 1236×2748 @3x, PlaceholderPage content), viewed whole, then 2–3× stacked crops + diff heat maps by eye; boxes/colour runs measured in dp on the 3x raw files (master / ACC#6 accepted frame / R4). Master SVG sources unchanged since T12-R1 (S02 4f1ec968…, = ACC#4–6); the R4 master PNGs are a softer re-rasterisation (glyph AA only, boxes within 0.3 dp of the ACC#6 PNGs).

| Screen | Verdict |
|---|---|
| S02 document surface (light) | **ACCEPT** — no regression |
| S03 pen sheet (light) | **ACCEPT** — no regression |
| S04b signature placement (light) | **ACCEPT** — no regression |

## S02 — ACCEPT
- Top bar #F7F2FA rows 24.0–124.0 dp = 64 dp bar (24–88) + 36 dp band (88–124); master 24.3–123.7 (AA fringe). Back (24,44)-(40,60) [= master 23.7,43.7-40.3,60.3; = ACC#6 exactly], share (319,42)-(337,62), overflow (377.7,43.7)-(382.3,60.3): 48 dp targets at x 8/304/356, icons centred y 52; title (65,46.7)-(183.7,68.3) vs master (64.7,46.7)-(184,69.3).
- 64 dp Row fix evidenced by what sits below: band text "Page 3 of 12" (170.3,100.3)-(242.7,113) (master 101.7–115.3; 1.3 dp font metric, identical in ACC#6) and page frame stroke x 36.0/375.0, y 140.0/619.0 (master rect 36,140 340×480) — a 52 dp bar would lift both 12 dp. Band bg ends 124.0 (rows 125–135 #FEF7FF).
- Page: label, lines (60,164)-(352,172)/(60,180)-(320,188)/(60,196)-(336,204), field 70–250×300–336 (2 dp #6750A4 stroke, #EADDFF fill), checkbox — = master. Bottom bar #F7F2FA 636–892: prev/next (37,664)-(45,676)/(355,664)-(363,676); track 88–324×672–680, fill to thumb cx 147 (3/12); "Go to page:" (88.7,722.7)-(158.7,736) (= ACC#6; master 3 dp lower); input 196–252×704–752; Go 260–324×704–752 #6750A4; pills 36/152/268–372×764–812, Pen selected #EADDFF + #21005D label, Text/Sign #E6E0E9.
- vs ACC#6 frame (`renders_acc6_s02/raw/render_S02_light_fresh_open.png`): icons, input, pill boxes, labels 0 px differ; all remaining diffs are fixture state (title "form.pdf"→"contract.pdf", band "Page 1 of 1"→"Page 3 of 12", thumb end→147, Pen unselected→selected = master state).

## S03 — ACCEPT
- Scrimmed top bar #A7A4A9 (master #A8A4AA, 1/255): back + overflow as S02, share ABSENT (x 300–352 empty both), NO band (rows 125–139 scrimmed surface #ACA7AD, frame top 140.0). Scrim over the full screen both (surface #ACA7AD vs #ACA8AD).
- Sheet top 480 dp both, 28 dp corners (edge reaches x 2 dp at y 497/498), handle (190,492)-(222,496); "Pen", "Colour", swatches cx 52/108/164/220/276 cy 596 (selected black + #6750A4 ring x 29–75, others #1D4ED8/#DC2626/#047857/#7C3AED with #CAC4D0 ring, 43 dp), "Thickness", track 24–260×656–664 = 236 dp, fill to thumb cx 142, "3.0 pt" (276.7,656.3)-(308.7,668.3), hint (24,736)-(259,748), Cancel 24–200×764–812 outlined, Done 212–388×764–812 #6750A4 — every box = ACC#6 frame (0 px differ in title/hint/slack rows; ring/outline AA ≤176).
- Velocity preview rows x=42 717–725, x=200 695.7–705, x=370 671.7–679.7 (master 716.3–723 / 695–703.3 / 671–678 → ≤1.7 dp). Differs from ACC#6 (~3 dp higher) because the app draws the real ink profile while the harness draws the master path (`PenSheet.kt:78-105`) — not a layout change.

## S04b — ACCEPT
- Top bar back+share+overflow and band exactly as S02; NO scrim (rows 125–135 #FEF7FF, page #FFFFFF); frame 36–376×140–620.
- Dashed frame #6750A4 dash 6/4, outer 80–300×290–390 (master 80.3–299.7×290.3–389.7); ring handles r10/hole r4 at (90,300),(290,300),(90,380),(290,380); blue ink (118.7,324.3)-(261,367.7) vs master (120,325)-(259.7,367) — same wave, 2.5 dp stroke (3× crop inspected).
- Sheet top 640 dp both, handle (190,652)-(222,656), "Placed signature" (25.7,675.7)-(172.7,695) (master 1 dp up/left), hint (25,705.7)-(293.3,718.3), Delete 24–200×736–784 outlined, Done 212–388×736–784 filled = master rects; sheet region vs ACC#6 907 px differ (0.10 %, AA only).
## Notes (non-blocking)
- Harness: the R4 set carries no system chrome — status rows 0–24 blank (master shows the "09:30 / 5G 100%" stand-ins) and no gesture pill at 152–260×902–906 (master's own "exempt surface"). App insets intact (bar at 24.0, bottom bar/sheet end at 892.0) → capture pipeline, not an app delta; same exemption Group A applied to S04c. Whole-emulator system-chrome evidence stays with T14R.
- Whole-panel sheet diffs (L vs R, >30): S02 3.0 %, S03 3.9 %, S04b 3.5 % — glyph AA, the status/gesture stand-ins, swatch/velocity AA only.
- Loop accounting: 0 failed passes in this group. Verdicts: S02 ACCEPT · S03 ACCEPT · S04b ACCEPT.
