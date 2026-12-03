# DESIGN FR16 — Full-width PDF page window (document screen redesign)

Seat: UI DESIGNER. Design work only — no acceptance, review or validation judgement.
Client order 2026-12-03. Working title "PDF Signer". Frame: 412 × 916 px (1 px = 1 dp).
Style bound to the frozen S02 masters (`docs/design/S02_document_surface_light/dark.svg`)
and `R1_MASTERS_RATIONALE.md`: same M3 tokens, same pill idiom, same touch floors.

## 1. Current geometry (measured from the S02 masters)

| Zone | y-range | Height |
|---|---|---|
| Status bar | 0–24 | 24 |
| Top bar (back / filename 22sp / share / overflow) | 24–88 | 64 |
| "Page N of M" strip | 88–124 | 36 |
| Page rect (x=36, w=340, rx=4) | 140–620 | 480 |
| Bottom dock (zoom + go-to + Pen/Text/Sign) | 636–892 | 256 |
| Gesture inset (exempt) | 892–916 | 24 |

Page aspect in masters: 340 × 480 → ratio w/h = 0.7083 (representative page art,
not a PDF constant). Side margins: 36 dp each (76 dp total chrome waste).

## 2. Recommendations (one per question, rationale included)

### Q1 — Full-width page window: YES, 0 dp side margins (edge-to-edge page)

- Page rect resting geometry: **x=0, w=412** (full bleed, rx=0 on the lateral
  edges; 0 dp top/bottom rounding where the page meets the surface).
- The page is a full-bleed card: separation from the app surface comes from
  elevation (M3 level 1: 1 dp outline in `outline-variant` + 2 dp shadow), not
  from margins. Outline: light `#CAC4D0`, dark `#49454F` (unchanged S02 tokens).
- Horizontal scroll when zoomed: at fit width the page exactly equals the
  viewport width, so **no horizontal scroll exists at rest** (this is the gain:
  the old 36 dp gutters could never be panned into). When zoom > fit, the page
  pans freely; panning past the page edge reveals the app surface
  (`surface-container`) with a rubber-band clamp of max 24 dp — the standard
  M3 overscroll, never a dead white void.
- Annotation safety: tappable/draggable content keeps **8 dp internal padding**
  from the lateral page edges so finger targets never sit on the physical
  screen edge (GrapheneOS back-swipe zone, see §5).

### Q2 — Aspect ratio: page renders ~21% larger; initial mode = FIT-WIDTH

- Aspect ratio is preserved: new page height = 412 / 0.7083 = **581.7 → 582 dp**
  (vs 480 before: +102 dp taller, +72 dp wider, **+21.2% linear scale**).
- Recommended initial/quote mode: **fit-width** (scale = viewportWidth /
  pageWidth). Fit-height is explicitly rejected as the default: on a tall phone
  it would letterbox the sides again and undo exactly what the client asked for.
- Zoom is defined relative to fit-width: range 25–400%, step behaviour and
  slider unchanged. Vertical paging/continuous scroll moves through the taller
  page plus a next-page peep (see §4 geometry).

### Q3 — Which chrome gives way (ONE recommendation each)

**Top bar → slim 56 dp two-line bar (saves 44 dp).**
The 64 dp bar + 36 dp "Page N of M" strip (100 dp total) collapse into one
56 dp bar: back arrow (48 dp target), two-line title block (filename 16sp
`on-surface` + "Page 3 of 12" 12sp `on-surface-variant` as the supporting
line), share + overflow (48 dp targets). Rationale: the page indicator is
still permanently visible (no information loss) but costs zero extra strip;
56 dp is the M3 small-app-bar height and keeps all 48 dp touch targets.
The old 22sp headline is demoted to 16sp title — correct, because the page,
not the filename, is now the hero.

**"Page N of M" indicator → inline subtitle + transient overlay pill.**
Permanent residence is the top-bar subtitle (see above). Additionally, while
scrolling or changing pages, a transient M3 `secondary-container` pill
("Page 3 of 12", 13sp, h=40, rx=20, centered) fades in over the page viewport
and auto-dismisses after 1.5 s of scroll-idle. Rationale: glanceable position
feedback exactly when it is needed, zero permanent pixels the rest of the time.
This pill uses elevation level 3 + scrim-safe contrast in both themes.

