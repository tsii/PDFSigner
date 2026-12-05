# cand_a — "Signature at the bottom, pen in writing position"

Lane R3-ICON-CANDIDATES (visual implementation, `my/China-GLM5.4`), attempt `R3-ICON-CANDIDATES-a1`, 2026-12-05.
Direction A metaphor unchanged: white sheet + one handwritten ink stroke + orange pen. Tokens `#0B5563` / `#FFFFFF` /
`#102A43` / `#E65100`. No blind reading test was run by this lane (IC-7 is the board's).

## Idea

A wide portrait sheet with one bold S-flourish (crest → trough → rising tail) in its lower third — where a signature
goes — and a large pen standing steeply (73°) at the right edge of the sheet with its nib **on the stroke's end**: the pen
has just written the line. Compared with the corrected 0c336c0 icon the pen is longer and thicker (152 × 42 px body,
46 px nib, was 155 × 34 / 36) and touches the ink (was a 17.5 px gap), the stroke is one open S-turn of 40 px width
(was four letter-like arches of 34 px), the corner radius is 12 (was 24, the "app tile" cue), and the stroke sits lower.

Why it should read as "signing a document" at 48 px: the nib is in the ink (ink–accent gap 1.0 px, 14.25 × 3.94 px
body at 48 px), the wave is a scribble rather than letters (no arch is dominant: one crest, one trough), the sheet is a
plain portrait page. Expected words: pen / pencil, writing / signing, page / document / paper.

## Geometry (single source: `icon.svg`, written by `../gen.py` `CANDS["cand_a"]`)

- Sheet `rect 121,94 270×325 rx 12` — 35.7 / 36.7 / 8.7 / 8.7 px inside the visible square (L / R / T / B).
- Stroke `path` M + 3 cubic Béziers (centripetal Catmull-Rom through (154,320) (194,272) (238,350) (292,336)),
  `stroke-width 40`, round caps/joins. One S-turn, no closed loop, no letter-like arch.
- Pen: body 152 × 42 px at 73°, nib 46 px, nib sides collinear with the body (one pentagon silhouette; nib base
  8 px inside the body to avoid an anti-aliasing seam), tip (292, 346), tail centre (349.9, 156.7).

## Measured (`measure/measure_cand_a.json`, `../verify.py` → `direction_a_r2/selfcheck.py` with the board scripts)

| Criterion | Value |
|---|---|
| IC-1 shapes | 3 components ≥ 4 px (paper 70,296 / ink 8,993 / accent 7,113 px), 1 per token colour, 0 enclosed bg; same 3 on the rsvg render |
| IC-2 stroke | 3 cubic segments, commands M/C only, width 40 ≥ 32; rendered bbox 178 × 119 px at [134,252]–[311,370] (≥ 160) |
| IC-3 pen | body 152.0 × 42.0 px (≥ 150 / ≥ 32); total length incl. nib 202.6 px |
| IC-4 safe zone | ink max r 139.7 (margin 16.4), accent max r 145.6 (margin 10.8) to r 156.4; 0 px outside; sheet ≥ 8.7 px inside the visible square; circle and rounded masks clip 0 stroke/pen px |
| IC-5 contrast | paper/bg 8.42, ink/paper 14.64, accent/paper 3.79; ink/accent 3.86 where the nib sits in the ink (gap 1.0 px); 0 ink or accent px adjacent to background |
| IC-6 tokens | `#0B5563` `#FFFFFF` `#102A43` `#E65100` `#E65100` — exact |
| IC-8 / PC-2 files | 512² / 48² / 144² RGB, chunks IHDR+IDAT+IEND; `icon.png` = cairosvg render of `icon.svg` (MAD 0.0, max 0); vs rsvg MAD 0.005 = engine tolerance 0.005; foreground bbox [121,94,390,418] identical on all three; `icon_48` / `icon_144` = exact LANCZOS (MAD 0.0, max 0) |
| PC-1 | ink or accent px outside the paper 0; ink | bg 0; accent | bg 0; min distance to the sheet edge ink 14.0 / accent 23.0 px |
| PC-5 | nib width at the body junction 42.0 px = 3.94 px at 48 px (body 14.25 px at 48 px) |
| 48 px inventory | nearest-palette px bg / paper / ink / accent 1549 / 630 / 61 / 64; ink feature 15 × 10 px, pen 7 × 16 px; nib and ink adjacent (pixel map `measure/cand_a/…`, `../verify.py`) |

## Files

`icon.svg` (source) → `icon.png` (cairosvg 2.9.1, 512 RGB) → `icon_48.png`, `icon_144.png` (Pillow LANCZOS);
`preview.png` (512 native, 48 ×8 lanczos / nearest, launcher masks); `measure/` (JSON + evidence sheets).

sha256: `icon.svg` 7c4dc36aba5aab09fa03b07d381de7153416578a77e155b5b02bfcb58a7b64e6 · `icon.png`
a18c300cbf31a7cc2d6e97cb8538a5d6d8f754c41fd6aa9b2e5309f678cc1d09 · `icon_48.png` 058c53c546615054a98f122e6fa8f1c9be4689c1d4e66baa4d990f04e272606f ·
`icon_144.png` 1a36692866c10b7bb3b39cb8ca17dd4e88d79891ca43b4c51485ab33fb028075.

Reproduce: `python3 ../gen.py --only cand_a && python3 ../verify.py`.
