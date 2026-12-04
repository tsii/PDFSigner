# BOARD C3 — OWED-F16-P3-LASTPAGE: acceptance of the last-page design decision

- Attempt `C3-BOARD-20261204T124307Z`, 2026-12-04 12:43–12:5x UTC. Seat: UI/UX acceptance board, fresh `my/China-GLM5.4`
  (author ≠ reviewer: not the author of `docs/design/LAST_PAGE_VARIANT_DECISION_2026-12-04.md` (Muse), of the F1+F3 repair, or of the
  master amendment). Product code read-only; nothing implemented, no master touched.
- Subject: the design decision `docs/design/LAST_PAGE_VARIANT_DECISION_2026-12-04.md` — ACCEPT the bottom-aligned last-page stop as the
  master's implicit end state, FREEZE no new variant; normative end-state rule: bottom outline at the divider ±1 dp, prior content
  undimmed, chrome = master. Muse's document is design input; this board issues the verdict.
- Evidence: `reports/ACC_FR16_ITER2.md` §Last page / F1; committed sheets `reports/acc_fr16_iter2/05`, `08`, `18` (31/31 sha256 OK against
  `SHA256SUMS`); custody renders `artifacts/acc_fr16_iter2/renders/A4_fit_light_jump_p6_last.png`, `B2_fit_dark_jump_p6_last.png` (1236 × 2748,
  1 dp = 3 px) and `facts.txt`; cross-checked against the accepted mid-document frames `A2` / `B1`; dim rule in source
  (`app/…/ui/document/DocumentSurface.kt` `drawPeepDim`, l. 727–757). All numbers below are this seat's own measurement of the raw renders.

## VERDICT: ACCEPT

Row **OWED-F16-P3-LASTPAGE closes as design-accepted — no code, no master amendment.** The decision (do not freeze an end-of-document
variant; adopt the written end-state rule) is sound, and the evidence frames conform to the rule in both themes. No mismatch, no P-finding.

## Rule vs. evidence (independent measurement, light `A4` / dark `B2`, "Page 6 of 6")

| Rule clause | Light A4 | Dark B2 | Result |
|---|---|---|---|
| Trigger `pageTop[N] > maxScrollY` | target 4289.4487 pt > max 4223.9766 pt; `scrollY = maxScrollY` (FACTS) | same | holds (deficit 65.47 pt = 45.31 dp) |
| Strip above last page = `pageTop[N] − maxScrollY` ± 1 dp | window top 88.0 → page 6 outline 133.0: **45.0 dp** (FACTS `readoutPageTopDp` 133.31 → 45.31) | same | **Δ ≤ 0.3 dp ✓** |
| Strip = document's own prior content, undimmed, normal colours | page 5 body 88.0–121.7 `#FFFFFF` (= page-6 body; ≠ 40 % peep blend `#FEFAFF`), its outline 122.0–124.0 `#CAC4D0`, inter-page gap 124.3–132.7 surface `#FEF7FF` (100 % of px) | page 5 `#FFFFFF`, outline `#49454F`, gap `#141218` | ✓ no blank band, no duplicated peep dim, no clipped outline (x = 1 / 200 / 411 dp columns identical) |
| No next-page peep band | no peep-blend colour in the window; 717.0+ = dock | same | ✓ |
| Last-page bottom outline at divider ± 1 dp | outline 715.7–717.0 ⊃ divider rows 716.0–717.0 | same | **offset 0.0 dp ✓** |
| Chrome = frozen master | A4 vs accepted A2: **pixel-identical (max Δ 0)** in status 0–24, divider, dock rows 1 and 3, nav; differences confined to the readout digits (bar x 94.7–100.3 × y 61.3–70.0; row 2 x 156.7–163.7 × y 798.3–809.3) | B2 vs B1: identical, same digit boxes | ✓ |
| Readout "Page N of N" in bar and dock row 2; prev enabled / next disabled | "Page 6 of 6" / "Go to page: 6 of 6" read on sheets `05` / `08`; FACTS `page=6/6`, `currentPage()=5` | same | ✓ (state per FACTS/ACC; disabled has no visual signature — N1) |

Whole-screen side-by-side done on `05` (light) and `08` (dark), plus the edge close-up `18`: the mid-document master cannot show this state
by construction; the end frame keeps every master element (window 0–412 × 88–716, divider, dock, bar) and differs from the master only in the
state variants already booked for this fixture (100 %, "of 6", no pill selected).

## Design assessment (why ACCEPT, not a variant)

1. **Forced geometry.** Without overscroll the clamp is the only possible rest; a frozen frame would re-describe arithmetic and constrain nothing.
2. **Content-dependent strip.** The remainder above the last page is `window − last page height` (0 … several hundred dp by page size, zoom,
   count). A frozen SVG would match only the 6×A4 fixture and invite false rejects; the parametric rule matches every document.
3. **Consistent with the master's vocabulary.** The master's only dim is the next-page peep (40 % over surface, bottom 38 dp); prior-page
   content is never dimmed anywhere on this surface (`drawPeepDim` dims pages *after* the current one only; "the last page has no peep").
   "Prior content undimmed" is therefore the existing rule applied, not a new element.
4. **Composition.** Last page fully lit for 581 of 628 dp, bottom flush with the divider, no blank band above the dock, no dead peep band —
   it reads unambiguously as the document end.

## Board notes (non-gating; for the ledger and future acceptance)

- **B1 — scope of the chrome clause.** "Readout Page N of N / next disabled" holds because the last page covers the window centre
  (582.7 dp ≥ 314 dp). A last page shorter than half the window (e.g. A4 landscape at fit-width ≈ 291 dp) rests at the same bottom-aligned
  position but reads N−1 under the centre-based current-page rule — that is **OWED-F16-P3-2 (board row C2)** and stays open there. This
  ACCEPT covers the end-state **composition** only; it neither accepts that readout behaviour nor may a future pass charge it to this rule.
- **B2 — degenerate case.** Single-page documents resting top-aligned is asserted from geometry (`scrollY ≥ 0`); no frame in this package
  evidences it. Non-gating.
- **B3 — wording.** The "34.2 dp" in the task/review text is the arithmetic page-N−1 portion (45.3 − 11.1 pitch gap); the measured page-N−1
  footprint is 88.0–124.0 dp (36.0 dp incl. outline AA). The normative figure is the total remainder above the last page top (45.3 ± 1 dp),
  which the evidence meets.
- **B4 — unchanged neighbours.** F6 (pager arrow ink `#000000`: light P3 token, dark P1, pre-existing) and N1 (no disabled tint) are visible
  in the same frames, are orthogonal to this decision, and remain booked where they are.
- Lapse clause noted: if the surface ever gains overscroll, this decision lapses and a real end variant must be designed.

## Closure

- C3 / OWED-F16-P3-LASTPAGE: **design-accepted, closed** (Muse: do not freeze; board: ACCEPT). No implementation, no master amendment, no
  follow-up owed from this row. B1 is a cross-reference to C2, not an open item of C3.
