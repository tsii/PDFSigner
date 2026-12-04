package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Placement render math (D-F3-store; OW-1): scale-1 identity, rotation direction,
 * width scaling, placed bounds and the T9 hand-over shape; plus the pinch anchor.
 */
class SignatureGeometryTest {

    private val signature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 3,
                points = listOf(StrokePoint(0f, 0f, 2f), StrokePoint(10f, 0f, 2f)),
                colorArgb = 0xFF1A1A1A.toInt(),
                baseWidth = 2f,
            ),
        ),
    )
    // Natural bounds: (−1, −1, 1, 11) in (left, bottom, top, right); centre (5, 0).

    private fun placement(x: Float, y: Float, scale: Float = 1f, rot: Float = 0f) =
        SignaturePlacement(page = 7, position = PdfPoint(x, y), scale = scale, rotationDegrees = rot)

    @Test
    fun scaleOneRendersAtCaptureSizeCentredOnPosition() {
        // OW-1: scale = 1.0 renders the captured geometry at exactly its capture-time
        // size, translated so the natural centre sits on the position.
        val p = placement(100f, 100f)
        val start = SignatureGeometry.mapPoint(StrokePoint(0f, 0f, 2f), signature, p)
        val end = SignatureGeometry.mapPoint(StrokePoint(10f, 0f, 2f), signature, p)
        assertEquals(95f, start.x, 1e-4f) // 100 + (0 − 5)
        assertEquals(100f, start.y, 1e-4f) // 100 + (0 − 0)
        assertEquals(105f, end.x, 1e-4f)
        assertEquals(100f, end.y, 1e-4f)
        assertEquals(2f, start.width, 0f) // widths untouched at natural size
    }

    @Test
    fun scaleMultipliesDistancesAndWidthsUniformly() {
        val p = placement(100f, 100f, scale = 2f)
        val start = SignatureGeometry.mapPoint(StrokePoint(0f, 0f, 2f), signature, p)
        val end = SignatureGeometry.mapPoint(StrokePoint(10f, 0f, 4f), signature, p)
        assertEquals(90f, start.x, 1e-4f) // 100 + 2·(0 − 5)
        assertEquals(4f, start.width, 1e-4f)
        assertEquals(8f, end.width, 1e-4f)
        assertEquals(20f, end.x - start.x, 1e-4f) // 2· the natural 10pt distance
    }

    @Test
    fun rotationIsClockwiseOnThePage() {
        val p = placement(100f, 100f, rot = 90f)
        // Point (10,0) sits 5pt right of the natural centre; 90° clockwise (y-up)
        // moves it 5pt DOWN.
        val end = SignatureGeometry.mapPoint(StrokePoint(10f, 0f, 2f), signature, p)
        assertEquals(100f, end.x, 1e-3f)
        assertEquals(95f, end.y, 1e-3f)
    }

    @Test
    fun placedBoundsIsNaturalBoundsTranslatedAtScaleOne() {
        val b = SignatureGeometry.placedBounds(signature, placement(100f, 100f))
        assertEquals(100f - 6f, b.left, 1e-4f)
        assertEquals(100f - 1f, b.bottom, 1e-4f)
        assertEquals(100f + 1f, b.top, 1e-4f)
        assertEquals(100f + 6f, b.right, 1e-4f)
    }

    @Test
    fun placedBoundsSwapsExtentsUnderQuarterTurn() {
        // Natural box is 12 wide × 2 tall; 90° rotation → 2 wide × 12 tall about the centre.
        val b = SignatureGeometry.placedBounds(signature, placement(100f, 100f, rot = 90f))
        assertEquals(2f, b.width, 1e-3f)
        assertEquals(12f, b.height, 1e-3f)
        assertEquals(100f, (b.left + b.right) / 2f, 1e-3f)
        assertEquals(100f, (b.bottom + b.top) / 2f, 1e-3f)
    }

    @Test
    fun placedStrokesAreExportReadyForT9() {
        val strokes = SignatureGeometry.placedStrokes(signature, placement(100f, 100f, scale = 2f))
        assertEquals(1, strokes.size)
        val s = strokes.single()
        assertEquals(7, s.page) // re-stamped onto the placement's page
        assertEquals(0xFF1A1A1A.toInt(), s.colorArgb) // colour preserved
        assertEquals(4f, s.baseWidth, 1e-4f) // base width scales with the placement
        assertEquals(90f, s.points[0].x, 1e-4f)  // 100 + 2·(0 − 5)
        assertEquals(4f, s.points[0].width, 1e-4f)
    }

    @Test
    fun anchoredPositionKeepsTheInkUnderTheFocusFixed() {
        // θ = 0 collapse: c' = f − (s'/s)·(f − c).
        val p = placement(100f, 100f)
        val focus = PdfPoint(110f, 90f)
        val c = SignatureGeometry.anchoredPosition(signature, p, newScale = 2f, focus = focus)
        assertEquals(90f, c.x, 1e-4f) // 110 − 2·(110 − 100)
        assertEquals(110f, c.y, 1e-4f) // 90 − 2·(90 − 100)
        // Focus on the centre: the centre stays.
        val centre = SignatureGeometry.anchoredPosition(signature, p, 3f, p.position)
        assertEquals(p.position, centre)
    }

    @Test
    fun anchoredPositionIsRotationCoherent() {
        val p = placement(100f, 100f, rot = 90f)
        val focus = PdfPoint(120f, 80f)
        val newScale = 2f
        val c = SignatureGeometry.anchoredPosition(signature, p, newScale, focus)
        // Round-trip property: the ink point under the focus before the rescale maps
        // back onto the focus after it — for ANY rotation.
        // inverse map (old): pf = c0 + R(−θ)·(focus − c)/s
        val c0 = signature.naturalCenter
        val rad = Math.toRadians(p.rotationDegrees.toDouble())
        val cos = kotlin.math.cos(rad).toFloat()
        val sin = kotlin.math.sin(rad).toFloat()
        val fx = focus.x - p.position.x
        val fy = focus.y - p.position.y
        val pfX = c0.x + (cos * fx - sin * fy) / p.scale
        val pfY = c0.y + (sin * fx + cos * fy) / p.scale
        // forward map (new): f' = c' + s'·R(θ)·(pf − c0)
        val ddx = pfX - c0.x
        val ddy = pfY - c0.y
        val mappedX = c.x + newScale * (cos * ddx + sin * ddy)
        val mappedY = c.y + newScale * (-sin * ddx + cos * ddy)
        assertEquals(focus.x, mappedX, 1e-3f)
        assertEquals(focus.y, mappedY, 1e-3f)
    }

    @Test
    fun zeroRotationAndUnitScaleMapIsAPureTranslation() {
        val p = placement(50f, 60f)
        for (pt in signature.strokes.flatMap { it.points }) {
            val mapped = SignatureGeometry.mapPoint(pt, signature, p)
            assertEquals(pt.x + 45f, mapped.x, 1e-4f) // 50 − 5 offset
            assertEquals(pt.y + 60f, mapped.y, 1e-4f)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun inkBoundsRejectsEmptyInk() {
        SignatureGeometry.inkBounds(emptyList())
    }

    @Test
    fun nonZeroMediaBoxOriginStyleGeometryIsUnaffected() {
        // OW-13 spirit: the placement math is page-local user space; a signature saved on
        // a page with a non-zero MediaBox origin places identically relative to its
        // position — no origin ever enters the math.
        val shifted = signature.copy(
            strokes = signature.strokes.map { s ->
                s.copy(points = s.points.map { StrokePoint(it.x + 36f, it.y + 24f, it.width) })
            },
            naturalBounds = PdfRect(35f, 23f, 25f, 47f),
        )
        val p = placement(100f, 100f)
        val a = SignatureGeometry.placedBounds(signature, p)
        val b = SignatureGeometry.placedBounds(shifted, p)
        assertEquals(a, b)
    }

    // ------------------------------------------------------ FR-17: auto placement anchor

    @Test
    fun autoPlacementPointIsThePageMiddleOfTheBottomThird() {
        // A4, zero origin (595.276 × 841.89): x = the page's horizontal middle; y = the
        // middle of the bottom-third band (0 .. 841.89/3), i.e. one sixth of the height.
        val a4 = SignatureGeometry.autoPlacementPoint(PdfRect(0f, 0f, 841.89f, 595.276f))
        assertEquals(595.276f / 2f, a4.x, 1e-4f)
        assertEquals(841.89f / 6f, a4.y, 1e-4f)
        // The three page-relative relations of the client's wording, made explicit:
        // centred horizontally, inside the bottom third, at that band's middle.
        assertEquals(a4.x - 0f, 595.276f - a4.x, 1e-3f)
        assertTrue(a4.y < 841.89f / 3f)
        assertEquals(841.89f / 3f / 2f, a4.y, 1e-4f)
        // Landscape and square pages follow the same rule (no orientation special case).
        assertEquals(PdfPoint(421f, 46.5f), SignatureGeometry.autoPlacementPoint(PdfRect(0f, 0f, 279f, 842f)))
        assertEquals(PdfPoint(50f, 50f / 3f), SignatureGeometry.autoPlacementPoint(PdfRect(0f, 0f, 100f, 100f)))
    }

    @Test
    fun autoPlacementPointHonoursANonZeroMediaBoxOrigin() {
        // MediaBox (50, 20) .. (120, 150): 70 × 130 — the anchor is page-relative.
        val p = SignatureGeometry.autoPlacementPoint(PdfRect(50f, 20f, 150f, 120f))
        assertEquals(85f, p.x, 1e-4f) // 50 + 70 / 2
        assertEquals(20f + 130f / 6f, p.y, 1e-4f)
    }

    @Test
    fun autoPlacedInkIsCentredInTheBottomThirdBand() {
        // The anchor is the ink's natural centre: at scale 1 the placed bounds are
        // centred on it, so the signature sits centred in the page's bottom third —
        // for every page shape (the test ink is 12 × 2 pt, natural centre (5, 0)).
        for (mediaBox in listOf(
            PdfRect(0f, 0f, 841.89f, 595.276f), // A4 portrait
            PdfRect(0f, 0f, 419.53f, 595.28f), // A5 portrait
            PdfRect(36f, 18f, 306f, 468f), // non-zero origin, 432 × 288
        )) {
            val anchor = SignatureGeometry.autoPlacementPoint(mediaBox)
            val bounds = SignatureGeometry.placedBounds(signature, SignaturePlacement(0, anchor, 1f, 0f))
            val cx = (bounds.left + bounds.right) / 2f
            val cy = (bounds.bottom + bounds.top) / 2f
            assertEquals("horizontally centred on $mediaBox", anchor.x, cx, 1e-3f)
            assertEquals(anchor.x, (mediaBox.left + mediaBox.right) / 2f, 1e-3f)
            assertEquals("at the middle of the bottom-third band", anchor.y, cy, 1e-3f)
            val bandTop = mediaBox.bottom + mediaBox.height / 3f
            assertTrue("ink inside the bottom third: $bounds vs $mediaBox", bounds.bottom >= mediaBox.bottom && bounds.top <= bandTop)
        }
    }
}
