package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * OW-1 natural-size math + capture validation (D-F3-store): the natural size is the
 * saved signature's own capture-time ink bounding box — the reference `scale = 1.0`
 * renders at (pinned in the `SignaturePlacement` contract KDoc).
 */
class SavedSignatureTest {

    private fun stroke(vararg xy: Float, width: Float = 2f) =
        InkStroke(
            page = 0,
            points = xy.toList().chunked(2).map { StrokePoint(it[0], it[1], width) },
            colorArgb = 0xFF1A1A1A.toInt(),
            baseWidth = width,
        )

    @Test
    fun naturalBoundsIsTheCaptureTimeInkBoundingBox() {
        // Points (0,0) w2 and (10,0) w4: round-cap extents x ∈ [−1, 12], y ∈ [−2, 2].
        val signature = SavedSignature.capture(
            listOf(
                stroke(0f, 0f, 10f, 0f).copy(
                    points = listOf(StrokePoint(0f, 0f, 2f), StrokePoint(10f, 0f, 4f)),
                ),
            ),
        )
        val b = signature.naturalBounds
        assertEquals(-1f, b.left, 0f)
        assertEquals(-2f, b.bottom, 0f)
        assertEquals(2f, b.top, 0f)
        assertEquals(12f, b.right, 0f)
        // Natural centre: the anchor a placement's position sits on.
        assertEquals(5.5f, signature.naturalCenter.x, 0f)
        assertEquals(0f, signature.naturalCenter.y, 0f)
    }

    @Test
    fun naturalBoundsSpansAllStrokes() {
        val signature = SavedSignature.capture(
            listOf(
                stroke(0f, 0f, 10f, 0f),
                stroke(4f, 6f, 20f, 6f),
            ),
        )
        val b = signature.naturalBounds
        assertEquals(-1f, b.left, 0f)
        assertEquals(-1f, b.bottom, 0f)
        assertEquals(7f, b.top, 0f)   // 6 + half of width 2
        assertEquals(21f, b.right, 0f)
    }

    @Test
    fun captureTakesGeometryExactlyAsCommitted() {
        val strokes = listOf(stroke(0f, 0f, 10f, 10f))
        val signature = SavedSignature.capture(strokes)
        assertEquals(strokes, signature.strokes)
    }

    @Test
    fun captureRejectsEmptyAndInvisibleStrokes() {
        assertThrows(IllegalArgumentException::class.java) { SavedSignature.capture(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) {
            SavedSignature.capture(listOf(stroke(5f, 5f)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            // Two points, but identical → degenerate (zero-area) ink is still visible
            // as a dot: width expands it, so this stays legal. Assert degenerate bounds
            // rejection instead via a hand-built zero-extent bounds.
            SavedSignature(listOf(stroke(5f, 5f, 5f, 5f)), de.ii.pdfsigner.core.PdfRect(0f, 0f, 0f, 0f))
        }
    }
}
