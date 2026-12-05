# R3 production acceptance board — icon + feature graphic (ART2, production pass)

Board: R3 PRODUCTION ACCEPTANCE BOARD, retry — fresh `my/China-GLM5.4` instance (author ≠ reviewer, UI/UX acceptance authority).
Attempt `r3-art2-board-20261205T130355Z`, start 2026-12-05T13:03:55Z, end 2026-12-05T13:10:22Z (UTC). Worktree `wt/r3prod`,
branch `r3-production`, commit under review `5f5536f` (lane `R3-ART2-a1`). The previous board attempt aborted without output.
Scope: **icon set + feature graphic only.** Screenshots (PC-7) are deferred until after the security emulator wave and are not judged here.
Read-only on everything except this report and `docs/fdroid/concepts/r3/board_art2/`. No Gradle, no fastlane, product or git writes beyond this report.
Sight check of this instance: `icon_48.png`, `icon_144.png`, `icon.png`, `featureGraphic.png` and the four board sheets were displayed and are described from sight.

## 1. Verdict

**PASS_WITH_CHANGES — production acceptance for the icon + feature graphic scope at commit `5f5536f`. Zero open P0 / P1 / P2.**

- IC-1..8, FG-1..5 and PC-1..6 are met by the delivered files; the store copies in `fastlane/metadata/android/en-US/images/` are byte-identical.
- Three P3 findings remain (§4): one artwork polish nit that is invisible at every display size, one evidence-provenance note, one recommendation. None blocks; none is to trigger a re-render on its own (a re-render would re-open PC-4).
- **This is not the final R3 series acceptance.** PC-7 (4–5 store screenshots) is outstanding and needs its own board pass.
- Loop accounting: no open P0/P1 → this is a passed review; it does not count toward the 2-loop ledger.

## 2. Inputs and method

Read: `BOARD_SELECTION.md` §5, `BOARD_SELECTION_R2.md` §5–§6, `direction_a_r2/concept.md`, `reports/R3_ART2.md`,
`reports/r3_art2/measure_final.json`, `reports/R3_ICON_BLIND_TESTS.md` (main checkout), `direction_a_r2/icon.svg`.
Measurements are taken from `measure_final.json` as delivered; the board scripts were **not** re-run.
Independent spot checks by the board (one-off, `board_art2/make_sheets.py` and inline one-liners, Pillow/numpy/scipy):
LANCZOS MAD 0.0 / max 0 for `icon_48` and `icon_144`; ink and accent pixels adjacent to the background 0; ink max r 145.3,
accent max r 123.7; ±16 colour components 1 each; banner icon tile = `icon.png` @ 300 px with max abs diff 0 above the rule rows;
rule bbox (70,392)–(370,404), 3,913 px; `cmp` of the store copies; `git show` hashes at `f2684c4` and `5f5536f`.

| Sheet (`board_art2/`) | Content |
|---|---|
| `01_icon48_x8_nearest_icon144.png` | 48 px icon ×8 nearest on light and dark list backgrounds; 144 px native and ×2 |
| `02_feature_at_360_and_720px.png` | feature graphic at 360 px (1x, 360 dp view) and 720 px (2x) |
| `03_icon_masks_48_96_144.png` | 48/96/144 px as-is, circle mask, rounded-square mask (illustrative) |
| `04_pen_ink_junction_x3_nearest.png` | crop [170,240]–[390,400] of the 512 render, ×3 nearest |

Hashes: `board_art2/SHA256SUMS`. Log: `board_art2/BOARD_LOG.md`.

## 3. Judgement matrix

