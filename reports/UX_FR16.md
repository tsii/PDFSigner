# UX Plan — Full-width page window (FR-16)

Seat: UX Architect (flow planning only — no acceptance, review or validation of pixels).
Client order 2026-12-03: reclaim screen real estate for the PDF itself —
full-width page window, taller, space taken back from menus and overlays.

Read first: `reports/UX_FORM_FIELDS.md` (binding interaction contracts),
`reports/DESIGN_FORM_FIELDS.md`, frozen masters in `docs/design/`
(S02 document surface, S06 free text, S08 field fill),
`docs/design/DESIGN_COMPARISON_BRIEF.md`, `docs/design/R1_MASTERS_RATIONALE.md`.

Target geometry (UX intent, design seat owns the pixels): page frame goes from
`x 36 / w 340` to full-bleed with a minimal inset (`x 0–8`, `w 396–412` on a
412 dp viewport, A4 ratio kept). The reclaimed width (~36–72 dp) plus the
slimmed chrome (below) goes to page height: roughly 580–660 dp of page height
in portrait instead of 480.

---

## 1. Reading / filling at full width: fit-width stays, taps get easier

**Answer to the check in the brief: YES, targets get BIGGER, not smaller.**
Full-width means a larger render scale (≈ +16–21 % linear), so every widget's
on-screen rect grows by the same factor. Fit-width remains the initial mode.

Behavioural contracts (binding):

- **F1. Tap semantics unchanged.** `handleBrowseTap` and the mode machine
  (Browse / Pen / Text / SignPlace) behave exactly as in
  `reports/UX_FORM_FIELDS.md` §1. No new mode, no fill-mode, bottom bar stays
  3 pills (Pen | Text | Sign).
- **F2. Hit-testing stays in PDF coordinates.** The tap point is mapped through
  the page matrix (origin + scale) into PDF space before the hit-order runs.
  Scale must never enter the hit decision itself.
- **F3. Hit slop, not visual growth, covers tiny widgets.** Checkboxes and
  radio dots that still render under 48 dp keep today's rule: the *hit rect*
  is expanded to at least 48×48 dp centred on the widget (frame grows
  downward where it matters for text, per §5 of the predecessor report).
  Full width reduces how often this fires; it does not remove the rule.
- **F4. Highlight threshold follows the zoom, not the chrome.** The "subtle
  tappable highlight for empty unfilled widgets at fit-width zoom and below"
  (UX_FORM_FIELDS §4) is keyed to *scale ≤ fit-width scale*, whatever that
  scale now is. Above fit-width (user zoomed in) highlights fade out —
  the user is already looking closely.
- **F5. Reading order is untouched.** Previous/Next field stepping still walks
  fields in document reading order; a taller window only means fewer steps
  land off-screen.

## 2. Pinch-zoom UX

Decision: **continuous vertical scroll, pinch + double-tap, slider in overflow.**

- **Z1. Scroll model: continuous vertical.** Pages stack in one vertical
  column; vertical swipe scrolls through the document. Rejected:
  single-page-horizontal — it breaks reading order, breaks the Previous/Next
  field-stepping metaphor, and complicates the auto-pan in Z5.
- **Z2. Zoom floor = fit-width.** Pinch-out below fit-width rubber-bands back;
  the page never renders narrower than the window (no "postage stamp" state).
  Ceiling 400 %, same as today.
- **Z3. Primary gestures: pinch to zoom (focal-point kept under the fingers),
  double-tap toggles fit-width ↔ 200 % centred on the tap point.**
  Double-tap never activates a field: if the double-tap lands on a widget,
  the first tap already fired the field flow (§F1) and the second tap is
  consumed by the sheet/mode it opened — zoom does not fight field taps.
- **Z4. Pan at edges: bounded with resistance, no page-turn on pan.**
  When zoomed in, panning stops at the page edge with platform overscroll
  feedback; pages never turn as a side effect of panning into an edge.
  Page turns happen only via pager / jump / fling-at-fit-width scroll.
