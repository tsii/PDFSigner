package de.ii.pdfsigner.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * FR-14: the reading order behind the Previous/Next stepper — pages ascending,
 * topmost first (PDF user space, y grows upward), then leftmost first.
 */
class FieldNavOrderTest {

    private fun step(page: Int, left: Float, top: Float) = FieldStep(page, left, top)

    @Test
    fun `fields are ordered page ascending, top to bottom, left to right`() {
        val ordered = fieldReadingOrder(
            listOf(
                step(1, 100f, 700f),
                step(0, 200f, 300f),
                step(0, 60f, 300f),
                step(0, 400f, 900f),
            ),
        )
        // Page 0 top first, then left of the same row, then page 1.
        assertEquals(
            listOf(step(0, 400f, 900f), step(0, 60f, 300f), step(0, 200f, 300f), step(1, 100f, 700f)),
            ordered,
        )
    }

    @Test
    fun `same top on the same page is ordered left to right`() {
        val ordered = fieldReadingOrder(
            listOf(step(0, 300f, 500f), step(0, 40f, 500f), step(0, 190f, 500f)),
        )
        assertEquals(40f, ordered[0].left, 0f)
        assertEquals(190f, ordered[1].left, 0f)
        assertEquals(300f, ordered[2].left, 0f)
    }

    @Test
    fun `higher top sorts before lower top on the same page`() {
        val ordered = fieldReadingOrder(
            listOf(step(0, 60f, 100f), step(0, 60f, 800f)),
        )
        assertEquals(800f, ordered[0].top, 0f)
        assertEquals(100f, ordered[1].top, 0f)
    }

    @Test
    fun `widget on an indeterminable page (-1) sorts last`() {
        val ordered = fieldReadingOrder(
            listOf(step(-1, 100f, 900f), step(0, 100f, 100f)),
        )
        assertEquals(0, ordered[0].pageIndex)
        assertEquals(-1, ordered[1].pageIndex)
    }

    @Test
    fun `empty input yields an empty order`() {
        assertEquals(emptyList<FieldStep>(), fieldReadingOrder(emptyList()))
    }
}