**Bottom controls → slim 176 dp dock, same controls, tighter stacking
(saves 80 dp).** No control is removed or moved into menus (annotation tools
must stay one tap away): the zoom row, the go-to row and the Pen/Text/Sign
row are kept in order and idiom, but inter-row gaps shrink from the master's
loose stacking to 8 dp and the rows left-align to 16/24 dp margins. Total
saving top (44) + bottom (80) = **124 dp reclaimed, 102 dp returned to the
page** (remainder: breathing gaps + next-page peep that affords scrolling).
Auto-hide immersive was considered and rejected as the default: annotation
targets near the page top/bottom need stable, non-shifting chrome (taps must
never land on a bar that just slid away); see Variant B for the optional
reading mode.

### Q4 — Edge-to-edge + GrapheneOS gesture nav + status bar scrim

- Status bar (0–24): transparent over the app surface; the top bar's
  `surface-container` fill extends behind it (edge-to-edge), with a 40%
  surface scrim gradient over the top 24 dp so status glyphs keep ≥4.5:1
  contrast on both themes. No interactive element in 0–24.
- Gesture inset (892–916): exempt surface, unchanged; dock ends at 892.
- Lateral insets: at fit-width the page touches x=0/412. System back-swipe
  still wins in the outer ~16 dp; the 8 dp annotation keep-out (§Q1) plus
  Android's gesture-exclusion on active drag (pen/text drag claims the stream)
  keeps this conflict-free in practice. No chrome is placed in lateral insets.

### Q5 — Dark + light treatment; S03–S08 component styles untouched

- All fills/inks are the existing S02 tokens (table in §4). Page paper stays
  pure `#FFFFFF` (light) / `#2B2930` (dark) — the page is content, not surface,
  in both themes. Pills, Go button, slider, field outline, checkbox/signature
  ink (`#1D4ED8`) are byte-identical tokens to the frozen masters, so S03–S08
  sheets/dialogs keep working unchanged on top of this screen.

## 3. Variant B (optional second variant only — reading mode)

Auto-hide immersive: after 2 s of scroll-idle the slim top bar and dock slide
off (220 ms M3 emphasized ease); the page viewport grows to y=24–892 (868 dp,
page + large next-page peep). Two floating 48 dp `surface-container` circular
buttons (back, top-left; overflow, top-right, 16 dp from edges, elevation 3)
and one expanding "Tools" FAB (bottom-right, 16 dp above the gesture inset,
expanding to Pen/Text/Sign) remain. Any tap on chrome, any annotation gesture,
or any scroll-stop + tap re-summons the full chrome. Default = OFF; offered as
a per-document toggle ("Reading mode" in overflow). Not the default because of
annotation-target stability (§Q3).

## 4. EXACT master geometry spec (412 × 916 frame, both variants)

Common: status 0–24 (see §Q4 scrim). Gesture inset 892–916 exempt with handle
`x=152, w=108, h=4, rx=2` (`#79747E` light / `#938F99` dark), same as masters.

### 4.1 Slim top bar: y=24–80 (h=56)

Surface fill: light `#F7F2FA`, dark `#1D1B20`.

| Element | Geometry | Style |
|---|---|---|
| Back target | x=8, y=28, 48×48 | arrow glyph `#1D1B20` / `#E6E0E9` (S02 path) |
| Title: filename | x=64, baseline y=52, max-w 232, truncate "…" | 16sp, `on-surface` `#1D1B20` / `#E6E0E9` |
| Subtitle: "Page 3 of 12" | x=64, baseline y=70 | 12sp, `on-surface-variant` `#49454F` / `#CAC4D0` |
| Share target | x=304, y=28, 48×48 | S02 share glyph, on-surface |
| Overflow target | x=356, y=28, 48×48 | three dots r=2.2, on-surface |

### 4.2 Page viewport + page: y=80–716 (h=636)

Viewport background: `surface` light `#FEF7FF`, dark `#141218`.
Page rect: **x=0, y=88, w=412, h=582** (ends y=670); 8 dp breathing gap under
the top bar; **46 dp next-page peep** (670–716) showing the following page's
top edge at 40% opacity + surface background. Corner radius 0; outline 1 dp
`outline-variant` (`#CAC4D0` / `#49454F`).