- **Z5. Zoom slider lives in the overflow menu** ("Zoom…" → 50–400 % slider
  with % readout, 48 dp tall row). It is the accessible alternative to pinch,
  not a persistent on-screen control. A transient zoom-% chip (e.g. "150 %")
  appears centred-top for 1.5 s after any zoom change and is never
  interactive. No persistent slider over the page — the client asked for that
  space back.
- **Z6. Zoom is per-document-session, reset on document change.** Switching
  pages keeps the zoom; opening a new document returns to fit-width.

## 3. Chrome behaviour: hide ONLY while fingers are down — ONE rule

Decision (immersion vs discoverability): **statically slimmed chrome plus
transient gesture hiding. No tap-to-show, no scroll-hiding, no persistent
immersion mode.**

Rationale: this is a *filling* app — Pen/Text/Sign, Done, and the pager must
be one tap away at all times. Any mode where chrome disappears breaks the
tap-to-fill promise. At the same time a single tap is already reserved for
field activation (§F1), so "first tap brings chrome back" is *forbidden*:
it would make every field tap also a chrome toggle.

- **C1. Static slimming (always on).**
  Top bar: single 64 dp row (back, title, share, overflow — unchanged set).
  The 36 dp "Page 3 of 12" band is removed (see §4).
  Bottom bar: the 256 dp S02 stack collapses to one 80 dp tool strip:
  compact pager (prev / "3 / 12" label / next, each ≥ 48 dp) + the three
  Pen/Text/Sign pills (h 48). The slider row and the "Go to page" row leave
  the default surface (see §4).
- **C2. Transient hide — exact trigger.** When a **two-pointer**
  zoom/pan gesture is active for > 100 ms, top bar and bottom strip fade out
  (250 ms fade). Single-finger scroll/pan NEVER hides chrome. Sheets,
  dialogs, IME-open states, and pen-inking NEVER hide chrome.
- **C3. Exact return.** Chrome fades back in (250 ms) starting 200 ms after
  the last pointer lifts (settle). No tap required, no tap consumed.
  If a bottom sheet is open when the gesture ends, the sheet state wins
  (sheet visible + scrim, chrome behind as today).
- **C4. Focus preservation.** Auto-hide never fires while a field editor,
  pen sheet, or signature placement is active — a two-pointer gesture in
  those states is ignored for chrome purposes (prevents the sheet and the
  chrome fighting over the same fade).

Net reclaim: 36 (band) + ~176 (bottom bar slimming) ≈ 210 dp vertically,
plus the horizontal widening — all given to the page.

## 4. "Page 3 of 12" + "Go to page": condense, don't delete

- **P1. Indicator: KEEP, move into the bottom tool strip as "3 / 12".**
  The 36 dp full-width band is deleted. The compact label sits between prev
  and next in the 80 dp strip (same string source, short format). It stays
  visible in Browse at all times — users filling long forms need a constant
  position anchor, and TalkBack announces page changes from it.
- **P2. "Go to page": HIDE BY DEFAULT, keep one gesture away.**
  It moves to (a) the overflow menu ("Go to page…" → numeric dialog,
  48 dp field + Go pill, same validation/clamping as today) and (b) pager
  long-press on the "3 / 12" label, which opens the same dialog.
  The continuous-scroll model (§Z1) makes jumping rarer; the pager + label
  covers adjacent moves.
- **P3. Slider: hidden by default with the jump row.** Continuous scroll is
  the scrubber now; the overflow Zoom row (§Z5) covers scale. No separate
  slider affordance on the default surface.
- **P4. Readout page on the manual path (C2 follow-up, 2026-12-05).**
  The page in the pager label, session state and FR-17 auto-place is the viewport-centre page,
  with one narrow exception for SHORT pages (`pageHeight + gap < visibleDocH / 2`, e.g. a
  fit-width landscape page): such a page cannot reach the centre line from its own FR-16
  aligned stop, so the readout holds it at that stop and does not skip it before the stop.
  This prevents both an invisible/0-dp page being named and a forward-scroll back-flip. One
  dp past the stop the centre rule resumes. Portrait A4 and US-Letter-landscape documents,
  and every document at 200 %, have no short page: their readout is the centre rule exactly
  (0 % deviation). This is the existing centre-rule convention, not a most-visible-area
  redesign; the last-page bottom-aligned rest remains OWED-F16-P3-LASTPAGE.

