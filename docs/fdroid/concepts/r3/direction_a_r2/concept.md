# Direction A rework — "Signed Sheet + Pen" (R3 iteration 2)

Attempt: `r3-rework-a2` · 2026-12-05 UTC · seat: R3 DESIGN REWORK (Muse 1.3 Spark), iteration 2.
Basis: `BOARD_SELECTION.md` §5 (IC-1..8, FG-1..5, SS concept stage). Direction B dropped.
Folder: `docs/fdroid/concepts/r3/direction_a_r2/` — r3 originals untouched as evidence.

## Files
- `icon.svg` (source of truth), `icon.png` 512×512 RGB, `icon_48.png`, `icon_144.png`
- `featureGraphic.png` 1024×500 RGB · `screenshot_styleframe.png` 864×1920 · `DejaVu_LICENSE_note.txt`

## Artwork (what it is)
White rounded sheet (250×342, rx 24, x 131–381 / y 85–427) on `#0B5563`.
One ink signature stroke (`#102A43`, width 34, bbox width 220): asymmetric SVG path,
4 cubic segments with loop turn + S-turn + upward exit flick — no polyline, no letterform.
One pen (`#E65100`): body 155.2×34 px + nib triangle, diagonal across lower sheet, fully on paper.

## Measured self-check (scripts in `gen.py`, method of `board/measure.py`)
- IC-1: 3 foreground colours, 1 component each (paper 66160 px / ink 14363 / accent 5663); bg `#0B5563`.
- IC-2: path with 4× cubic-Bezier, loop + S-turn; width 34 ≥ 32; bbox 220 ≥ 160.
- IC-3: pen 155.2 ≥ 150 long, 34 ≥ 32 wide (≈14×3 px at 48).
- IC-4: stroke+pen centre-line max r 134, +17 half-width = 151 ≤ 156 safe circle; 0 ink/acc px
  outside visible circle; sheet inside 85–427 with ≥8 px margins (46/46/0… x0=131, x1=381).
- IC-5/6: paper/bg 8.42 · ink/paper 14.64 · accent/paper (`#E65100`) 3.79 · rule/bg (`#FFB300`) 4.69.
- IC-8: icon_48 + icon_144 exact LANCZOS downscales of icon.png (MAD 0.0, max 0).
- FG: icon tile 300×300 at (71,101)–(370,400); rule 301×13 at (70,392) `#FFB300`;
  headline "PDF Signer" DejaVu Bold 82 px white y=164; L2 "Fill forms. Sign offline." 38 px `#DCE6EB`
  (6.64:1); L3 "No account. No cloud." 34 px `#B4C3CD` (4.66:1); text col x=422, right margin ≥78.
- Styleframe: exact LANCZOS 1236×2748 → 864×1920 of custody capture
  `reports/t14fr17/e2e/s3_01_after_done.png` (MAD 0.0); composition only, no edits.
- 48 px reading (author): white page on teal, dark signature curve, orange pen — no M/W, crown,
  chart, match, thermometer, pulse, task cues intended. Blind vision pre-check recommended.

No board acceptance claimed. Next: fresh GLM 5.4 board (author ≠ reviewer) reruns
`board/measure.py` + `compose.py`, judges sheets 01–09 at native sizes.
