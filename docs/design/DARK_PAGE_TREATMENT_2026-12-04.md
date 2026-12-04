# Dark Page-Window Treatment — Design Proposal (C1 OWED-DARK-PAGE)

Date: 2026-12-04 | Seat: UI/UX Design (Muse 1.3 Spark, design only — no acceptance verdict) | Attempt: DARK-PAGE-20261204-01
Scope: dark-mode treatment of the document page window. Read-only product code. Masters frozen; no master amendments proposed herein.

## 1. Current state (evidence)

- Shipped code: `app/src/main/java/de/ii/pdfsigner/ui/document/DocumentSurface.kt:242` — `pagePaint` hardcoded `Color.WHITE`; used at `:687` (`canvas.drawRect(..., pagePaint)`) as the backdrop behind every page bitmap and placeholder.
- Frozen masters: `docs/design/S02_fullwidth_dark.svg:24` and `docs/design/S02_document_surface_dark.svg:19` specify the page window as fill `#2B2930` with `#49454F` outline (placeholder skeleton bars also `#49454F`).
- Whole-screen evidence: `reports/t14fr17/e2e/s4_01_dark.png` shows the dark frame (top bar `#1D1B20` on scrim `#141218`) with the page region rendering as the pre-existing white-parity area — i.e. current dark mode inverts the chrome but leaves a white page slab. FR-16 dark ACC frames under `reports/acc_fr16_iter2/` show the same condition at field-fill density.
- Whole-screen side-by-side pairs for the board: `S02_fullwidth_dark.svg` vs `S02_fullwidth_light.svg`, and `S02_document_surface_dark.svg` vs `S02_document_surface_light.svg` (judge whole screens, not crops, per screen-master rule).

## 2. Options considered

**(a) Theme-token page background + transparent page bitmaps (recommended).**
The page window backdrop becomes a theme token; the PDF raster itself stays true-white and is composited opaquely on top of it. The token is visible only in gutters, inter-page gaps, overscroll, and behind placeholders/loading skeletons — never painted over document content.

**(b) Tinted-paper treatment (rejected).**
Painting a dark/grey tint across the rendered page (or alpha-tinting the bitmap) would fake "dark paper". Rejected: real PDF paper is white; tinting falsifies document fidelity (signatures, stamps, form contrast), breaks WYSIWYG with export/share (S07), and contradicts the masters, which keep content bars neutral on the `#2B2930` window rather than tinting glyphs. PDF content inversion is explicitly out of scope.

## 3. Recommendation: option (a)

Adopt the masters exactly: page-window backdrop `#2B2930` (M3 `surface-container-high`-adjacent role, pinned as an app token, not a raw literal), outline/separator `#49454F` (`outline-variant`), skeleton bars `#49454F` at reduced emphasis. Rendered PDF pages remain white (`#FFFFFF`) bitmaps with the `#49454F` hairline outline; only the surrounding window, gaps, and placeholder surfaces carry the dark token.

### 3.1 Colour roles / tokens (dark mode only; light mode unchanged)

| Element | Token / value | Notes |
|---|---|---|
| Page-window backdrop (gutters, inter-page gap, overscroll) | `pageWindowBackground` → `#2B2930` | Replaces `pagePaint` white in dark theme only |
| Page outline / hairline frame | `pageOutline` → `#49454F` | 1dp rect around each page bitmap, matches masters |
| Placeholder / skeleton surface | `pageWindowBackground` `#2B2930` base | Same token as backdrop |
| Skeleton shimmer bars | `#49454F` | As drawn in masters (`S02_*_dark.svg`) |
| Rendered page content | `#FFFFFF` bitmap, unmodified | No inversion, no tint, no alpha |
| Screen scrim / top bar | Unchanged (`#141218` / `#1D1B20`) | Out of scope; see `s4_01_dark.png` frame |

Light mode: `pageWindowBackground` resolves to `Color.WHITE`; zero visual change.

### 3.2 Placeholder treatment

Loading/empty/error placeholders fill the page rect with `pageWindowBackground` (`#2B2930` dark), framed by the `#49454F` outline, with `#49454F` skeleton bars per masters. No white flash on dark theme: the placeholder surface must be committed before first bitmap paint, so rotation/first-load never shows a white slab inside dark chrome.

### 3.3 Contrast / legibility note (design input, board to validate)

`#49454F` on `#2B2930` is a low-contrast decorative skeleton pairing taken directly from the frozen masters — acceptable for non-text placeholder bars. No body text is set on the page-window token; document text lives inside the white bitmap. Chrome text (top bar `#E6E0E9`/`#CAC4D0` on `#1D1B20`) is unchanged.

## 4. Implementation seam (for the visual lane; not implemented here)

Single seam: `DocumentSurface.kt` `:242` (`pagePaint`) and its use at `:687`.
Sketch (illustrative, lane to own): resolve `pagePaint.color` from the current theme — `pageWindowBackground` token (white in light, `#2B2930` in dark) — and draw the per-page `#49454F` hairline. Page bitmap compositing stays opaque and untinted. Suggested acceptance render: dark-theme whole-screen capture of S02 fullwidth + document-surface placed side-by-side with `S02_fullwidth_dark.svg` / `S02_document_surface_dark.svg` (matching-state comparison), plus the `s4_01_dark` e2e frame re-captured to confirm the white slab is gone outside page content.

## 5. Explicit non-goals

No PDF content inversion, no tinted paper, no master amendments, no light-mode change, no acceptance verdict (GLM 5.4 board judges).
