# R3 icon fix — A2-1 … A2-6 closed on the artwork (lane R3-ICON-FIX-A1)

- Attempt `R3-ICON-FIX-A1`, start 2026-12-05T09:55:32Z, end 2026-12-05T11:11Z (UTC). Seat: R3 ICON PRODUCTION
  (`my/China-GLM5.4`), worktree `wt/r3prod`, branch `r3-production`, base `main` b8b41cf.
- Scope: icon only — `docs/fdroid/concepts/r3/direction_a_r2/{gen.py, icon.svg, icon.png, icon_48.png, icon_144.png,
  concept.md}` + new `selfcheck.py`, and the store icon `fastlane/metadata/android/en-US/images/icon.png`.
  Not touched: `featureGraphic.png`, `phoneScreenshots/`, product code, `board/`, `board_r2/` (read only).
- **No board acceptance is claimed.** IC-7 (blind 48 px reading, PC-4) was not run by this lane.

## Result

All numeric criteria pass on the new set (`selfcheck.py`: IC-1, IC-2, IC-3, IC-4, IC-5, IC-6, IC-8, PC-1, PC-2, PC-3,
PC-5, A2-6 → 12/12 true; same script on the committed pass-2 set fails exactly the board's findings: IC-4, IC-5,
IC-8, PC-1, PC-2, PC-3, PC-5, A2-6). Open P2 on the artwork: none measured. Open for the board: IC-7.

`icon.png` is now the cairosvg render of `icon.svg` (MAD 0.0, max 0); the sheet sits 8.67 px inside the visible square;
no ink or accent pixel leaves the paper; stroke and pencil keep ≥ 26 px to the safe circle; the nib is 34 px wide at
the body junction (3.19 px at 48 px); the signature is a four-arch scrawl whose leading arch is no longer the tallest
element. Store icon = byte-identical copy of `icon.png`.

## Before → after (same script, `measure_before.json` / `measure_after.json`)

| Metric (512 render unless noted) | Before b8b41cf | After | Board ref. |
|---|---|---|---|
| ink px outside the paper (sheet rect) | 617 | **0** | A2-1: 617 |
| ink px adjacent to background (board definition) | 58 | **0** | A2-1: 58 |
| accent px outside paper / adjacent to background | 0 / 0 | 0 / 0 | — |
| foreign-colour px outside the paper (off the bg↔paper blend line) | 700 | **0** | — |
| sheet margins to visible square, left / right / top / bottom | 45.7 / 46.7 / −0.3 / 0.7 | 45.7 / 46.7 / **8.7 / 8.7** | A2-2: 0 top/bottom |
| stroke or pencil px clipped by circle / rounded mask | 0 / 0 | 0 / 0 | IC-4 |
| sheet px clipped by rounded mask | 830 | **0** (circle: 8,548 → 4,948) | — |
| `icon.png` vs cairosvg render — MAD | 0.911 | **0.000** (max 0) | A2-3 |
| `icon.png` vs rsvg render — MAD | 0.893 | **0.019** (= engine tolerance 0.019) | A2-3 |
| foreground bbox, PNG / cairosvg / rsvg | [131,85,402,427] / [131,85,406,426] / same | [131,94,380,418] × 3, identical | PC-2 |
| `icon_48` / `icon_144` LANCZOS vs `icon.png` — MAD, max | 0.0, 0 | 0.0, 0 | IC-8 |
| ink max r on the SVG render → margin to r 156.4 | 155.6 → 0.8 | **128.5 → 27.9** | A2-6 |
| pencil max r → margin | 127.6 → 28.8 | 130.3 → 26.1 | — |
| nib width at the body junction (at 48 px) | 18.6 (1.74) | **34.0 (3.19)** | A2-5 / PC-5 |
| leading arch ÷ tallest other arch (top-profile notch depth), 512 / 48 px | 1.46 / 1.20 (73 vs 50 px; 6 vs 5 px) | **0.79 / 0.67** (27 vs 34 px; 2 vs 3 px) | A2-4 |
| colour components ≥ 4 px (paper / ink / accent), enclosed bg regions | 1 / 1 / 1, 0 | 1 / 1 / 1, 0 | IC-1 |
| rendered stroke bbox | 259 × 111 | 191 × 98 (≥ 160) | IC-2 |
| cubic Bézier segments / path commands | 4 / M,C | 7 / M,C | IC-2 |
| pencil body length × width | 155.2 × 34.0 | 155.0 × 34.1 | IC-3 |
| paper/bg, ink/paper, accent/paper contrast | 8.42, 14.64, 3.79 | 8.42, 14.64, 3.79 | IC-5/6 |
| 48 px nearest-palette px bg / paper / ink / accent | 1566 / 588 / 99 / 51 | 1612 / 559 / 87 / 46 | — |
| unique colours in `icon.png` | 4 (flat) | 416 (anti-aliased render) | see note 3 |

## Criteria, after (details in `measure_after.json`)

- **IC-1** 3 components ≥ 4 px, one per token colour (paper 61,681 / ink 11,878 / accent 5,724 px); 0 enclosed bg.
- **IC-2** `M` + 7 cubic Béziers, no polyline/line; width 34 ≥ 32; stroke bbox 191 × 98 ≥ 160; asymmetric, three
  S-turns, no closed loop.
- **IC-3** body 155.0 × 34.1 px (14.5 × 3.2 px at 48); nib 36 px long, 34 px at the junction (3.19 px at 48).
- **IC-4** ink r 128.5, pencil r 130.3 (0 px outside the safe circle); sheet 8.67 px inside the visible square on all
  four sides; masks clip 0 stroke/pencil px.
