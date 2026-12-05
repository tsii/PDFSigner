# Direction A — final production set: "Compose pose on a dog-eared page" (R3 lane R3-ART2)

Attempt `R3-ART2-a1` · 2026-12-05 UTC · seat: R3 ART2 PRODUCTION (visual implementation, `my/China-GLM5.4`).
Basis: `BOARD_SELECTION.md` §5 (IC-1..8, FG-1..5), `BOARD_SELECTION_R2.md` §5 (PC-1..7), `../icon_candidates/cand_b/concept.md`.
**Decision (orchestrator):** candidate `cand_b` is selected for production. Its second neutral blind reading passed IC-7
("a stylized document/page shape … a dark blue pen nib … signing or annotating a document with a pen"; exec-a7d47ff1,
orchestrator record). This folder now holds cand_b **unchanged** — geometry and topology kept, no redesign.
Replaces the corrected four-arch set of commit 0c336c0 (kept for comparison in `../icon_candidates/previous_0c336c0/`).

## Files
- `gen.py` — ONE geometry source (`GEOMETRY` = `CANDS["cand_b"]` of `../icon_candidates/gen.py`, same values). Writes
  `icon.svg`, renders `icon.png` FROM `icon.svg` with cairosvg, derives `icon_48.png` / `icon_144.png` as exact LANCZOS
  downscales, composes `featureGraphic.png` from `icon.png` and the pinned FG layout (`FEATURE`). Deterministic: a re-run
  gives identical bytes. `icon.svg` / `icon.png` / `icon_48.png` / `icon_144.png` are byte-identical to
  `../icon_candidates/cand_b/` (the four sha256 below).
- `icon.svg` (source of truth), `icon.png` 512×512 RGB, `icon_48.png`, `icon_144.png`.
- `featureGraphic.png` 1024×500 RGB — rebuilt from the final icon (PC-6). `DejaVu_LICENSE_note.txt` — fonts and licence.
- `selfcheck.py` — measurement with the board's functions (`board/measure.py`, `board_r2/measure_r2.py` imported
  unchanged, their `main()` not called): IC-1..8, PC-1/2/3/5, A2-6 on the icon set and FG-1..5 on the banner (board
  functions + exact reproduction of the banner from `icon.png` and `gen.FEATURE`). Results:
  `reports/r3_art2/measure_final.json`, evidence in `reports/r3_art2/final/`. Lane report: `reports/R3_ART2.md`.
- `screenshot_styleframe.png` — NOT regenerated (PC-7, other lane); still the raw e2e capture resized, not a store screenshot.

## Artwork (what it is)
White **dog-eared page** (top-right corner cut 62 px), 250 × 325 px, corner radius 12, x 131–380 / y 94–418, on
`#0B5563`. The cut is a `clip-path` on the sheet `<rect>` (last element of the SVG): the sheet stays ONE shape.
One ink stroke (`#102A43`, width 40): centripetal Catmull–Rom spline through 4 waypoints (210,335) (252,360) (298,304)
(350,340) = 3 tangent-continuous cubic Bézier segments — one open S-turn (trough → crest) that trails right from the
nib. No closed loop, no letter-like arch. Entirely on the paper.
One pen (`#E65100`): body 158 × 44 px, nib 50 px, axis 45° (tail upper right, tip lower left — the "compose" pose
through the page centre), tip (203, 328) = the stroke's start: the pen sits in the ink (ink–accent gap 1.0 px). The nib
sides continue the body sides (one pentagon silhouette). Entirely on the paper; the pen's tail corner (365.6, 196.5)
stays 39.5 px (perpendicular) below the cut edge (56 px vertical gap).

## What changed against 0c336c0 and why
| | 0c336c0 (four-arch scrawl + pencil) | Now (cand_b) |
|---|---|---|
| Blind 48 px reading (IC-7) | "a tiny app tile … the text 'App' … a generic application placeholder" — **fail** | "a stylized document/page shape … a dark blue pen nib … signing or annotating a document with a pen" — **pass** (2nd neutral reading, exec-a7d47ff1) |
| Document cue | plain rounded tile | top-right corner cut (dog-eared page) |
| Stroke | 7 segments, four arches, width 34 | 3 segments, one open S-wave, width 40 |
| Pen | 155 × 34 px, 17.5 px away from the ink | 158 × 44 px, nib in the ink (the largest element at 48 px: 14 × 14 px) |
| Tokens, sheet rect, visible-square inset | `#0B5563` / `#FFFFFF` / `#102A43` / `#E65100`, 131,94 250×325, 8.67 px | unchanged (rx 24 → 12, corner cut 62) |
| Feature graphic | embedded the pass-2 icon (b8b41cf) | rebuilt from the final icon; rule now exactly 301 × 13, headline ink top y = 164 (FG-2/3 literal) |

