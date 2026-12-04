# S02 Full-Width Master Amendment — 2026-12-04 (ACC F2)

## What changed

In both frozen masters (`docs/design/S02_fullwidth_light.svg`,
`docs/design/S02_fullwidth_dark.svg`), dock row 2 was amended:

- **Removed:** the outlined page-number field (`rect` x 132–188, y 780–828)
  and the filled "Go" pill (`rect` x 196–260, y 780–828) with its "Go" label.
- **Kept, as plain text:** the "Go to page:" label (x 24, baseline 810), the
  page value "3" (centred x 160, baseline 811), and "of 12" — repositioned
  from x 268 to x 196 so the row reads as one plain-text indicator whose
  "of N" ink sits where the pill used to be, matching the built app
  (ACC-measured "of 6" ink at 196.7–219.7 dp; value ink centred 160, no
  outline in 128–192 x 778–832, no pill in 190–270 x 778–832).
- **Untouched:** pager arrows, slider row, Pen/Text/Sign pills, and every
  other element — geometry and colours byte-identical.
- Each file carries a one-line comment header recording this amendment.

## Why

The ACC seat (reports/ACC_FR16.md, finding P1 F2) flagged the masters as
deviating from the built app in dock row 2. The deviation is a **sanctioned
de-scope**, not an implementation defect: the UX plan (reports/UX_FR16.md
§4, P2) moved "Go to page" off the default surface into the overflow menu
("Go to page…" dialog) and pager long-press, because continuous scroll makes
jumping rarer. The masters were frozen before that de-scope was drawn, so
they still showed the field + pill. This amendment brings the design
standard back in line with the approved plan and the shipped presentation.

## Authority

- UX plan: reports/UX_FR16.md §4 (P2 — "Go to page": hidden by default).
- Evidence: reports/ACC_FR16.md §P1-F2 (built-app measurements).
- Order: deputy ruling exec-4c8e4e7e (logged in docs/ADVISORY_LOG.md).

## Validation (2026-12-04, design seat)

- Both SVGs parse as valid XML (`python3 xml.etree.ElementTree.parse`).
- `git diff` shows, per file: one added comment line, three removed
  elements (field `rect`, pill `rect`, "Go" `text`), one repositioned
  `text` ("of 12": x 268 → 196). No other rect/text/fill value touched.
- Not committed — left for the orchestrator to commit.