Page content art (placeholder, same idiom as S02): text lines as 8 dp bars
(`#CAC4D0` / `#49454F`, rx=4) starting x=24 (8 dp internal + 16 dp page padding
visual); placed signature chip and checkbox at the S02 relative positions
scaled ×1.212 about the page origin (e.g. S02 chip x=70→x≈61 rel. page… in
absolute terms: chip x=48, y=352, w=218, h=44, rx=4, fill `#EADDFF`/`#4F378B`,
ink text 14sp; checkbox 18×18). Ink colour `#1D4ED8` both themes.

Transient page pill (scroll-only, NOT in resting master; spec for the
interaction master): centered x=146–266 (w=120, h=40, rx=20), y=620–660;
fill `secondary-container` light `#E8DEF8` / dark `#4A4458`; text "Page 3 of
12" 13sp centered (`#1D1B20` / `#E6E0E9`); elevation 3 shadow.

### 4.3 Bottom dock: y=716–892 (h=176)

Dock fill light `#F7F2FA`, dark `#1D1B20`; top divider 1 dp `outline-variant`
at y=716 (light `#CAC4D0`, dark `#49454F`).

Row 1 — zoom (y=724–772, h=48):

| Element | Geometry | Style |
|---|---|---|
| Prev-page target | x=8, y=724, 48×48 | chevron, on-surface |
| Next-page target | x=64, y=724, 48×48 | chevron, on-surface |
| Slider track | x=120–316 (w=196), h=8, cy=748, rx=4 | track `#E6E0E9` / `#37343E`; active portion x=120–179 (w=59, same ratio as S02) `#6750A4` / `#D0BCFF`; thumb r=10 at cx=179, cy=748, primary fill |
| Zoom label | x=324–388, baseline y=752 | "75%" 13sp `on-surface` |

Row 2 — go-to (y=780–828, h=48):

| Element | Geometry | Style |
|---|---|---|
| Label "Go to page:" | x=24, baseline y=810 | 14sp `on-surface` |
| Page field | x=132, y=780, w=56, h=48, rx=4 | transparent fill, 1 dp outline `#79747E` / `#938F99`; value "3" 15sp centered |
| Go pill | x=196, y=780, w=64, h=48, rx=24 | filled `primary` `#6750A4` / `#D0BCFF`; label "Go" 15sp medium, `#FFFFFF` / `#381E72` |
| Suffix "of 12" | x=268, baseline y=810 | 14sp `on-surface-variant` |

Row 3 — mode pills (y=836–884, h=48, rx=24, 14sp):

| Pill | Geometry | Selected (Pen) | Unselected |
|---|---|---|---|
| Pen | x=16, w=121 | fill `#EADDFF`, text `#21005D` medium | — |
| Text | x=145, w=121 | — | fill `#E6E0E9`, text `#1D1B20` |
| Sign | x=274, w=122 | — | fill `#E6E0E9`, text `#1D1B20` |

Dark: selected fill `#4F378B`, text `#EADDFF`; unselected fill `#37343E`,
text `#E6E0E9`. Labels centered (baselines y=866). 8 dp gaps between pills;
16 dp outer margins (16 → 396).

### 4.4 Pixel ledger (proof of the reclaim)

Top 100→56 (−44); bottom 256→176 (−80); page 340×480 → 412×582 (+72/+102,
+21.2% scale); peep 46 dp; breathing gaps 16 (top) + 0 net elsewhere.
Vertical check: 24 + 56 + 8 + 582 + 46 + 176 + 24 = 916 ✓.
Horizontal check: page 0 + 412 + 0 = 412 ✓.

### 4.5 Production-master freeze instructions

Freeze two resting masters (light + dark) exactly per §§4.1–4.3 (no transient
pill in the resting render; pill spec in §4.2 is for the interaction overlay
only). Keep every glyph/path from the S02 SVGs (arrows, share, dots, chevrons,
slider, checkbox, signature chip) — only positions/sizes change per the tables
above; no new component styles are introduced, so S03–S08 remain valid.
Variant B needs no frozen master (pure slide-off animation of the same bars +
standard M3 FAB/menu components).
