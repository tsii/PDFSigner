# FR-11 Diagnosis — free-text commits ~20dp LEFT of the ghost (lane D, read-only)

## Root cause (CONFIRMED)
`AppGraph.freeTextFrameRectFor` (app/.../AppGraph.kt:1421–1438) sets `RectF.left = anchorX`,
but both S06 frame renderers inset their text by `FreeTextFrameMetrics.contentPaddingStart = 20.dp`
(ui/.../chrome/PlacementFrame.kt:230, applied at :268 `FreeTextItemFrame` and :311 `FreeTextPreviewFrame` ghost).
The committed browse overlay instead draws the text **directly at anchorX** with no leading padding
(app/.../PdfSignerApp.kt:424–445, `Modifier.offset(anchorX, topY)`).
`FreeTextPlacement`'s anchor is the text's left baseline (core FreeTextPlacement.kt:27–30), so the
frame origin must be `anchorX − 20dp`, not `anchorX`. `FreeTextFrameGeometry`'s own doc
("text starts at box x +20", master SVG x110−x90, FreeTextFrameGeometry.kt:26–27,60) states the
invariant the code violates. Caption-row and pt/dp causes are ruled out (vertical unchanged:
boxTopAboveBaselineDp AppGraph.kt:1437; single px→sp seam FR-9, AppGraph.kt:1414–1419).

## Geometry (density 3)
- ghost text left = frame.left + 60px = anchorX + 60px
- final text left = anchorX
- jump on Done = **20dp × density = 60px @ 3.0** (~70px @ 3.5), leftward only.

## FR-9 passed anyway — why (CONFIRMED, planner pt 5)
Shard A measured ghost BOX rect == re-activated item frame BOX rect
(reports/t14fr78910/SHARD_A_SUMMARY.md:19,45–48): both sides derive from the SAME
`freeTextFrameRectFor` seam, so they are equal by construction; the 20dp text-inset inside the
box was never compared (the browse text is black, outside the ghost filter). FR-9's PASS is
therefore orthogonal to (and hides) this defect.

## Planner's minimal fix — SAFE, closes the gap for BOTH flows
Change `freeTextFrameRectFor`: `left = anchorX − FreeTextFrameGeometry.PAD_LEADING_DP * density`
(one-line, keeps right/top/height). Then ghost box AND S06 frame box both move 20dp LEFT and the
text inside both stays at anchorX == committed browse text at anchorX. No jump, both flows
(fresh tap-placement and activated-existing — both feed from this one seam, AppGraph.kt:1452/1483).

Side effects checked — none blocking:
- **Drag/move**: hit rect (`freeTextFrameRectFor`+slop, AppGraph.kt:1142–1153, 1481–1491) moves with
  the box (text still inside it); release math is pure user-space deltas (`newAnchor = position +
  release − grab`, AppGraph.kt:1513–1520) — unaffected.
- **Export**: writes `item.position.x` verbatim (core/pdfbox StubDocStateExporter.kt:194 annotation
  rect, :249 baked content stream `newLineAtOffset(t.position.x, …)`) — export geometry unchanged.
- **FR-9/FR-7 witnesses**: compare ghost vs frame through the same seam (Fr78910HarnessTest.kt:82,
  FrGhostWitnessTest) → still equal; FR-7 window-clip test uses box rect (shift is 60px, clip handles).
- **Handle** (`drawHandle(0,0)`) rides the box — consistent with master.

## Alternative (only if a witness pins left==anchorX — none found today)
Paint-site shift: subtract 20dp in `FreeTextFrameOverlay` + `freeTextPreviewState.offsetX` only.
NOT recommended: diverges drawn frame from hit rect (violates OW-84, AppGraph.kt:1418–1420).