| Criterion | Result | Evidence |
|---|---|---|
| IC-1 shapes ≤ 3 | **pass** | 3 components ≥ 4 px, one per token (paper 61,717 / ink 8,341 / accent 7,852 px), 0 enclosed background regions; board ±16 check: 1 component each |
| IC-2 stroke | **pass** | `icon.svg` `<path>` = `M` + 3 cubic Béziers, no `polyline`/`line`; width 40 ≥ 32; rendered bbox [190,284]–[369,379] = 180 × 96 px; one open S-turn, no arch (leading-arch prominence 1 px at 48, ratio 0.2) |
| IC-3 pen | **pass** | body 158.0 × 44.0 px (14.81 × 4.12 px at 48); total length 212.6 px; visible nib 50 px, 4.12 px wide at the junction at 48 px |
| IC-4 safe zone | **pass** | ink max r 145.3 (margin 11.0 px), accent max r 123.7 (margin 32.7 px) to r 156.4; 0 px outside; sheet 45.67 / 46.67 / 8.67 / 8.67 px inside the visible square; circle and rounded masks clip 0 stroke or pen px (sheet 03: reads as a signed page in every mask) |
| IC-5 contrast | **pass** | paper/bg 8.42 · ink/paper 14.64 · accent/paper 3.79 · ink/accent 3.86; ink and accent px outside or adjacent to the background: 0 (board check 0 / 0) — pass-1 A-4 and R2 A2-1 are closed |
| IC-6 tokens | **pass** | `#0B5563` / `#FFFFFF` / `#102A43` / `#E65100` exact in the SVG; `#FFB300` only as the banner rule |
| IC-7 reading | **pass** | board's own reading of the 48 px icon (native and ×8): "a page with a folded corner, an orange pen with its tip in a dark wavy signature line" — pen ✓, sign ✓, document ✓; none of match / thermometer / stick+ball / letter M/W / pulse / crown / mountain / chart / task. Neutral blind reading exec-a7d47ff1: "a stylized document/page shape … a pen nib crossing diagonally … signing or annotating a document with a pen" — same result. The blind-tested file is the delivered file: `cand_b/icon_48.png` @ `f2684c4` = `direction_a_r2/icon_48.png` @ `5f5536f` = sha256 `0e31128b…` |
| IC-8 files | **pass with P3** | 512² / 48² / 144² RGB, chunks IHDR + IDAT + IEND, no text chunks; `icon.png` is the cairosvg render of `icon.svg` (MAD 0.0, max 0; rsvg MAD 0.002 = engine tolerance); foreground bbox [131,94,380,418] identical on PNG / cairosvg / rsvg; LANCZOS MAD 0.0 (board check 0.0 / 0); `concept.md` numbers equal the re-measured values — P3-1 wording |
| FG-1 file | **pass** | 1024 × 500 RGB, bg `#0B5563` (corner px 11,85,99) |
| FG-2 layout | **pass** | icon square (71,101)–(370,400) exact (max abs diff 0 above the rule rows); rule 301 × 13 at (70,392)–(370,404), `#FFB300`, 4.69:1, no rule colour elsewhere; text column x = 422 (glyph left edges 425 / 429), right margin 88 ≥ 78; other graphics 0 px; no nested cards |
| FG-3 typography | **pass** | DejaVu Sans Bold 82 px `#FFFFFF`, ink top y = 164; 38 px `#DCE6EB` "Fill forms. Sign offline."; 34 px `#B4C3CD` "No account. No cloud." = 12.0 dp at 360 dp; `DejaVu_LICENSE_note.txt` present; legible at 360 px width (sheet 02) |
| FG-4 contrast | **pass** | after 1080 px downscale 8.42 / 6.51 / 4.61 — all ≥ 4.5 |
| FG-5 copy | **pass** | the three approved lines only, pixel-exact |
| PC-1 | **pass** | ink or accent px outside the paper 0; adjacent to background 0; ≥ 11 px inside the safe circle |
| PC-2 | **pass** | one geometry source (`gen.py` → SVG → cairosvg → LANCZOS); MAD 0.0; identical bbox; `concept.md` = measured values (P3-1 wording aside) |
| PC-3 | **pass** | sheet ≥ 8.67 px inside the visible square on all four sides; masks keep stroke and pen unclipped |
| PC-4 | **pass** | blind 48 px reading after the last stroke change: exec-a7d47ff1, on the delivered bytes (hash-tied, above) |
| PC-5 | **pass** | nib 4.12 px wide at the body junction at 48 px (≥ 3 px) |
| PC-6 | **pass** | banner rebuilt from the final icon; layout, copy and colours as pinned |
| PC-7 | **deferred** | not in this scope; must not be read as accepted |
| 48 px legibility | **pass** | nearest-palette px bg / paper / ink / accent 1622 / 553 / 58 / 71; pen bbox 14 × 14, ink 16 × 8, paper 22 × 30 px — every shape meant to be recognised is well above 3 px |
| Store copies | **pass** | `cmp` clean: `fastlane/…/images/icon.png` = `direction_a_r2/icon.png` (`8878b602…`), `…/featureGraphic.png` = `direction_a_r2/featureGraphic.png` (`ae531b6a…`); both equal the `5f5536f` blobs |
| R3 compliance | **pass** | `icon.svg` contains primitives only (2 `rect`, 1 `path`, 2 `polygon`, 1 `clipPath`): no F-Droid or third-party name, logo, seal or NC/ND marking; banner text is the working title plus the two approved lines; "No cloud" / "Sign offline" / "No account" are supported by `app/src/main/AndroidManifest.xml` (no `<uses-permission>` at all — no network); "Fill forms" by AcroForm support in `app/src/main/java/de/ii/pdfsigner/ui/app/PdfSignerApp.kt` and the pass-1 finding "copy matches shipped features"; project licence BSD 3-Clause (not NC/ND); artwork original; DejaVu licence note filed; all text English |

