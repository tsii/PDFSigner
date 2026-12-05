# cand_b — "Compose pose on a dog-eared page"

Lane R3-ICON-CANDIDATES (visual implementation, `my/China-GLM5.4`), attempt `R3-ICON-CANDIDATES-a1`, 2026-12-05.
Direction A metaphor unchanged: white sheet + one handwritten ink stroke + orange pen. Tokens `#0B5563` / `#FFFFFF` /
`#102A43` / `#E65100`. No blind reading test was run by this lane (IC-7 is the board's).

## Idea

The sheet is a **dog-eared page** (top-right corner cut 62 px, the document cue of every file icon — a tile has no cut
corner) and the pen is the hero: a 45° pen crossing the centre of the page, tail upper right, nib lower left — the
universal "edit / compose" pose that reads as a pen at every size. The nib sits on the **start** of a single S-wave
(trough → crest) that trails away to the lower right: the pen is drawing the line. Pen body 158 × 44 px (the largest
of the three), nib 50 px; the nib is in the ink (gap 1.0 px).

Why it should read as "signing a document" at 48 px: cut corner → document, diagonal pen → pen, thick wave → a line
being written. Expected words: pen / pencil, writing / signing / drawing, document / file / page.

The corner cut is implemented as a `clip-path` on the sheet `<rect>` (the clip path is the last element of the SVG):
the sheet remains ONE shape, no fourth element is painted, and the board scripts' rect / path / polygon regexes keep
matching (first `<path d=` is the stroke, the two `<polygon>` are body and nib). IC-1 counts it as 3 foreground
components + 0 enclosed background regions, exactly as before.

## Geometry (single source: `icon.svg`, written by `../gen.py` `CANDS["cand_b"]`)

- Sheet `rect 131,94 250×325 rx 12`, `clip-path` pentagon `M 131,94 L 319,94 L 381,156 L 381,419 L 131,419 Z`
  (corner cut 62 px) — 45.7 / 46.7 / 8.7 / 8.7 px inside the visible square (L / R / T / B).
- Stroke `path` M + 3 cubic Béziers (centripetal Catmull-Rom through (210,335) (252,360) (298,304) (350,340)),
  `stroke-width 40`, round caps/joins. One S-turn (trough then crest), no closed loop, no letter-like arch.
- Pen: body 158 × 44 px at 45°, nib 50 px, nib sides collinear with the body (nib base 8 px inside the body),
  tip (203, 328), tail centre (350.1, 180.9). The pen's upper corner stays 58 px below the cut edge.

## Measured (`measure/measure_cand_b.json`, `../verify.py` → `direction_a_r2/selfcheck.py` with the board scripts)

| Criterion | Value |
|---|---|
| IC-1 shapes | 3 components ≥ 4 px (paper 61,551 / ink 8,501 / accent 7,852 px), 1 per token colour, 0 enclosed bg; same 3 on the rsvg render |
| IC-2 stroke | 3 cubic segments, commands M/C only, width 40 ≥ 32; rendered bbox 180 × 96 px at [190,284]–[369,379] (≥ 160) |
| IC-3 pen | body 158.0 × 44.0 px (≥ 150 / ≥ 32); total length incl. nib 212.6 px |
| IC-4 safe zone | ink max r 145.3 (margin 11.0), accent max r 123.7 (margin 32.7) to r 156.4; 0 px outside; sheet ≥ 8.7 px inside the visible square; circle and rounded masks clip 0 stroke/pen px |
| IC-5 contrast | paper/bg 8.42, ink/paper 14.64, accent/paper 3.79; ink/accent 3.86 where the nib sits in the ink (gap 1.0 px); 0 ink or accent px adjacent to background |
| IC-6 tokens | `#0B5563` `#FFFFFF` `#102A43` `#E65100` `#E65100` — exact |
| IC-8 / PC-2 files | 512² / 48² / 144² RGB, chunks IHDR+IDAT+IEND; `icon.png` = cairosvg render of `icon.svg` (MAD 0.0, max 0); vs rsvg MAD 0.002 = engine tolerance 0.002; foreground bbox [131,94,380,418] identical on all three; `icon_48` / `icon_144` = exact LANCZOS (MAD 0.0, max 0) |
| PC-1 | ink or accent px outside the paper 0; ink | bg 0; accent | bg 0; min distance to the sheet edge ink 12.0 / accent 17.0 px |
| PC-5 | nib width at the body junction 44.0 px = 4.12 px at 48 px (body 14.81 px at 48 px) |
| 48 px inventory | nearest-palette px bg / paper / ink / accent 1622 / 553 / 58 / 71; pen feature 14 × 14 px, ink 16 × 8 px; nib and ink adjacent (pixel map `measure/cand_b/…`) |

## Files

`icon.svg` (source) → `icon.png` (cairosvg 2.9.1, 512 RGB) → `icon_48.png`, `icon_144.png` (Pillow LANCZOS);
`preview.png` (512 native, 48 ×8 lanczos / nearest, launcher masks); `measure/` (JSON + evidence sheets).

sha256: `icon.svg` aeb4d7865b7906c41793fe7b6c0cba0e6ac25f454c5d98dd801c6e654bbceca0 · `icon.png`
8878b6023e33683b90e70cb9eead59eebf6e5fdd38cfa191ffe316310c184b1e · `icon_48.png` 0e31128b7c52053f850527a6188698e5473c732186ec32cad3ca7f511a132887 ·
`icon_144.png` 106553fce186d164be6cadcb33580df0d8f5794c5eda408f898d63a9a17009cb.

Reproduce: `python3 ../gen.py --only cand_b && python3 ../verify.py`.