## 5. Conflict check vs established contracts

| Established contract | What a taller window changes | Guard the implementation must hold |
|---|---|---|
| Hit-order: freitext → placement → field → empty-page tool (UX_FORM_FIELDS §1) | Nothing semantically — but the page rect origin/scale changes, so every rect comparison shifts | **G1.** One source of truth for the page rect; hit-test maps tap → PDF space through it. No screen-pixel constants in the hit path. |
| Direct tap in Browse (checkbox toggles, signature → pen sheet, text/dropdown/radio → editor) | Widgets render larger; accidental-tap risk slightly rises on dense forms | **G2.** Keep the tap-vs-scroll disambiguation (tap = down+up within touch slop, no move); scrolling over widgets never activates them. Larger widgets must not weaken this. |
| S06/S08 sheet slides up over the page; sheet lifts via `imePadding` | Taller window = larger visible band above the sheet; fewer auto-pans needed — but when the sheet opens, the ghost/widget must still clear the sheet top | **G3.** Auto-pan rule survives verbatim: before focusing, scroll the widget rect fully into the visible band above the sheet/IME. Re-verify the band math against the new sheet-top and window height; the taller window changes the constant, not the rule. |
| Ghost at widget rect (S08: `primaryContainer` 50 % + dashed `primary`, non-draggable, no handle) | Ghost is positioned from the widget rect through the page matrix — new scale/origin moves it | **G4.** Ghost anchors through the same page matrix as hit-testing (G1). Any zoom/scroll change while the editor is open re-projects or dismisses the ghost — never leaves a stale rect floating over the wrong content. Recommended: live re-projection during scroll, editor stays open. |
| Consistency contract overlay-text ≡ field flow (same entry, same sheet shape, Done commits, Cancel discards) | No change | **G5.** Unchanged. The S08 sheet geometry (title + Prev/Next + field + Size + Done) is not redesigned by FR-16; it only sits over a taller page. |
| Read-only / tiny / pre-filled / multi-widget / clipped edge cases (UX_FORM_FIELDS §5) | "Clipped at zoom" now happens at different scroll offsets | **G6.** The auto-pan-into-view rule (§5: "opening the editor auto-pans/scrolls the widget fully into view") is re-tested at fit-width on long pages, not just zoomed states. |
| No-fields state: zero chrome change | No change | **G7.** Slimmed chrome is identical with or without fields; no banner, no pills added. |
| Landscape rail (R1: document ≥ 55 % width, rail ≤ 40 %) | Wider page column interacts with the rail cap | **G8.** The rail keeps its 28 % / ≤ 40 % cap; the page column absorbs the reclaimed space. No control may overlay the page rect (existing floor). |

## 6. Accessibility

- **A1. 48 dp rule holds for ALL slimmed chrome.** Prev/next targets 48×48,
  "3 / 12" long-press target 48 tall (min 96 wide), Pen/Text/Sign pills 48
  tall, top-bar icons 48, overflow "Zoom…"/"Go to page…" rows 48 tall,
  transient zoom chip is display-only (excluded, correctly — it is not a
  control). No 44 dp exceptions on the default surface.
- **A2. TalkBack order:** top-bar back → title (+ page position) → share →
  overflow → page content (fields in reading order, each with label + role +
  value/state) → pager prev → page label → pager next → Pen/Text/Sign tabs.
  The removed band must not leave a focus gap: the strip label carries the
  "Page X of Y" announcement on page change.
- **A3. Contrast on edge-to-edge content.** With the page at full bleed,
  scrims and overlay chips sit directly on document pixels: keep the
  full-viewport `rgba(0,0,0,0.32)` scrim for sheets (S03–S08 rule unchanged);
  the transient zoom chip uses `surfaceContainerHighest` + `onSurface`
  (never bare text on the page); the focused-ghost dashed `primary` stroke
  keeps full alpha on a 50 % fill so it reads on white AND dark page
  backgrounds. Verify light + dark.
