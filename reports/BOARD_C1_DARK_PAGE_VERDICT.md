# BOARD C1 — OWED-DARK-PAGE: acceptance of the dark page-window treatment (design proposal)

- Attempt `C1-BOARD-ATTEMPT2-exec-2026-12-04T13:26:21Z`, 2026-12-04 13:26–13:4x UTC (attempt 1, exec-b586f9e9, aborted harness-side; its
  half-frame `reports/close_c1/work/s4_01_dark_half.png` is superseded and was not used for judgement). Seat: UI/UX acceptance board, fresh
  `my/China-GLM5.4`, author ≠ reviewer (not the author of `docs/design/DARK_PAGE_TREATMENT_2026-12-04.md` (Muse), of the masters or of the code).
  Product code read-only; nothing implemented; no master touched.
- Subject: the Muse proposal — page-window backdrop as a theme token, `#49454F` page outline, dark placeholder, PDF bitmaps stay true white,
  tinted paper rejected. Muse's document is design input; this board issues the verdict and pins the acceptance criteria.
- Method: both frozen dark masters rendered at device scale with `rsvg-convert` (412 × 916 dp @3x = 1236 × 2748 px, 1 dp = 3 px — the exact
  geometry of the current frame) and displayed **whole master beside whole current frame**; every number below is this seat's own pixel
  measurement of the raw files (`reports/close_c1/facts.txt`), not of the sheets' downscaled views.

## VERDICT: ACCEPT — as implementation target, under the board-pinned criteria AC-1 … AC-8 below

The proposal's **direction is approved**: the page window becomes theme-token driven, the page outline is `#49454F`, the placeholder is dark,
rendered PDF pages stay opaque true white with no tint / alpha / inversion, light mode is unchanged. Composition, hierarchy and action shapes are
untouched by the proposal and conform (below). Tinted paper (option b) is rightly rejected: it would falsify what the user signs and break
WYSIWYG with export/share (S07).

**Two statements of the proposal are not adopted.** They are not design questions — the frozen masters and the measured pixels answer them
mechanically — so no further design round is needed; the criteria below are binding for the implementation and supersede the proposal text:

| # | Finding against the proposal text | Level | Disposition |
|---|---|---|---|
| F1 | §3.1 assigns `#2B2930` to the **page-window backdrop** (gutters, inter-page gap, overscroll). Both masters assign the **window `#141218`** (`S02_fullwidth_dark.svg` l.5–6 and the gap y 670–678, measured `#141218` at (206, 675) and (4, 675); `S02_document_surface_dark.svg` l.2, gutters measured `#141218` at (18, 400) / (394, 400)) and `#2B2930` **only to page rects** (l.24 / l.19) and the peep (l.41). A `#2B2930` window would lighten the window (L\* 17.1 vs 5.8), flatten the masters' page-vs-window step, and regress the already-conforming gap of the accepted dark custody renders (B0/B2: `#141218`). | P1 (colour role) | **AC-1** — window `#141218`; `#2B2930` = page placeholder colour (**AC-2**) |
| F2 | §3.1 "Replaces `pagePaint` white". `pagePaint` (`DocumentSurface.kt:242`, used `:687`) is the sheet painted **under each page rect, beneath the tiles**; tiles are white-primed (`PdfRendererTileSource.kt:309`), so that sheet is visible exactly where tiles are pending. Made `#2B2930` it shows dark patches inside white pages during tile streaming (pan/zoom) and a dark→white pop per tile — while the gap/gutters (full-view `backgroundPaint`, `:238` / `:616`) stay untouched. | P1 if implemented literally | **AC-2** (dark token = whole-page pre-first-tile state only) + **AC-4** (paper white under a started page) |
| F3 | §1 names a "white page slab" as the defect; the white is the PDF bitmap (correct, kept). The measured light leak in `s4_01_dark.png` is the **window** `#FEF7FF` (dp 673–681; peep base `#FEFAFF`), the **outline** `#CAC4D0` (all four edges), and — from source — the hardcoded **placeholder** `#E8E8E8` (`:256`, drawn per pending tile `:699`). §4's "single seam" leaves all three light. | P2 (analysis) | **AC-1/2/3/5** enumerate every surface |
| F4 | `s4_01_dark.png` was captured after a mid-process night toggle (run_log l.141 "night restored to no"). The cold-start-in-night custody renders B0/B2 resolve the dark tokens correctly (outline `#49454F`, shadow `#0B0A0D`, gap `#141218`). `DocumentSurface` is built from `context.applicationContext` (`AppGraph.kt:1778`; capture surface `:235`); paints resolve at construction (`:239/:246/:253`) and in `onConfigurationChanged` (`:604–610`). Root cause is the lane's to confirm. | P2 (cause) | **AC-8** — live toggle must re-resolve |
| F5 | Outline in the designated frame is a 1–2 px hairline (0.3–0.7 dp) vs the masters' 1 dp (custody B0: 3–4 px). | P3 | **AC-5** |
| F6 | `S02_document_surface_dark` is not the built layout (built = fullwidth per amendment 2026-12-04); used here for colour roles only. | note | no action |

## Judgement (whole screen, sheet 01 = matching state)

- **Composition:** conforms — top bar 0–80 `#1D1B20`, window strip 80–88 `#141218`, page full-bleed dp 88–670, 8 dp gap, `#49454F` dock rule;
  pager, slider + readout, "Go to page: N of M" (amended row), Pen/Text/Sign pills as master. Environment, non-gating: the emulator's 3-button
  nav bar (dp 868–916) replaces the masters' gesture inset, so the dock sits higher and the peep is clipped to dp 682–692.