- **IC-5** ink/accent outside the paper 0 px, adjacent to background 0 px; minimum distance to the sheet edge 19.0 px
  (ink) / 40.0 px (accent); ink–accent gap 17.5 px (shapes do not touch; ink/accent would be 3.86:1).
- **IC-6** fills and stroke attribute are exactly the four approved tokens.
- **IC-7** not measured — pending (orchestrator's blind check, PC-4).
- **IC-8 / PC-2** 512²/48²/144² RGB, chunks IHDR+IDAT+IEND; one geometry source (`gen.py` `GEOMETRY` → `icon.svg` →
  cairosvg → Pillow re-encode, pixel-identical to the cairo output; `gen.py` re-run gives identical bytes).
- **PC-1 / A2-6** as above; all stroke and pencil pixels ≥ 19 px inside the sheet, ≥ 26 px inside the safe circle.
- **PC-3** SVG rect margins 45.7 / 46.7 / 8.7 / 8.7; rendered paper bbox [131, 94, 380, 418].
- **PC-5** nib 34.0 px at the junction. Board-script nib figures: polygon base 41.6 px (placed 8 px inside the body),
  tip-to-body-corner 39.8 px.

## Design decision for A2-4 (author's sight check, not a blind test — `candidates_rejected_vs_selected.png`)

- "Lower the arch only" (equal humps) reads as the letter **w/M** at every size — the forbidden IC-7 reading.
- "Add a loop": with a 34 px stroke a loop becomes a **ring** (σ / α / magnifier / "P" with a tail).
- "Underline flourish" as a separate element is a 4th component (IC-1); every connected variant read as a letter or
  digit (L / 2 / ₩).
- "Nib collinear with the stroke end" turns the exit into a **tick** (task cue) after an M.
- Selected: four uneven arches (waypoint heights 56 / 33 / 64 / 36 px) so that no single element is tallest, plus a
  diagonal pencil whose tip points at the scrawl's end. The pencil pose changed from the pass-2 shallow bar to this
  diagonal: it is what reads as a pen at 48 px (12 × 12 px, 3.2 px thick) and carries the "writing" reading.
  Metaphor and tokens are unchanged (IC-1: sheet + one stroke + pen).

## Notes for the board

1. `icon.png` is anti-aliased (416 colours). `measure.py` `colour_components` therefore lists 416 entries; IC-1 has
   to be read as components ≥ 4 px over all colours (= 3), as the script's `min_area` intends.
2. rsvg differs from `icon.png` at 66 corner pixels (max 169) — MAD 0.019, equal to the board's engine tolerance.
3. Two abutting same-colour polygons (body / nib) leave a 67 px lighter seam in cairosvg and rsvg: exact-colour
   components ≥ 4 px = body 5,123 px + nib 533 px → IC-1 would count 4 shapes. The nib polygon's base therefore
   sits 8 px inside the body; measured then: 1 component (5,723 px + a 1 px apex island below the 4 px floor).
4. Under the circle mask the sheet loses its corners (4,948 px); stroke and pencil stay unclipped; under the rounded
   mask nothing is clipped.
5. `featureGraphic.png` still embeds the pass-2 icon (byte-identical to b8b41cf): FG inherits A2-1/A2-3 until PC-6.

## Provenance

- Artifacts: `icon.svg` a39d6719f62eec76097a23580cb01a85e87d34b7f2c1db61fb04152abe07094f · `icon.png`
  95556b27ee101e5f765a2d841da482941c508854a7e2d3e1cff31f883ddfca4c · `icon_48.png`
  3e25cfe9289f454863b948dda2f978cba109b831a65ed5cb696591eb05137e4a · `icon_144.png`
  544ab1a08477faa83192eb380ce2f1fc6a8cbbebb1ab7a06537758cd53a92459 · store icon = `icon.png` hash.
- Before (b8b41cf): `icon.svg` 1e0c16e2…72e4 · `icon.png` 96833df0…04d3 (full hashes in `measure_before.json`).
- Board inputs: `BOARD_SELECTION_R2.md` 0448dcb7e84f302c2af1b5d4492edb5e795f764a4b3bf53925cc0bbf963dc31d ·
  `board_r2/MEASUREMENTS_R2.json` fc3ff23f91129532f597228a54dc7a2564cd2f4c26d3fb93b8b4680851a8fc18 ·
  `board_r2/measure_r2.py` a42d9992… · `board/measure.py` a3479f93… (both imported unchanged; `main()` not called).
- Tools: cairosvg 2.9.1, rsvg-convert 2.54.7, Pillow 12.3.0, numpy 2.4.6, scipy 1.17.1, Python 3.11.2. Nothing installed.
- Evidence (`reports/r3_icon_fix/`, hashes in `SHA256SUMS`): `measure_before.json`, `measure_after.json`,
  `before/` and `after/` × {`sizes_and_masks.png`, `safezone_overlay.png`, `svg_vs_png_cairosvg.png`,
  `svg_vs_png_rsvg.png`, `svg_render_*_512.png`}, `before/icon_A2_b8b41cf.png`,
  `candidates_rejected_vs_selected.png`.

## Reproduce

```
python3 docs/fdroid/concepts/r3/direction_a_r2/gen.py            # icon.svg -> icon.png -> icon_48/144
python3 docs/fdroid/concepts/r3/direction_a_r2/selfcheck.py --label after
python3 reports/r3_icon_fix/make_candidates.py
# before: git show b8b41cf:docs/fdroid/concepts/r3/direction_a_r2/<file> > <dir>/<file>; selfcheck.py --folder <dir> --label before
```

## Not in this lane

PC-4 blind 48 px reading; PC-6 banner rebuild from the new icon; PC-7 store screenshots; merge.
