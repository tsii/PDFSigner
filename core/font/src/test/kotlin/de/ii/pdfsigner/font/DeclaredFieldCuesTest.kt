package de.ii.pdfsigner.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Border/Q dict-cue capture (declared field properties, T6 stage 1). */
class DeclaredFieldCuesTest {

    @Test
    fun `Border array maps to radius and width`() {
        val cues = DeclaredFieldCues.fromDictValues(border = listOf(2f, 0.5f, 3f), q = null)
        assertEquals(2f, cues.cornerRadiusPt!!, 0f)
        assertEquals(0.5f, cues.borderWidthPt!!, 0f)
        assertNull(cues.quadding)
    }

    @Test
    fun `Q entry maps to quadding`() {
        assertEquals(FieldQuadding.LEFT, DeclaredFieldCues.fromDictValues(null, 0).quadding)
        assertEquals(FieldQuadding.CENTER, DeclaredFieldCues.fromDictValues(null, 1).quadding)
        assertEquals(FieldQuadding.RIGHT, DeclaredFieldCues.fromDictValues(null, 2).quadding)
    }

    @Test
    fun `absent and out-of-range values stay null (lenient)`() {
        val cues = DeclaredFieldCues.fromDictValues(border = null, q = 5)
        assertNull(cues.cornerRadiusPt)
        assertNull(cues.borderWidthPt)
        assertNull(cues.quadding)
    }

    @Test
    fun `short Border array yields only the declared components`() {
        val cues = DeclaredFieldCues.fromDictValues(border = listOf(0f), q = 1)
        assertEquals(0f, cues.cornerRadiusPt!!, 0f)
        assertNull(cues.borderWidthPt)
        assertEquals(FieldQuadding.CENTER, cues.quadding)
    }
}