- **Colour roles:** chrome conforms (`#1D1B20`, `#37343E`, `#E6E0E9`, `#D0BCFF`, `#49454F`). Page window and outline do **not** conform in the
  designated frame (light tokens under dark chrome) — the proposal's remedy direction is right, its window value is not (F1).
- **Hierarchy / action shapes:** conform; unchanged by the proposal.
- **Page interior:** current = white bitmap; master = `#2B2930` with `#49454F` skeleton bars. The masters abstract content; the board maps the
  masters' page colour to the **placeholder state** (sheet 04) and keeps rendered paper white (sheet 03). This is the one deliberate
  master-vs-render difference in the loaded state and is accepted for fidelity; it does not touch composition, hierarchy or action shapes.

## Acceptance criteria (dark theme; binding for the implementation seat; light unchanged, AC-7)

- **AC-1 Page window** — everything behind and around pages (inter-page gap, gutters, overscroll, base of the peep blend) = `document_surface_background`
  night `#141218`. Measure: centre column px rows 2016–2033 (dp 672–678) all `#141218`; in any gutter-bearing state the gutters are `#141218`.
  `#2B2930` must not appear in the window.
- **AC-2 Placeholder treatment** — for each page, from the first frame its rect is visible until its first tile is painted, and for empty/error
  states: page rect `#2B2930` (the masters' page colour as a theme token — the night `capture_surface_background` value), `#49454F` 1 dp outline,
  `#49454F` skeleton bars (8 dp high, rx 4, 24 dp inset, rows as `S02_fullwidth_dark.svg` l.25 ff.; row count not gated). No hardcoded
  `0xFFE8E8E8` reaches the screen in dark theme. In the placeholder state the peep band shows the same page colour at 40 % → `#1D1B21`.
- **AC-3 No white flash** — before a page's first tile, no pixel inside the page window other than chrome, ink/field overlays and rendered
  document content is `#FFFFFF` / `#E8E8E8` / `#FEF7FF` / `#CAC4D0` / `#D0CAD1` — across cold start, rotation, document switch, return from the
  S04–S06 flows and a live night toggle. Evidence: frame-by-frame capture (screenrecord, first frames) or a draw taken before tile delivery;
  no existing frame shows this state (B0 is post-first-tile).
- **AC-4 PDF bitmap fidelity** — paper is opaque `#FFFFFF`, unmodified; no tint, alpha, colour filter or inversion over any page rect; ink and text
  unchanged (frame reference: centre column `#1D4ED8` at px rows 1225–1234 and 1461–1470; text `#010101` at rows 722–723). Once a page has painted
  its first tile its **whole rect is white paper** while remaining tiles stream — no `#2B2930` / `#E8E8E8` patches inside a started page
  (dark theme; light keeps today's behaviour).
- **AC-5 Outline + shadow** — every page rect: `#49454F` (`page_outline` night), 1 dp = 3 px, on all four edges (top px row 264, bottom rows
  2007–2009, left columns 0–2, right columns 1233–1235); 2 dp drop shadow black 45 % (`page_shadow` night) directly below → `#0B0A0D` over
  `#141218` at px rows 2010–2015; 1 dp `#49454F` top outline on the peep at px rows 2031–2033 when a later page lies in the peep band.
- **AC-6 Next-page peep** — the later page's white paper at 40 % over `#141218` → `#727174` ± 2 per channel (custody B0/B2 show `#727074`);
  the peep base follows AC-1 (`peepPaint` derives from `backgroundPaint`, `:746`).
- **AC-7 Light theme** — zero visual change: light captures before/after are pixel-identical for the same device state (status glyphs excepted).
- **AC-8 Theme resolution** — cold start in night **and** live toggle day↔night while a document is open both yield the AC-1/2/4/5/6 colours
  (every surface paint re-resolved, incl. placeholder and per-page paper state).

Implementation acceptance needs real renders beside the master at 1236 × 2748 for S02 fullwidth dark: (a) loaded page 1 in the `s4_01_dark`
state, (b) pre-first-tile placeholder, (c) page boundary with gap + peep, (d) after a live night toggle; plus the AC-7 light regression. The
simulation panels on sheets 03/04 orient the lane only and are **not** renders.

## Evidence (sha256 in `reports/close_c1/SHA256SUMS`)

- `reports/close_c1/01_S02_fullwidth_dark_master_vs_current_whole.png` — whole master | whole current dark frame, findings column, ×4 detail strips
  of the page-bottom band (px 1988–2096) and page-top band (px 252–300). **Primary sheet.**
- `reports/close_c1/02_S02_document_surface_dark_master_vs_current_whole.png` — whole document-surface master | whole current frame (colour roles).
- `reports/close_c1/03_current_vs_target_simulation_loaded_whole.png` — current | target simulation (loaded state; AC-1/4/5/6 applied to the frame).
- `reports/close_c1/04_target_placeholder_simulation_vs_custody_B0_whole.png` — target placeholder (master page rect in the measured chrome) |
  real custody render `artifacts/acc_fr16_iter2/renders/B0_initial_fit_dark.png`.
- `reports/close_c1/facts.txt` — all pixel measurements (A current, B masters, C colour arithmetic, D custody B0/B2); `work/build_evidence.py`
  rebuilds everything; companions `reports/acc_fr16_iter2/06, 08, 10` (dark vs master) were sampled, not re-judged.

## Open points for the implementation seat (not blocking this verdict)

1. Why the application-context resources stayed light after the mid-process toggle in the t14fr17 S4 step while cold start resolves dark (F4).
2. Which dark path is canonical for acceptance captures — this board requires both (AC-8): cold start in night and live toggle.
