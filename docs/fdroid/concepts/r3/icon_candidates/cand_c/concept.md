# cand_c — "Mirror compose pose, pen arriving at the signature"

Lane R3-ICON-CANDIDATES (visual implementation, `my/China-GLM5.4`), attempt `R3-ICON-CANDIDATES-a1`, 2026-12-05.
Direction A metaphor unchanged: white sheet + one handwritten ink stroke + orange pen. Tokens `#0B5563` / `#FFFFFF` /
`#102A43` / `#E65100`. No blind reading test was run by this lane (IC-7 is the board's).

## Idea

A wide portrait sheet with a tall single S-flourish (crest → trough → rising tail) across its lower third, and a large
pen lying diagonally from the upper left (55°) whose nib sits on the **end** of the stroke: the signature line arrives
at the nib. Unlike cand_a the pen crosses the page diagonally (the most pen-like pose at 48 px); unlike cand_b the pen is
at the end of the line, not its start, and the pen leans the other way. Pen body 158 × 44 px, nib 50 px; the nib is in
the ink (gap 1.0 px); the pen body passes 12.8 px above the crest of the wave without touching it (measured ink–accent distance there).

Why it should read as "signing a document" at 48 px: diagonal pen with its tip in a thick scribble on a white page.
Expected words: pen / pencil, writing / signing, page / document / paper.

## Geometry (single source: `icon.svg`, written by `../gen.py` `CANDS["cand_c"]`)

- Sheet `rect 121,94 270×325 rx 12` — 35.7 / 36.7 / 8.7 / 8.7 px inside the visible square (L / R / T / B).
- Stroke `path` M + 3 cubic Béziers (centripetal Catmull-Rom through (154,336) (192,294) (240,360) (290,336)),
  `stroke-width 40`, round caps/joins. One S-turn, no closed loop, no letter-like arch.
- Pen: body 158 × 44 px at 125° (tail upper left), nib 50 px, nib sides collinear with the body (nib base 8 px inside
  the body), tip (300, 348), tail centre (180.7, 177.6).

## Measured (`measure/measure_cand_c.json`, `../verify.py` → `direction_a_r2/selfcheck.py` with the board scripts)

| Criterion | Value |
|---|---|
| IC-1 shapes | 3 components ≥ 4 px (paper 69,982 / ink 8,604 / accent 7,773 px), 1 per token colour, 0 enclosed bg; same 3 on the rsvg render |
| IC-2 stroke | 3 cubic segments, commands M/C only, width 40 ≥ 32; rendered bbox 176 × 106 px at [134,274]–[309,379] (≥ 160) |
| IC-3 pen | body 158.0 × 43.9 px (≥ 150 / ≥ 32); total length incl. nib 212.7 px |
| IC-4 safe zone | ink max r 148.9 (margin 7.3), accent max r 112.5 (margin 43.1) to r 156.4; 0 px outside; sheet ≥ 8.7 px inside the visible square; circle and rounded masks clip 0 stroke/pen px |
| IC-5 contrast | paper/bg 8.42, ink/paper 14.64, accent/paper 3.79; ink/accent 3.86 where the nib sits in the ink (gap 1.0 px); 0 ink or accent px adjacent to background |
| IC-6 tokens | `#0B5563` `#FFFFFF` `#102A43` `#E65100` `#E65100` — exact |
| IC-8 / PC-2 files | 512² / 48² / 144² RGB, chunks IHDR+IDAT+IEND; `icon.png` = cairosvg render of `icon.svg` (MAD 0.0, max 0); vs rsvg MAD 0.005 = engine tolerance 0.005; foreground bbox [121,94,390,418] identical on all three; `icon_48` / `icon_144` = exact LANCZOS (MAD 0.0, max 0) |
| PC-1 | ink or accent px outside the paper 0; ink | bg 0; accent | bg 0; min distance to the sheet edge ink 14.0 / accent 43.0 px |
| PC-5 | nib width at the body junction 44.1 px = 4.13 px at 48 px (body 14.81 px at 48 px) |
| 48 px inventory | nearest-palette px bg / paper / ink / accent 1543 / 632 / 58 / 71; ink feature 14 × 9 px, pen 11 × 15 px; nib and ink adjacent (pixel map `measure/cand_c/…`) |

## Files

`icon.svg` (source) → `icon.png` (cairosvg 2.9.1, 512 RGB) → `icon_48.png`, `icon_144.png` (Pillow LANCZOS);
`preview.png` (512 native, 48 ×8 lanczos / nearest, launcher masks); `measure/` (JSON + evidence sheets).

sha256: `icon.svg` a207c19d9d0d6a28297f4bae0b0c103245ab0824f91e1505d7557ed83fa87f47 · `icon.png`
1da78ede09a229465d4faf552ad30ac3cea7a676514b2c244b715ac2453a53c7 · `icon_48.png` c099808449d6f6bc41404c6326551e7144ff626be2767e5771bdb3d3a7bf5aef ·
`icon_144.png` 7eb79c11d9b297fab807357a3fef60c61448465599ad6913c2e5e77e2bad8d0a.

Reproduce: `python3 ../gen.py --only cand_c && python3 ../verify.py`.
