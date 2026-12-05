# R3 icon candidates — three compositions of Direction A (lane R3-ICON-CANDIDATES)

Why: the corrected icon of 0c336c0 passes every numeric check but fails the reading test — a neutral blind reader saw
"a tiny app tile … the text 'App' … a generic application placeholder". Cause (author's sight check, `../` previous
row of `overview.png`): four letter-like arches (18 × 9 px at 48) read as text on a white rounded tile, and the pen is a
short orange stick 17.5 px away from the scribble. All three candidates below keep the selected metaphor
(white sheet + one handwritten ink stroke + orange pen) and the tokens, and change the composition so that at 48 px the
**pen is the largest element and sits in the ink**, and the stroke is **one open S-turn** (a scribble, not letters).

| | cand_a — "signature at the bottom, pen in writing position" | cand_b — "compose pose on a dog-eared page" | cand_c — "mirror compose pose, pen arriving" |
|---|---|---|---|
| Sheet | 270 × 325, rx 12 | 250 × 325, rx 12, **top-right corner cut 62 px** (clip-path on the sheet rect = still one shape) | 270 × 325, rx 12 |
| Stroke | tall S (crest → trough → rising tail), 3 cubics, w 40, bbox 178 × 119 | S-wave trailing right from the nib (trough → crest), 3 cubics, w 40, bbox 180 × 96 | tall S arriving at the nib from the left, 3 cubics, w 40, bbox 176 × 106 |
| Pen | 152 × 42 px body + 46 px nib, **73° steep**, tail upper right, tip (292,346) **on the stroke's end** | 158 × 44 px body + 50 px nib, **45° through the page centre**, tip (203,328) **on the stroke's start** | 158 × 44 px body + 50 px nib, **55° from the upper left**, tip (300,348) **on the stroke's end** |
| Pen–ink contact | nib tip inside the ink's end cap (gap 1.0 px; ink/accent 3.86:1) | nib tip inside the ink's start cap (gap 1.0 px) | nib tip inside the ink's end cap (gap 1.0 px) |
| Ink / accent max r → margin to r 156.4 | 139.7 / 145.6 → 16.4 / 10.8 | 145.3 / 123.7 → 11.0 / 32.7 | 148.9 / 112.5 → 7.3 / 43.1 |
| At 48 px | ink 15 × 10 px, pen 7 × 16 px | pen 14 × 14 px, ink 16 × 8 px | ink 14 × 9 px, pen 11 × 15 px |
| Numeric criteria (IC-1..6, IC-8, PC-1/2/3/5, rsvg IC-1) | **pass** | **pass** | **pass** |

Full table: `MEASUREMENTS.md`; per-candidate numbers and hashes: `cand_*/concept.md`; raw: `cand_*/measure/measure_*.json`.

## Status and scope

- Attempt `R3-ICON-CANDIDATES-a1`, start 2026-12-05T11:19:02Z, end 2026-12-05T11:57Z (UTC). Seat: visual implementation
  (`my/China-GLM5.4`), worktree `wt/r3prod`, branch `r3-production`, base 0c336c0.
- Written only under this folder. **Not touched**: `fastlane/`, `featureGraphic`, `phoneScreenshots`, product code,
  `direction_a_r2/`, `board/`, `board_r2/`. No merge; nothing of this set is in the store metadata.
- **IC-7 (blind 48 px reading) was not run by this lane** — no board acceptance is claimed. The "expected words" in the
  concept files are the author's design intent, not a test result.

## Reproduce

```
python3 gen.py                 # CANDS geometry -> cand_*/icon.svg -> icon.png (cairosvg) -> icon_48/144 (LANCZOS), previews, overview.png
python3 verify.py              # direction_a_r2/selfcheck.py per candidate (board measure.py + measure_r2.py imported unchanged)
                               # -> cand_*/measure/measure_<cand>.json + evidence PNGs, MEASUREMENTS.md, SHA256SUMS; exit 1 on any fail
```
`explore.py` rendered the rejected stroke variants kept in `evidence/`. Tools: cairosvg 2.9.1, rsvg-convert 2.54.7,
Pillow 12.3.0, numpy 2.4.6, scipy 1.17.1 — nothing installed.

## Notes for the board

1. **Dog-ear (cand_b only).** The sheet `<rect>` carries `clip-path="url(#sheetclip)"`; the clip pentagon is the last
   element of the SVG. Nothing else is painted, so IC-1 is unchanged (3 foreground components, 0 enclosed background
   regions, verified on the cairosvg and the rsvg render). `board_r2/measure_r2.py` keeps parsing the file: the first
   `<path d=` is the stroke, the two `<polygon>` are body and nib, the sheet rect regex matches with the extra attribute.
   The cut is the strongest "document, not tile" cue at 48 px (5.8 px diagonal). If the board prefers it on another
   candidate, it is one entry: `"corner_cut": 62` in that candidate's sheet (check the pen's tail stays clear of the cut).
2. **Why no loop and no double wave.** `evidence/variants_explored_a.png`: a loop with a 40 px stroke collapses to a
   letter-like blob at 48 px ("a / σ / 6", the A2-4 risk); two S-turns lean to "m / w". One open S-turn per candidate
   satisfies IC-2 (≥ 1 S-turn) without a dominant arch.
3. **Pen–ink contact.** The nib tip sits inside the stroke's round end cap (start cap in cand_b) so the contact survives
   the LANCZOS 48 px step; the ink–accent gap is 1.0 px and ink/accent is 3.86:1, which IC-5 accepts (gap > 0 or ≥ 3:1).
   Per-colour component counts are unaffected by the contact (IC-1 counts per colour).
4. **IC-1 sensitivity.** `measure.py` counts exact-colour components ≥ 4 px, so a 4 px run of one anti-alias blend at a
   flat extremum of the stroke would count as a fourth "shape". The trough / end points were chosen so that both engines
   give exactly 3 (A's first trough at x 240 produced such a run; it is at x 238 now).
5. The board's `svg_geometry` reports `max_centreline_plus_half_stroke` = 167.3 px for cand_a because it adds the stroke's
   half-width to the pen's tail corner; the rendered measure (PC-1) is accent max r 145.6 → 10.8 px margin.
6. `sheet_margins`: 8.7 px top / bottom (PC-3), 35.7 / 36.7 px (A, C) or 45.7 / 46.7 px (B) left / right.

## Files

```
gen.py  verify.py  explore.py            one geometry source per candidate; verification; variant exploration
overview.png                              48 px (light + dark list) | 48 px x6 nearest | 144 px | 512 px of A / B / C and the 0c336c0 icon
MEASUREMENTS.md  SHA256SUMS
cand_{a,b,c}/icon.svg  icon.png  icon_48.png  icon_144.png  concept.md  preview.png  measure/
evidence/variants_explored_{a,b,c}.png  evidence/nib_contact.png
```
