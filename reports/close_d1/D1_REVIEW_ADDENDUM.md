# D1 review addendum — P2-1 (two-sided seams) and P2-2 (page origins)

- **Attempt:** `D1-SEAM-FIX-20261205T190838Z`
- **Scope:** addendum to `D1_CLASSIFICATION.md` and `REVIEW_D1_CLASSIFICATION.md`. The
  classification itself is **unchanged**: `production-visible-fix-owed`, P3. This file closes the
  two presentation gaps (P2-1, P2-2) and records the fix-lane mechanism experiments.
- **Inputs:** the same preserved, quiescent real-bitmap captures; no new capture and no emulator.

## P2-1 — the artefact is two-dimensional; acceptance is two-sided

The seam is a grid, not only a horizontal line. Applying the classification's equal-neighbour
definition along columns (at fixed `x`, compare `x-1` / `x+1` over the page rows) to the same
preserved PNGs gives:

| Frame | Row abutments (`equal & >10`) | Max non-abutment row | Column abutments (`equal & >10`) | Max non-pitch column |
|---|---|---|---|---|
| fw4 p1 | 781 = **81**, 1298 = **62** | 3 | 517 = **19**, 1034 = **17** | 7 (col 852) |
| multipage p2 | 828 = **99** | 3 | 531 = **6** | 3 (col 734) |

Column scan ranges: fw4 `y=264..1860`, multipage `y=296..2044`, both `x=2..1233`.
These are the review's independently recomputed values, reproduced here from the preserved PNGs
(the pitch columns are the top two / top one columns of the full ranking). The classification
wording "horizontal tile-destination abutments" must therefore be read as **tile-destination
abutments in both axes**. The §6 acceptance criteria are two-sided: rows 781/1298/828 **and**
columns 517/1034/531 must return to the natural distribution (non-abutment maximum 3), with no
replacement peak in either the all-row or the all-column scan.

## P2-2 — page-origin derivation (border band + fit scale)

The tile-destination maths uses `PageLayout.docRect(page).y` mapped through
`SurfaceTransform.screen = (doc − scroll) × scale`, plus the view's window offset — **not** the
first fully white interior row. The screenshot origins are derived from the page border/shadow
band:

- **fw4 p1:** rows through 263 are surface background `(254,247,255)`; row 264 is the
  `#CAC4D0` page outline, row 265 its anti-aliased blend, row 266 the first white page row. The
  view is clipped at its own top (DR-10), so the page edge / `docRect` top is **264**; the white
  interior starts ~2 px lower.
- **multipage p2:** the border/shadow band is rows 295–298 (`(228,221,231)`, `(202,196,208)`,
  `(202,196,208)`, `(228,225,231)`), white from 299. The page edge is the band centre,
  **≈296.5** (the review's 296 is the band top rounded down).

Fit scales are independently consistent with the width arithmetic:

| Frame | MediaBox width | Width-derived scale | Audit scale | 256 pt pitch |
|---|---:|---:|---:|---:|
| fw4 p1 | 611.976 pt | 1236 / 611.976 = 2.0197 | 2.02 | 517.04 px |
| multipage p2 | 595.276 pt | 1236 / 595.276 = 2.0763 | 2.08 | 531.54 px |

Predicted abutments from those origins and pitches:

- fw4: `264 + 517.04 = 781.04 → row 781`; `264 + 2×517.04 = 1298.08 → row 1298`;
  columns `517.04 → 517`, `1034.08 → 1034`.
- multipage: `296.5 + 531.54 = 828.04 → row 828`; column `531.54 → 531`.

Every observed seam row/column follows from the derived page edge and the MediaBox/fit-scale
arithmetic (residual < 0.1 px). Using the first white interior row (266 / 299) would shift the
prediction by ~2 px and is not the origin the tile-dst maths uses.

## Fix-lane mechanism experiments (evidence for the chosen fix)

Focused Robolectric NATIVE-graphics experiments (temporary; not part of the delivered test set)
used the production `canvas.concat(docToScreen)` + `drawBitmap(bitmap, null, dst, tilePaint)`
path at scale 2.02:

1. **Solid-colour tiles, no content edges:** fractional abutments produce a one-row/one-column
   bright impulse (26 levels at fractional phase 0.12; phase sweep 3…62 levels over the full
   0.02…0.92 phase range). `isFilterBitmap=true` and `false` are identical, so filter sampling
   is not the mechanism.
2. **Real `PdfRendererTileSource` pipeline:** a hard-clipped solid-page renderer produced tile
   edge pixels that are pure black (no per-tile renderer fringe). Stitched through the
   production path, the old destination logic measured row impulses **1228 / 1228** and column
   impulses **1386 / 1388**; device-pixel-snapped abutments measure **0 / 0** and **0 / 0**.
   The renderer-edge hypothesis is therefore rejected; destination fractional coverage is the
   mechanism.
3. **Snap space matters:** doc-space-only snapping fails as soon as the scroll has a fractional
   pixel phase (42-level impulse at scroll 100.11 pt), while snapping in device space (including
   the scroll translation) removes it. Source-rect inset leaves the impulse unchanged.
4. **Chosen fix:** snap only the tile-to-tile abutment edges to whole device pixels; MediaBox
   boundary edges stay on the page rect. No filter, source-rect, overlap, or placeholder change.
   Adjacent tiles share the same snapped edge, so there is no gap, overlap, duplicated strip, or
   blanket smoothing; destination size changes by < 0.5 device px per edge.