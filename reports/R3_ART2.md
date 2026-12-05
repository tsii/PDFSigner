# R3 ART2 — final store icon (cand_b) and rebuilt feature graphic (lane R3-ART2-a1)

- Attempt `R3-ART2-a1`, start 2026-12-05T12:06:29Z, end 2026-12-05T12:38:29Z (UTC). Seat: R3 ART2 PRODUCTION,
  visual implementation (`my/China-GLM5.4`), worktree `wt/r3prod`, branch `r3-production`, base `f2684c4`.
- Scope written: `docs/fdroid/concepts/r3/direction_a_r2/` (icon set, banner, `gen.py`, `selfcheck.py`, `concept.md`,
  DejaVu note), `docs/fdroid/concepts/r3/icon_candidates/previous_0c336c0/` (copy of the superseded set),
  `fastlane/metadata/android/en-US/images/{icon.png,featureGraphic.png}`, `reports/r3_art2/`, this report.
  **Not touched:** product code, `fastlane/.../phoneScreenshots/` (4 files, hashes unchanged), `board/`, `board_r2/`,
  `screenshot_styleframe.png` (PC-7, other lane), `icon_candidates/cand_*`. No merge.
- **Decision (orchestrator):** `cand_b` is selected for production. Its second neutral blind reading passed IC-7 —
  "a stylized document/page shape ... a dark blue pen nib ... signing or annotating a document with a pen"
  (exec-a7d47ff1; orchestrator record, quoted as handed to this lane — IC-7 was not run by this lane). Geometry and
  topology kept unchanged; no redesign.

## Result

- **Icon:** `direction_a_r2/{icon.svg,icon.png,icon_48.png,icon_144.png}` are **byte-identical** to
  `icon_candidates/cand_b/` (sha256 below) and are reproduced from `direction_a_r2/gen.py` (`GEOMETRY` = cand_b, one
  geometry source → SVG → cairosvg → LANCZOS). Re-run gives identical bytes.
- **Feature graphic:** rebuilt from the final icon with the pinned FG-1..5 layout; `featureGraphic.png` sha256
  `ae531b6a…`. Icon square (71,101)–(370,400) exact (max abs diff 0), rule 301 × 13 at (70,392) exact, text column
  x = 422, right margin 88, contrasts after 1080 px downscale 8.42 / 6.51 / 4.61, full reproduction max abs diff 0.
- **Store files:** `fastlane/metadata/android/en-US/images/icon.png` = `icon.png`, `…/featureGraphic.png` =
  `featureGraphic.png` (byte-identical, `cmp` clean).
- **Self-check:** `selfcheck.py` → 17/17 criteria true (IC-1, IC-2, IC-3, IC-4, IC-5, IC-6, IC-8, PC-1, PC-2, PC-3,
  PC-5, A2-6, FG-1, FG-2, FG-3, FG-4, FG-5); exit 0. **No board acceptance is claimed.**

## Task 1 — cand_b promoted to `direction_a_r2` (final icon)

- `gen.py` rewritten: `GEOMETRY` holds cand_b's coordinates (sheet 131,94 250×325 rx 12 with `corner_cut` 62 as a
  clip-path; stroke = centripetal Catmull–Rom through (210,335) (252,360) (298,304) (350,340), width 40; pen tip
  (203,328), 45°, body 158 × 44, nib 50, overlap 8). Output SVG/PNG are byte-identical to `cand_b/` (`cmp`), so the
  blind-tested artwork is exactly what is in production. `--icon-only` skips the banner; `--styleframe` keeps the
  legacy PC-7 code untouched (not run).
- `icon.png` = cairosvg render of `icon.svg` (MAD 0.0, max 0); rsvg MAD 0.002 = engine tolerance; `icon_48` /
  `icon_144` = exact LANCZOS downscales (MAD 0.0, max 0); 512²/48²/144² RGB, chunks IHDR+IDAT+IEND.
- `selfcheck.py` refreshed: PC-1 paper mask now honours the clip-path (corner cut included in "outside the paper" and
  in the distance to the sheet edge — values unchanged: ink 12.0 / accent 17.0 px); IC-1 additionally counted on the
  rsvg render (3); FG-1..5 checks added; default output `reports/r3_art2/`.
- `concept.md` rewritten with the measured values (table below); `DejaVu_LICENSE_note.txt` refreshed.
- Previous corrected set (0c336c0) preserved only in `icon_candidates/previous_0c336c0/` (+ README with hashes); it is
  also in git history (`git show 0c336c0:docs/fdroid/concepts/r3/direction_a_r2/icon.png`).

## Task 2 — feature graphic rebuilt from the final icon