- **A4. No gesture-only functionality.** Zoom (pinch) ≡ overflow slider;
  page jump (scroll) ≡ pager ≡ "Go to page…" dialog; double-tap toggle has
  no unique function. Motor-impaired users lose nothing.
- **A5. Reduced motion.** The C2/C3 250 ms fades and Z2 rubber-band honour
  the system animator-disabled setting (snap instead of fade).

---

## Acceptance-relevant UX criteria (implementation must meet)

1. Fit-width is the initial mode; all widget tap targets render ≥ today's
   size; hit-test passes through the page matrix (G1) — verified by tapping
   the smallest widget on a dense form at fit-width.
2. Pinch focal-point zoom 100→400 %; double-tap toggles fit ↔ 200 %;
   floor rubber-bands to fit-width; pan is edge-bounded, never turns pages.
3. Chrome hides ONLY during an active (> 100 ms) two-pointer gesture and
   returns ≤ 450 ms after settle (200 ms delay + 250 ms fade); single-finger
   scroll, sheets, IME, and inking never hide chrome; no tap ever toggles
   chrome.
4. "3 / 12" strip label always visible in Browse; long-press opens the jump
   dialog; overflow offers "Go to page…" and "Zoom…"; continuous vertical
   scroll traverses all pages.
5. With the S08 editor open, the ghost sits exactly on the tapped widget
   rect at any zoom/scroll (G4); opening the editor always leaves the widget
   fully visible above the sheet/IME (G3).
6. Every default-surface control ≥ 48 dp in each dimension; TalkBack order
   per A2 with page-change announcements; chip/scrim contrast per A3 in
   both themes; all functionality reachable without pinch (A4).

## Compatibility checklist against established contracts

- [ ] No new mode; bottom strip keeps exactly Pen | Text | Sign (UX_FORM_FIELDS §1).
- [ ] Hit-order freitext → placement → field → empty-page preserved (G1, G2).
- [ ] Text-armed tap ON a widget fills it, never overlays free text (§1).
- [ ] Keyboard means typing into exactly one field; IME Done/Next
      commits-and-advances (UX_FORM_FIELDS §2).
- [ ] S08 sheet shape (title, Prev/Next, field, A−/pt/A+, Cancel/Done),
      draft-until-Done, ghost recipe, size rule `clamp(round(h·0.7),8,24)`
      — all unchanged (G5, DESIGN_FORM_FIELDS §§2–3).
- [ ] Highlight only ≤ fit-width scale (F4); filled = content; read-only =
      inert (UX_FORM_FIELDS §§4–5).
- [ ] Edge cases §5 (tiny 12 sp floor, pre-filled draft start, multi-widget
      mirrors, clipped auto-pan) re-verified at the new geometry (G6).
- [ ] Scrim discipline: sheets S03–S08 dim, S02-browse and placement stay
      scrim-free (COMPARISON_BRIEF table; C3/C4).
- [ ] Landscape rail caps and no-overlay floor respected (G8).
- [ ] New/updated master needed: design seat to revise S02 (full-width page
      + slim strip, light + dark); S06/S08 geometry confirmation against the
      taller window. Whole-screen side-by-side judgement per the brief.

## Open questions (for implementation / design seats, not decided here)

- Exact bleed inset (0 vs 8 dp) and page-corner radius at full width.
- Whether the transient zoom chip also shows on slider-driven changes.
- Jump-dialog UX detail (recent-pages shortcuts?) — overflow parity is the
  minimum; extras are design-seat scope.

## Sources

- `reports/UX_FORM_FIELDS.md`, `reports/DESIGN_FORM_FIELDS.md`
- `docs/design/` S02/S06/S08 masters, `DESIGN_COMPARISON_BRIEF.md`,
  `R1_MASTERS_RATIONALE.md`
- Current chrome: `ui/…/screens/S02DocumentSurface.kt`,
  `ui/…/chrome/BottomBar.kt`
