# R3 resubmission board — Direction A R2, pass 2

Board: fresh GLM 5.4 (author ≠ reviewer, design acceptance authority). Attempt `r3-board-p2-20261205T094008Z`.
Read-only on everything except this report and `docs/fdroid/concepts/r3/board_r2/`. No fastlane, product or git writes.
Sight check of this instance: images were displayed to it and described from sight (sheets 01–11: the stroke's
exit flick protrudes beyond the sheet's right edge; the pen's nib points up-right; the styleframe shows 9:41,
"multipage.pdf", five lorem-ipsum lines and a blue two-stroke mark).

## 1. Verdict

**SELECT DIRECTION A R2 — concept direction selected; production not yet authorised.** Zero open P0/P1.

- The rework clears every P1 of pass 1 (A-1 zig-zag, A-2 shape count / invisible pen, A-3 safe zone) and passes
  the reading test: the blind vision seat arrives at "writing, annotating or signing a document"; the board's own
  reading of the 48 px icon is "page with a scribbled signature and a pen".
- **Six P2 findings remain open and are binding before production acceptance** (§4, §5). Three concern the icon
  artwork itself, so the delivered `icon.png` is *not* production-ready: the signature's exit flick leaves the
  sheet and lies on teal (IC-5), the sheet touches the visible-square edge (IC-4), and `icon.png` is not rendered
  from `icon.svg` (IC-8). All three are parameter-level fixes that do not change the direction.
- Severity follows the pass-1 scale and its precedent (the same navy-on-teal failure mode was A-4, P2): the
  reading and the direction are intact, so these are "fix before production", not "fix before selection".
- Feature graphic meets FG-1..5 as delivered (the embedded icon inherits the icon findings).
- Styleframe: authenticity proven (exact LANCZOS resize of a custody-pinned capture, MAD 0.0). Its content does
  not meet SS-2/SS-3 (lorem ipsum, fixture title, automated two-stroke signature) — unchanged pass-1 S-1, open P2;
  the store screenshots must be captured fresh.

## 2. Inputs and method

Read: `BOARD_SELECTION.md` §5 (IC-1..8, FG-1..5, SS-1..5), `direction_a_r2/` (all nine files incl. `gen.py` and
the DejaVu note), `board/measure.py`, `board/compose.py`.
Measured with `board_r2/measure_r2.py` (imports the pass-1 `measure.py` unchanged; adds per-colour radial
counts, SVG parsing, SVG-vs-PNG render comparison, 48/144 px feature inventory, post-downscale contrasts, PNG
chunk inventory). Sheets built with `board_r2/compose_r2.py` (pass-1 `compose.py` builders, A2 columns).
Outputs: `board_r2/MEASUREMENTS_R2.json`, sheets 01–11, `icon48_pixelmap_A2.txt`, `SHA256SUMS`, `BOARD_LOG.md`.
SVG rendered with cairosvg 2.9.1 and rsvg-convert (engine tolerance MAD 0.019 — the yardstick for IC-8).
Geometry basis as in pass 1: 108 dp canvas, safe circle r = 156.4 px, visible square 85–427 px, visible circle r = 170.7 px.

| Sheet | Content |
|---|---|
| `01_icon512_A1_A2_svg_native.png` | 512 px native: pass-1 A \| A2 `icon.png` \| A2 `icon.svg` rendered |
| `02_icon48_A1_A2_native.png` | 48 px native on light and dark list backgrounds |
| `03_icon48_A1_A2_x8_nearest.png`, `icon48_pixelmap_A2.txt` | 48 px pixels as 8×8 blocks / as text |
| `04_featureGraphic_A2_native.png`, `05_…stacked_native.png` | feature graphic 1024×500 native, A2 alone and stacked under pass-1 A |
| `06_styleframe_A2_native.png` | styleframe 864×1920 native |
| `07_icon_safezone_overlay_A2.png` | safe circle / visible square / visible circle on the 512 artwork |
| `08_icon_launcher_mask_simulation_A2.png` | 48/96/144 px as-is and through circle and rounded masks (illustrative) |
| `09_feature_at_360dp_display_width.png` | banner at 1080 px (3x) and 360 px (1x) with 12/14/16 dp reference text |
| `10_svg_vs_png_A2.png`, `10b_svg_vs_png_tail_zoom.png` | SVG render vs `icon.png`, difference ×8, tail crop ×4 |
| `11_icon144_A2_native_x4.png` | `icon_144.png` native and ×4 |

## 3. Judgement matrix

