# UX Form Fields — decisions (FR-12/13/14, client 2026-12-03)

Read: `ui/.../screens/S02DocumentSurface.kt`, `S05FieldEditors.kt` (unified sheet, Done commits drafts),
`S06FreeText.kt` (text field + A−/A+ stepper 6..72 + Done), `ui/.../chrome/BottomBar.kt` (Pen|Text|Sign),
`Sheet.kt` (scrim + `imePadding` lift), `app/.../AppGraph.kt` (mode machine Browse/Pen/Text/SignPlace,
`handleBrowseTap`, `openFieldEditor`, `fieldAt`), `DocumentSurface.kt` (pan/zoom/ink regimes),
`PROJECT_DESCRIPTION.md` §F2 (tap-to-fill, 3-stage size, tap-signature→pen).

## 1. Mode model — direct-to-edit in Browse, no Fill mode
DECISION: tapping a widget in Browse acts immediately; no new bottom-bar mode.
Checkbox toggles on tap; signature field opens the pen sheet directly (§F2);
text/dropdown/radio open the unified editor sheet. Rationale: §F2 promises
tap-to-fill; matches the accepted tap-re-selects-item pattern (FR-1). Gesture rule
(binding hit order): free-text frame → signature placement → field → empty-page
tool. With Text armed, a tap ON a widget fills the widget (never stacks free text
over it); only empty-page taps place text. Consequence: bottom bar stays 3 pills.

## 2. Focus + keyboard flow
DECISION: text fields raise the keyboard and the surface auto-pans the widget
above the sheet/keyboard (sheet already lifts via `imePadding`). Checkbox: no
sheet, no keyboard — instant toggle with undo via re-tap. Radio/dropdown: option
sheet/rows, no keyboard, commit on select. Signature: pen flow, never the text
editor. IME Done/Next commits-and-advances (see §4). Consequence: keyboard only
ever means "typing into exactly one field".

## 3. Consistency contract (overlay-text ≡ field flow)
Invariants: (a) same entry — tap the thing on the page; (b) same editor sheet
shape — title = field label, one text input, A−/pt/A+ stepper (default = field's
declared size → surrounding-text inference → fallback, §F2), Cancel + Done row;
(c) Done commits visibly to the page, Cancel discards the draft (values live as
drafts until Done, as S05 does today); (d) typing never mutates the document
until Done; (d2) the committed value renders in place at the widget with the
chosen size. Consequence: learning one flow teaches both.

## 4. Discoverability without the mask
DECISION: no persistent field outlines, no separate list. Empty unfilled widgets
get a subtle tappable highlight only at fit-width zoom and below; filled widgets
render as content. The editor sheet carries Previous/Next stepping through fields
in reading order (the mask's only real job, kept for ~zero chrome cost).
Rejected: always-on outlines (visual noise, masters show none) and a field-list
screen (recreates FR-14). Honest cost: users must still scan dense pages once.

## 5. Edge cases
Read-only: not tappable, no highlight, tap falls through to pan. Tiny widgets:
minimum 12 sp floor, frame grows downward, never shrinks the widget's hit rect.
Pre-filled values: shown as the draft starting point; Done with no change is a
no-op. Multi-widget field: editing one edits the field — all mirrors update
together on Done. Clipped at zoom: opening the editor auto-pans/scrolls the
widget fully into view above the sheet. Save/Export: Done-committed values join
`fieldValues`/DocState and persist like all fill content (flattened vs.
prefilled per S07).

## 6. Failure/empty states
No fields in document: zero affordance change — no banner, no pills, no sheet;
taps behave as plain Browse. Unsupported/unknown field type: treated as
read-only (browse-only, no editor, no crash). Export with unfilled required
fields: allowed, values as-is; no blocking dialog (out of scope).