`gen.py` `compose_feature_graphic()` (bg `#0B5563` → `icon.png` at 300 × 300 in (71,101)–(370,400) → rule
`#FFB300` box [70,392,370,404] → three DejaVu lines at x = 422). Verified with the board's `analyse_feature`, the
pass-2 1080 px contrast method, and an exact reproduction of the banner from `icon.png` + the declared layout
(`gen.FEATURE`): max abs diff 0 over the whole 1024 × 500 canvas; other graphics 0 px.

| FG | Measured |
|---|---|
| FG-1 | 1024 × 500 RGB, chunks IHDR+IDAT+IEND, bg `#0B5563` |
| FG-2 | icon square [71,101,370,400] exact (max abs diff 0 vs the 300 px icon; board in-place MAD 7.32 = the 9 rule rows over the tile's plain background — identical to the pass-1 and R2 banners); icon glyph bbox [146,155,295,347] (150 × 193 px, 38.6 % of height); rule bbox [70,392,370,404] = 301 × 13, `#FFB300`, 4.69:1, 3,913 px all exact, 0 rule-colour px elsewhere; text column from x = 422 (glyph left edges 425 / 425 / 429); right margin 88 ≥ 78; content margins L/R/T/B 70 / 88 / 155 / 95 |
| FG-3 | DejaVu Sans Bold 82 px (28.8 dp at 360 dp) `#FFFFFF` "PDF Signer", ink bbox [429,164,935,243] — ink top y = 164; DejaVu Sans 38 px (13.4 dp) `#DCE6EB` "Fill forms. Sign offline." [425,277,837,313]; DejaVu Sans 34 px (12.0 dp) `#B4C3CD` "No account. No cloud." [425,331,792,356]; proven by pixel-exact re-render from `/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf` (sha256 0d977336…) and `DejaVuSans.ttf` (abdc775b…), fonts-dejavu-core 2.37-6, Pillow 12.3.0 / FreeType 2.14.3; licence in `DejaVu_LICENSE_note.txt` (Bitstream Vera licence: notice with copies, no reserved names for modified fonts, no sale of a typeface alone; no font files redistributed) |
| FG-4 | after 1080 px downscale (board method): 8.42 / 6.51 / 4.61 — all ≥ 4.5 (native 8.42 / 6.64 / 4.66) |
| FG-5 | the three approved lines only (pixel-exact match) |

Deliberate alignment with the pin's literal wording (previous banners differed): the rule is drawn as an inclusive box
ending at (370,404), so the measured rule is 301 × 13 (the earlier Pillow box [70,392,371,405] measured 302 × 14);
the headline uses anchor `lt`, so its ink top is at y = 164 (the R2 banner drawn at y = 164 with the ascender anchor
had its ink top at 179). Lines 2–3 keep the R2 positions (ink top 277 / 331). Only the embedded icon, the rule box
and the headline anchor changed against the R2 banner.

## Task 3 — store files

| Store file | sha256 | Same as |
|---|---|---|
| `fastlane/metadata/android/en-US/images/icon.png` | `8878b6023e33683b90e70cb9eead59eebf6e5fdd38cfa191ffe316310c184b1e` | `direction_a_r2/icon.png` (= `cand_b/icon.png`) |
| `fastlane/metadata/android/en-US/images/featureGraphic.png` | `ae531b6a0eef43208cc067195f93f26c7fdfc9d945a99473713da6bad20cd0bd` | `direction_a_r2/featureGraphic.png` |

Before: `icon.png` 95556b27… (0c336c0 set), `featureGraphic.png` 91f42b70… (older banner). `phoneScreenshots/1..4.png`
untouched (74cafac3…, 0518de50…, 4df03d3b…, d7299c1a…).

## Measured IC / PC on the final icon (`reports/r3_art2/measure_final.json`, board functions)

- **IC-1** 3 components ≥ 4 px, one per token (paper 61,717 / ink 8,341 / accent 7,852 px), 0 enclosed bg; 3 also on the
  rsvg render; 377 unique colours, no non-token component ≥ 4 px.
- **IC-2** `M` + 3 cubic Béziers (C/M only, no polyline/line); width 40 ≥ 32; stroke bbox 180 × 96 px at
  [190,284]–[369,379] ≥ 160; one open S-turn, no closed loop, no letter-like arch.
- **IC-3** pen body 158.0 × 44.0 px (14.81 × 4.12 px at 48); total length incl. nib 212.6 px.
- **IC-4 / A2-6** ink max r 145.3 (margin 11.0), accent max r 123.7 (margin 32.7) to r 156.4; 0 px outside; sheet
  8.7 px inside the visible square top/bottom, 45.7 / 46.7 left/right; circle and rounded masks clip 0 stroke/pen px.
- **IC-5** paper/bg 8.42 · ink/paper 14.64 · accent/paper 3.79 · ink/accent 3.86 (nib in the ink, gap 1.0 px).
- **IC-6** `#0B5563` / `#FFFFFF` / `#102A43` / `#E65100` exact. **IC-7** pass (orchestrator's blind record, exec-a7d47ff1).
- **IC-8 / PC-2** as in Task 1; foreground bbox [131,94,380,418] identical on PNG / cairosvg / rsvg.
- **PC-1** ink or accent px outside the paper 0; foreign-colour px outside the paper 0; ink|bg 0; accent|bg 0.
- **PC-3** sheet ≥ 8 px inside the visible square; masks keep stroke and pen unclipped.
- **PC-5** nib width at the body junction 44.0 px (4.12 px at 48).
- 48 px: nearest-palette px bg / paper / ink / accent 1622 / 553 / 58 / 71; pen 14 × 14 px, ink 16 × 8 px.
  144 px: ink 619 px, accent 567 px.

## Source hashes (sha256)

| File | sha256 |
|---|---|
| `direction_a_r2/icon.svg` | aeb4d7865b7906c41793fe7b6c0cba0e6ac25f454c5d98dd801c6e654bbceca0 |
| `direction_a_r2/icon.png` | 8878b6023e33683b90e70cb9eead59eebf6e5fdd38cfa191ffe316310c184b1e |
| `direction_a_r2/icon_48.png` | 0e31128b7c52053f850527a6188698e5473c732186ec32cad3ca7f511a132887 |
| `direction_a_r2/icon_144.png` | 106553fce186d164be6cadcb33580df0d8f5794c5eda408f898d63a9a17009cb |
| `direction_a_r2/featureGraphic.png` | ae531b6a0eef43208cc067195f93f26c7fdfc9d945a99473713da6bad20cd0bd |
| `direction_a_r2/gen.py` | 90990adc88c50e868943d33b98999b030ed6535bf838ab5f224a9412d27cc561 |
| `direction_a_r2/selfcheck.py` | 51a597af52c9bee8557591198c71ecdddb840c9929a574254bad318e4307bb5d |
| `direction_a_r2/concept.md` | 926f18c9800fd3d21003cedc633c37d328e3150072189a7ec40279acbc71f042 |
| `direction_a_r2/DejaVu_LICENSE_note.txt` | 07b125531dbb9a5c66906ef7e587a871d9532ba9007754012221247b3be1a706 |
| `icon_candidates/cand_b/icon.svg` → `.png` → 48 → 144 | same four hashes as the `direction_a_r2` icon files (byte-identical) |
| `icon_candidates/previous_0c336c0/{icon.svg,icon.png,icon_48.png,icon_144.png}` | a39d6719…, 95556b27…, 3e25cfe9…, 544ab1a0… (= commit 0c336c0) |

Evidence and sums: `reports/r3_art2/SHA256SUMS`. Tools: cairosvg 2.9.1, rsvg-convert 2.54.7, Pillow 12.3.0, numpy 2.4.6,
scipy 1.17.1, Python 3.11.2, fonts-dejavu-core 2.37-6 — nothing installed.

## Reproduce

```
cd docs/fdroid/concepts/r3/direction_a_r2
python3 gen.py            # icon.svg -> icon.png (cairosvg) -> icon_48/144 (LANCZOS) -> featureGraphic.png
python3 selfcheck.py      # IC-1..8, PC-1/2/3/5, A2-6, FG-1..5 -> reports/r3_art2/measure_final.json (+ evidence)
cmp icon.png ../../../../../fastlane/metadata/android/en-US/images/icon.png
cmp featureGraphic.png ../../../../../fastlane/metadata/android/en-US/images/featureGraphic.png
python3 ../../../../../reports/r3_art2/make_evidence.py      # previous vs final sheets (run from the repo root or any cwd)
```

## Notes for the board

1. `icon_candidates/gen.py` defaults `--previous` to `direction_a_r2/`, which now holds the promoted cand_b; render the
   comparison row with `python3 gen.py --previous previous_0c336c0` (nothing in `icon_candidates/` was changed except the
   new `previous_0c336c0/` folder).
2. `icon_candidates/cand_b/concept.md` lists paper / ink pixel counts 61,551 / 8,501; its own `measure_cand_b.json`
   and this lane's JSON (same bytes) give 61,717 / 8,341 — the JSON values are used here.
3. At 48 px the nearest-palette map shows a 3-px paper speck between the nib and the stroke start (blended junction of
   two touching shapes); informational — IC-1 is counted on the 512 render, and this is the pixel set that passed the
   blind reading.
4. Open for the board: fresh production pass (IC-1..8, FG-1..5, PC-1..7 at display sizes, author ≠ reviewer). PC-7
   store screenshots are not part of this lane.
