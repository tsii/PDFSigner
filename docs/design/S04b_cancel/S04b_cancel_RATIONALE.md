# S04b_cancel rationale (amended master)

Design seat only. No acceptance, review, or validation judgement is expressed here.

1. Amendment to accepted S04b (portrait 412x916 + landscape 916x412, light + dark); frame, handles, hint, sheet geometry, fonts and fills otherwise pixel-true to S04b.
2. Authorization: planner-approved L0, chain exec-9cd04a49; client feature request FR-4 (visible Cancel in signature placement, returning to browse like Pen/Text).
3. Change: Cancel pill added to the S04b action row in the S03 idiom — outlined pill h48 rx24, secondary-outline stroke, primary 15sp medium label; Delete keeps its accepted outlined style; Done keeps its filled primary style.
4. Portrait pill math: row 24..388 = 364 wide; 113 + 12 + 114 + 12 + 113; Cancel x24, Delete x149, Done x275; y736 h48; each pill >= 48 dp tall.
5. Landscape: two-column row replaced by three full-width stacked pills (x592 w292; Cancel y204, Delete y264, Done y324; 12 gaps; ends y372, caption y382 untouched).
6. Behaviour: Cancel aborts placement and returns to browse without committing; Delete/Done semantics unchanged.
7. Idiom sources: S03 Pen sheet (Cancel outlined + Done filled, same h48/rx24/type); S06 editor sheet (cancel-to-browse affordance next to the commit action).
8. Precedent: S07a-style amendment set; accepted S04b files untouched.