## Measured (`selfcheck.py`, `reports/r3_art2/measure_final.json`, 2026-12-05)
| Criterion | Value |
|---|---|
| IC-1 shapes | 3 components ≥ 4 px, one per token colour (paper 61,717 / ink 8,341 / accent 7,852 px), 0 enclosed background regions; same 3 on the rsvg render; 377 unique colours (anti-aliased render, no non-token component ≥ 4 px) |
| IC-2 stroke | `M` + 3 cubic Béziers, commands C/M only, no polyline/line; width 40 ≥ 32; rendered stroke bbox 180 × 96 px at [190,284]–[369,379] (≥ 160); one S-turn, no closed loop |
| IC-3 pen | body 158.0 × 44.0 px (≥ 150 / ≥ 32) = 14.81 × 4.12 px at 48; nib tip (203, 328); total length incl. nib 212.6 px |
| IC-4 safe zone | ink max r 145.3 (margin 11.0), accent max r 123.7 (margin 32.7) to r 156.4 — 0 px outside, both ≥ 4 px inside; sheet 45.7 / 46.7 / 8.7 / 8.7 px inside the visible square (rendered 45.67 / 46.67 / 8.67 / 8.67); circle and rounded masks clip 0 stroke or pen px (sheet px clipped 4,114 / 2 of 61,717) |
| IC-5 contrast | paper/bg 8.42 · ink/paper 14.64 · accent/paper 3.79 · ink/accent 3.86 where the nib sits in the ink (gap 1.0 px); ink or accent px outside the paper 0, adjacent to the background 0; minimum distance to the sheet edge (corner cut included): ink 12.0 px, accent 17.0 px |
| IC-6 tokens | `#0B5563` bg · `#FFFFFF` sheet · `#102A43` stroke · `#E65100` body and nib (exact SVG values) |
| IC-7 reading | blind 48 px reading: **pass** (orchestrator's 2nd neutral reading, exec-a7d47ff1 — not measured by this lane) |
| IC-8 / PC-2 files | 512² / 48² / 144² RGB, chunks IHDR + IDAT + IEND; `icon.png` = cairosvg render of `icon.svg` (MAD 0.0, max 0); rsvg render MAD 0.002 = engine tolerance 0.002; foreground bbox [131, 94, 380, 418] identical on PNG / cairosvg / rsvg; `icon_48` / `icon_144` = exact LANCZOS downscales (MAD 0.0, max 0) |
| PC-1 | ink or accent px outside the paper 0; foreign-colour px outside the paper 0; ink \| bg 0; accent \| bg 0; ≥ 11 px inside the safe circle |
| PC-3 | sheet ≥ 8.7 px inside the visible square on all four sides; masks keep stroke and pen unclipped |
| PC-5 | nib width at the body junction 44.0 px = 4.12 px at 48 px |
| 48 px inventory | nearest-palette px bg / paper / ink / accent 1622 / 553 / 58 / 71 (164 blended); pen 14 × 14 px, ink 16 × 8 px, paper 22 × 30 px; nib and ink adjacent (pixel map in the JSON) |
| 144 px inventory | ink 619 px, accent 567 px (one shape each within ±16 tolerance) |
| FG-1 | `featureGraphic.png` 1024 × 500 RGB, chunks IHDR + IDAT + IEND, background `#0B5563` |
| FG-2 layout | icon = `icon.png` at 300 × 300 in (71,101)–(370,400) (max abs diff 0 against the 300 px icon; the board's in-place MAD 7.32 is the 9 rule rows that overlap the tile's plain-background bottom — same as pass 1 and R2); accent rule 301 × 13 px at (70,392), `#FFB300`, 4.69:1, every pixel exact, no rule colour elsewhere; text column from x = 422 (glyph left edges 425 / 429); right margin 88 ≥ 78; margins L/R/T/B 70 / 88 / 155 / 95; other graphics 0 px; full reproduction max abs diff 0 |
| FG-3 typography | DejaVu Sans Bold 82 px (28.8 dp at 360 dp) `#FFFFFF`, ink bbox [429,164,935,243] (ink top y = 164); DejaVu Sans 38 px (13.4 dp) `#DCE6EB` "Fill forms. Sign offline." [425,277,837,313]; DejaVu Sans 34 px (12.0 dp) `#B4C3CD` "No account. No cloud." [425,331,792,356]; proven by pixel-exact re-render from the system font files (fonts-dejavu-core 2.37) |
| FG-4 contrast | after 1080 px downscale (board method): 8.42 / 6.51 / 4.61 — all ≥ 4.5 (native 8.42 / 6.64 / 4.66) |
| FG-5 copy | the three approved lines only |

## Provenance
sha256: `icon.svg` aeb4d7865b7906c41793fe7b6c0cba0e6ac25f454c5d98dd801c6e654bbceca0 ·
`icon.png` 8878b6023e33683b90e70cb9eead59eebf6e5fdd38cfa191ffe316310c184b1e ·
`icon_48.png` 0e31128b7c52053f850527a6188698e5473c732186ec32cad3ca7f511a132887 ·
`icon_144.png` 106553fce186d164be6cadcb33580df0d8f5794c5eda408f898d63a9a17009cb ·
`featureGraphic.png` ae531b6a0eef43208cc067195f93f26c7fdfc9d945a99473713da6bad20cd0bd.
`fastlane/metadata/android/en-US/images/icon.png` and `…/featureGraphic.png` are byte-identical copies of this folder's
files. `icon.svg` is original artwork (geometric primitives written by `gen.py`, BSD-3-Clause with the rest of this folder).
Tools: cairosvg 2.9.1, rsvg-convert 2.54.7, Pillow 12.3.0 (FreeType 2.14.3), numpy 2.4.6, scipy 1.17.1, Python 3.11.2,
fonts-dejavu-core 2.37-6 — nothing installed.

Reproduce: `python3 gen.py && python3 selfcheck.py` (writes `reports/r3_art2/`).

No board acceptance claimed. Open for the board: fresh production pass (IC-1..8, FG-1..5, PC-1..7 at display sizes);
PC-7 store screenshots are another lane's.