| Criterion | A2 — Signed Sheet + Pen (rework) |
|---|---|
| IC-1 shapes ≤ 3 | **pass** — 3 foreground colours, 1 component each (paper 66,160 px / ink 14,363 / accent 5,663), 0 enclosed background regions |
| IC-2 stroke | **pass** — `<path>` M + 4 cubic Béziers, no `<polyline>`/`<line>`; width 34 ≥ 32; rendered stroke bbox 255 × 113 px ≥ 160; asymmetric; two S-turns (no closed loop — S-turn satisfies the rule). Letter resemblance noted (A2-4) |
| IC-3 pen | **pass with P3** — body 155.2 × 34 px (≥ 150 / ≥ 32) = 14 × 3 px at 48; nib base 18.6 px = 1.7 px at 48 (below the 3 px floor, pen still read) |
| IC-4 safe zone | **pass with P2** — stroke and pen entirely inside r 156.4: ink max r 151.5 (`icon.png`) / 155.6 (SVG), accent 129.0, 0 px outside; masks clip no stroke or pen. Sheet at 0 px from the visible square's top/bottom edge (rule: ≥ 8) — A2-2 |
| IC-5 contrast | **deviation, P2** — paper/bg 8.42, ink/paper 14.64, accent `#E65100`/paper 3.79, accent 0 px off paper; **617 ink px (4.3 % of the stroke) on teal at 1.74:1** — A2-1 |
| IC-6 tokens | **pass** — `#0B5563` / `#FFFFFF` / `#102A43` / `#E65100` (3.79:1 on white) / `#FFB300` rule only (4.69:1 on teal) |
| IC-7 reading | **pass with P2** — blind seat: "pen/pencil", "writing, annotating or signing a document" (pen ✓, sign ✓, document ✓); none of match / thermometer / stick+ball / M / W / pulse / crown / mountain / chart / task. "Capital letter A" is a letterform reading not in the literal list — A2-4 |
| IC-8 files | **pass with P2** — 512² / 48² / 144² RGB, chunks IHDR+IDAT(+IDAT)+IEND only; `icon_48` / `icon_144` exact LANCZOS (MAD 0.0, max 0); `icon.png` ≠ SVG render (MAD 0.911 vs 0.019 tolerance) and `concept.md` has three false claims — A2-3 |
| FG-1..5 | **pass** — 1024×500 RGB, bg `#0B5563`; icon square (71,101)–(370,400) exact; rule 301 × 13 at (70,392) `#FFB300` 4.69:1; text column from x = 422 (glyph left edge 425), right margin 88 ≥ 78; headline 82 px white (8.42:1), line 2 38 px `#DCE6EB` (6.64:1), line 3 "No account. No cloud." 34 px `#B4C3CD` (4.66:1) = 12.0 dp at 360 dp; after 1080 px downscale 8.42 / 6.51 / 4.61 (all ≥ 4.5); no other graphics, no nested cards; DejaVu note retained |
| SS concept stage | **authenticity pass; content P2** — exact LANCZOS 1236×2748 → 864×1920 of `reports/t14fr17/e2e/s3_01_after_done.png` (MAD 0.0, 32-px block max 0.0, source hash `aeecd9d1…` = custody `SHA256SUMS`), pixel-identical to the pass-1 A frame; no compositing, no synthetic ink (ink drawn by the app's pen in the e2e run). Content: lorem ipsum, "PDF Signer Fixture - Multipage", no SAMPLE marking, automated two-stroke signature — S-2 |

## 4. Findings

### Icon

- **A2-1 (P2) — the signature's exit flick leaves the sheet; navy ink on teal (IC-5).** `icon.svg` tail `C 374,222 382,218 390,220`
  ends at x = 390, the sheet ends at x = 381. On the 512 render 617 ink px (4.3 %) lie outside the paper, bbox
  [382,203,402,242], 58 px directly adjacent to the background, ink/bg 1.74:1. At 48 px: 10 off-sheet pixels (cols 36–37,
  rows 19–22); at 144 px: 123 px (sheet 11); visible in the banner at 300 px (sheet 04) and at 512 (sheets 01, 10b).
  Same failure mode as pass-1 A-4. The author's self-check reported "0 ink/acc px outside visible circle" (true, but not
  the IC-5 check) and never measured ink-on-teal. Reading unaffected (IC-7 pass). Fix: end the stroke on the paper
  (end x ≤ 364) or widen the sheet; re-render.
