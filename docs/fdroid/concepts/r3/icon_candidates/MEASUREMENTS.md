# R3 icon candidates — measurements (lane R3-ICON-CANDIDATES)

Method: `direction_a_r2/selfcheck.py` (imports `board/measure.py` + `board_r2/measure_r2.py` unchanged) per candidate,
output `cand_*/measure/measure_<cand>.json`; IC-1 additionally repeated on the rsvg render (`verify.py`).
IC-7 (blind 48 px reading) is NOT measured here — pending with the board. Full numbers: the JSON files.

| | cand_a | cand_b | cand_c |
|---|---|---|---|
| All numeric criteria | **PASS** | **PASS** | **PASS** |
| Sheet rect x,y,w,h / corner cut | 121,94,270,325 / none | 131,94,250,325 / 62 | 121,94,270,325 / none |
| Sheet margins to visible square L/R/T/B (px) | 35.7/36.7/8.7/8.7 | 45.7/46.7/8.7/8.7 | 35.7/36.7/8.7/8.7 |
| IC-1 components ≥ 4 px (cairo / rsvg), token comps, enclosed bg | 3 / 3, 1/1/1, 0 | 3 / 3, 1/1/1, 0 | 3 / 3, 1/1/1, 0 |
| IC-2 cubic segments, commands, stroke width | 3, C,M, 40 | 3, C,M, 40 | 3, C,M, 40 |
| IC-2 rendered stroke bbox w × h | 178 × 119 | 180 × 96 | 176 × 106 |
| IC-3 pen body L × W, total length incl. nib | 152.0 × 42.0, 202.6 | 158.0 × 44.0, 212.6 | 158.0 × 43.9, 212.7 |
| IC-4 / PC-1 max r ink / accent → margin to r 156.4 | 139.7 / 145.6 → 16.4 / 10.8 | 145.3 / 123.7 → 11.0 / 32.7 | 148.9 / 112.5 → 7.3 / 43.1 |
| PC-1 ink/accent off paper, ink|bg adj, accent|bg adj | 0, 0, 0 | 0, 0, 0 | 0, 0, 0 |
| Min distance to sheet edge ink / accent (px) | 14.0 / 23.0 | 12.0 / 17.0 | 14.0 / 43.0 |
| IC-5 paper/bg, ink/paper, accent/paper; ink–accent gap px (ink/accent 3.86:1) | 8.42, 14.64, 3.79; 1.0 | 8.42, 14.64, 3.79; 1.0 | 8.42, 14.64, 3.79; 1.0 |
| IC-6 tokens | exact | exact | exact |
| PC-2 MAD icon.png vs cairosvg / rsvg (engine tol.), fg bbox identical | 0.0 / 0.005 (0.005), yes | 0.0 / 0.002 (0.002), yes | 0.0 / 0.005 (0.005), yes |
| IC-8 LANCZOS MAD/max 48 / 144; chunks | 0.0/0, 0.0/0; IHDR,IDAT,IEND | 0.0/0, 0.0/0; IHDR,IDAT,IEND | 0.0/0, 0.0/0; IHDR,IDAT,IEND |
| PC-3 stroke/pen px clipped by circle / rounded mask | 0 / 0 | 0 / 0 | 0 / 0 |
| PC-5 nib width at body junction (px at 48) | 42.0 (3.94) | 44.0 (4.12) | 44.1 (4.13) |
| 48 px nearest-palette px bg / paper / ink / accent | 1549/630/61/64 | 1622/553/58/71 | 1543/632/58/71 |
| 48 px features w×h (px): ink, accent | ink 15×10 (60); accent 7×16 (50) | accent 14×14 (58); ink 16×8 (56) | ink 14×9 (56); accent 11×15 (56) |
| icon.svg / icon.png sha256 (12) | 7c4dc36aba5a / a18c300cbf31 | aeb4d7865b79 / 8878b6023e33 | a207c19d9d0d / 1da78ede09a2 |