## 4. Findings (all P3 — none blocking)

- **P3-1 (IC-8 wording, artwork polish) — the pen is not a single pentagon; the nib has 3.5 px shoulders.** `icon.svg` nib
  polygon base (262.1,305)–(226,268.9) is 51.1 px wide against a 44.0 px body; both base corners lie 3.5 px outside the body
  sides, 8.1 px behind the body end line. The silhouette therefore shows a small barb on each side of the nib/body junction
  (visible from ×3 zoom only, sheet 04; invisible at 48, 144 and 300 px). `concept.md` ("The nib sides continue the body sides
  (one pentagon silhouette)") is not exact. Optional: either document the shoulder as intentional or set the nib base to 44 px
  the next time the artwork is changed for another reason. **Do not re-render for this alone** — any new bytes need a PC-4 re-read.
- **P3-2 (IC-7 evidence provenance, process) — blind readings were taken by a design-only seat.** `R3_ICON_BLIND_TESTS.md`
  records the readers as fresh `openrouter/meta/muse-spark-1.3` instances. Under the model mapping, vision input is
  `my/my-qwen38-flash-next`, and Muse is "never acceptance, review or validation". This board treats exec-a7d47ff1 as technical
  input only; the IC-7 verdict rests on the board's own sight reading, which agrees. Future PC-4 pre-checks should use the mapped
  vision seat.
- **P3-3 (IC-7 / PC-4, recommendation) — the reading is carried by the composition.** The stroke alone is a generic smooth wave;
  "sign" comes from the pen tip sitting in the ink on a dog-eared page. PC-4 re-reads are binding after a change to the stroke;
  the board recommends extending that to any change of the pen or the page silhouette.

Accepted without finding (unchanged from passes 1–2): the icon tile is invisible against the banner (same teal); the rule
overlaps the bottom 9 plain-background rows of the tile (glyph ends at y = 347, by the FG-2 pin); line 3 sits at the 12.0 dp
floor with 4.61:1 after downscale — passing, with no headroom.

## 5. What this acceptance covers

- `docs/fdroid/concepts/r3/direction_a_r2/{icon.svg,icon.png,icon_48.png,icon_144.png,featureGraphic.png}` and
  `fastlane/metadata/android/en-US/images/{icon.png,featureGraphic.png}` at commit `5f5536f`, by the hashes in §3.
- Any change to these bytes voids this acceptance for the changed file and requires a new board pass (icon: with a PC-4 re-read).
- The R3 series is accepted only when PC-7 screenshots have passed a board pass against SS-1..5 and PC-7.

## 6. Log

- `board_art2/BOARD_LOG.md` — start and end lines with attempt ID and UTC. Evidence hashes: `board_art2/SHA256SUMS`.