- **A2-2 (P2) — sheet touches the visible-square edge instead of keeping ≥ 8 px (IC-4).** Sheet y 85–427 = visible
  square 85–427: 0 px top and bottom (46 px left/right). Under the circle mask the page loses its straight top and
  bottom edges (white fills the circle's height, teal remains as side crescents); under the rounded mask the sheet's own
  corners are replaced by the mask's. Stroke and pen are not clipped; the icon still reads as a signed sheet (sheet 08).
  `concept.md` nevertheless claims "≥8 px margins (46/46/0…)". Brief criterion only for the store PNG (pass-1 OQ-2).
- **A2-3 (P2) — `icon.png` is not a render of `icon.svg`; `concept.md` inaccurate (IC-8).** `gen.py` draws the PNG by
  stamping circles along a sampled polyline with tail control points (380,218)→(385,221), but writes the SVG from a
  hard-coded string ending at (390,220). Result: ink bbox 402 (PNG) vs 406 (SVG), exact-pixel IoU 0.925, MAD 0.911 against
  the cairosvg render (engine tolerance 0.019; rsvg gives 0.893). False or unsupported `concept.md` claims: "≥8 px
  margins" (0 px top/bottom); "centre-line max r 134" (SVG: 139.1, rendered stroke r 155.6 — conclusion unchanged);
  "loop" (no closed loop; S-turns only).
- **A2-4 (P2) — the stroke is letter-adjacent.** The blind seat describes "a large black capital letter 'A'" (the
  leading arch is 6.4 px tall at 48 px, the rest of the stroke ≈ 3 px); the board reads a cursive "n"+"w"-like scribble.
  Not a listed forbidden reading, and the overall reading is right, but the leading arch dominates as a letter. Reduce the
  arch toward the stroke's height and/or add a loop or underline flourish; re-run the blind 48 px check after the change.
- **A2-5 (P3) — pen nib 1.7 px wide at 48 px** (18.6 px base at 512, below the 3 px floor of IC-3); body aspect 4.6:1
  reads as marker/crayon rather than pen at 512. The pen is recognised at 48 px by the blind seat and the board.
- **A2-6 (P3) — stroke safe-circle margin 0.8 px** for the SVG geometry (r 155.6 vs 156.4). Do not lengthen the tail;
  A2-1's fix resolves this.

### Feature graphic

- No finding of its own. It embeds `icon.png`, so it inherits A2-1/A2-3 until the icon is corrected. Icon tile is
  invisible against the banner (pixel-identical teal at the tile border) — acceptable, as in pass 1.

### Screenshots (concept stage)

- **S-2 (P2, carried unchanged from pass-1 S-1) — styleframe content does not meet SS-2/SS-3.** Lorem ipsum body
  text, internal fixture title "PDF Signer Fixture - Multipage", no "SAMPLE / FICTIONAL" marking, signature is the e2e
  run's two straight strokes placed after Done, status and 3-button navigation bars kept, clock 9:41. Authenticity and
  "no compositing / no synthetic ink" are proven; the frame is raw capture, so it defines no screenshot style. It is
  not a store screenshot and must not become one.

## 5. Binding production criteria (in addition to IC-1..8, FG-1..5, SS-1..5 of pass 1)

- **PC-1 (IC-5)** No ink outside the paper: ink ∧ ¬paper = 0 px and ink pixels adjacent to background = 0 on the 512
  render; accent likewise (already 0). Pen and stroke stay inside r ≤ 156 with ≥ 4 px margin.
- **PC-2 (IC-8)** One geometry source: render `icon.png` from `icon.svg` (cairosvg or rsvg) or emit the SVG from the same
  coordinates; MAD ≤ 0.05 against the SVG render, identical foreground bbox; `icon_48.png` / `icon_144.png` LANCZOS MAD 0.0;
  `concept.md` numbers equal to the re-measured values.
- **PC-3 (IC-4)** If the icon is ever used as an adaptive/launcher icon, sheet ≥ 8 px inside the visible square
  (y 93–419); for the F-Droid store PNG optional (OQ-2). Circle and rounded mask renders must keep stroke and pen unclipped.
- **PC-4 (IC-7)** After any change to the stroke: blind 48 px reading contains pen/sign and document/page and none of the
  IC-7 forbidden readings; the board recommends (not requires) removing the single-letter dominance (A2-4).
- **PC-5 (IC-3, recommended)** Nib base ≥ 32 px at 512 so the tip reaches 3 px at 48.
- **PC-6 (FG)** Rebuild the banner from the corrected icon; layout, copy and colours stay as pinned (FG-2/3) — A2 already matches.
- **PC-7 (SS)** Capture 4–5 new store screenshots from the release APK on emulator-5560 per SS-1..5: fictional form
  marked "SAMPLE / FICTIONAL" opened via the in-app SAF picker, no lorem ipsum, no fixture wording, a human-looking
  multi-stroke signature, identical clock/zoom/page position, bars treated identically in all shots, custody-pinned sources.

## 6. Acceptance procedure for production

1. Reworked icon + banner + screenshots in the fastlane set; `concept.md`/notes updated to the measured values.
2. Recommended pre-check: blind 48 px description of the new `icon_48.png` (fresh vision instance, neutral prompt).
3. Fresh GLM 5.4 board (author ≠ reviewer) re-runs `board_r2/measure_r2.py` and `compose_r2.py` against the production
   files and checks IC-1..8, FG-1..5, SS-1..5, PC-1..7 at actual display sizes. Production acceptance requires zero open P0/P1/P2.

## 7. Log

- `board_r2/BOARD_LOG.md` — start and end lines with attempt ID and UTC. Evidence hashes: `board_r2/SHA256SUMS`.
- Input hashes: `board_r2/MEASUREMENTS_R2.json → inputs_sha256`.
