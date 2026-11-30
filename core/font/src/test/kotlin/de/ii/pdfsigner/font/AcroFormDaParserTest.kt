package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.DeclaredFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DA-grammar coverage: valid, malformed, missing-size, zero-size, font-name-only (T6). */
class AcroFormDaParserTest {

    @Test
    fun `valid DA with Tf and rg colour`() {
        val r = AcroFormDaParser.parse("/Helv 12 Tf 0 0 0 rg")
        assertEquals("Helv", r.fontName)
        assertEquals(12f, r.sizePt!!, 0f)
        assertEquals(DaColor.Rgb(0f, 0f, 0f), r.fillColor)
        assertEquals(listOf("Tf", "rg"), r.operators)
        assertTrue(r.isWellFormed)
        assertEquals(DeclaredFont("Helv", 12f), r.toDeclaredFont())
    }

    @Test
    fun `valid DA with gray and cmyk fill colours, last colour wins`() {
        val r = AcroFormDaParser.parse("0.5 g /F1 10 Tf 0 0 0 1 k")
        assertEquals("F1", r.fontName)
        assertEquals(10f, r.sizePt!!, 0f)
        assertEquals(DaColor.Cmyk(0f, 0f, 0f, 1f), r.fillColor) // last non-stroking op wins
        assertEquals(listOf("g", "Tf", "k"), r.operators)
        assertTrue(r.isWellFormed)
    }

    @Test
    fun `later Tf wins`() {
        val r = AcroFormDaParser.parse("/F1 10 Tf /F2 11 Tf")
        assertEquals("F2", r.fontName)
        assertEquals(11f, r.sizePt!!, 0f)
        assertTrue(r.isWellFormed)
    }

    @Test
    fun `missing size operand keeps the declared name`() {
        val r = AcroFormDaParser.parse("/Helv Tf")
        assertEquals("Helv", r.fontName)
        assertNull(r.sizePt)
        assertFalse(r.isWellFormed) // grammar anomaly is recorded
        assertEquals(DeclaredFont("Helv", null), r.toDeclaredFont())
    }

    @Test
    fun `zero size is grammatically valid and parsed verbatim`() {
        val r = AcroFormDaParser.parse("/Helv 0 Tf")
        assertEquals("Helv", r.fontName)
        assertEquals(0f, r.sizePt!!, 0f)
        assertTrue(r.isWellFormed) // valid grammar; the auto-size marker is a stage concern
    }

    @Test
    fun `negative size is parsed verbatim`() {
        val r = AcroFormDaParser.parse("/Helv -3.5 Tf")
        assertEquals(-3.5f, r.sizePt!!, 0f)
        assertTrue(r.isWellFormed)
    }

    @Test
    fun `font-name-only without Tf declares nothing usable`() {
        val r = AcroFormDaParser.parse("/Helv")
        assertNull(r.fontName) // no Tf operator => no declared font usage
        assertNull(r.sizePt)
        assertNull(r.toDeclaredFont())
        assertFalse(r.isWellFormed) // trailing operand without an operator
    }

    @Test
    fun `malformed size operand yields no font and an issue`() {
        val r = AcroFormDaParser.parse("/F1 12x Tf")
        // "12x" tokenizes as number 12 + unknown keyword "x" (which flushes the operands)
        assertNull(r.fontName)
        assertFalse(r.isWellFormed)
        assertTrue(r.issues.isNotEmpty())
    }

    @Test
    fun `Tf without a name operand is rejected`() {
        val r = AcroFormDaParser.parse("12 Tf")
        assertNull(r.fontName)
        assertNull(r.sizePt)
        assertFalse(r.isWellFormed)
        assertTrue(r.issues.any { it.detail.startsWith("Tf expects 2 operands") })
    }

    @Test
    fun `malformed garbage DA never throws and records issues`() {
        val r = AcroFormDaParser.parse("(foo <bar> /F1 1 2 rg")
        assertFalse(r.isWellFormed)
        assertTrue(r.issues.any { it.detail.contains("unsupported token") })
        assertTrue(r.issues.any { it.detail.contains("rg expects 3") })
    }

    @Test
    fun `wrong colour arity records an issue and keeps no colour`() {
        val r = AcroFormDaParser.parse("1 2 rg")
        assertNull(r.fillColor)
        assertTrue(r.issues.any { it.detail == "rg expects 3 operand(s), got 2" })
    }

    @Test
    fun `BT ET q Q and other text-state operators are consumed silently`() {
        val r = AcroFormDaParser.parse("BT /Helv 10 Tf 1 1 1 rg ET")
        assertTrue(r.isWellFormed)
        assertEquals(listOf("BT", "Tf", "rg", "ET"), r.operators)
        assertEquals(DaColor.Rgb(1f, 1f, 1f), r.fillColor)
    }

    @Test
    fun `comments are skipped`() {
        val r = AcroFormDaParser.parse("/Helv % note\n 10 Tf")
        assertEquals("Helv", r.fontName)
        assertEquals(10f, r.sizePt!!, 0f)
        assertTrue(r.isWellFormed)
    }

    @Test
    fun `empty and blank DAs declare nothing`() {
        for (da in listOf("", "   ", "\n")) {
            val r = AcroFormDaParser.parse(da)
            assertNull(r.fontName)
            assertNull(r.sizePt)
            assertNull(r.toDeclaredFont())
            assertTrue(r.isWellFormed)
        }
    }

    @Test
    fun `stroking colour operators are legal but do not set the fill colour`() {
        val r = AcroFormDaParser.parse("1 G /F1 9 Tf 0 0 1 rg 1 0 0 0 K")
        assertTrue(r.isWellFormed)
        assertEquals(DaColor.Rgb(0f, 0f, 1f), r.fillColor) // rg, not G/K
        assertEquals(9f, r.sizePt!!, 0f)
    }

    @Test
    fun `name hex escapes are decoded`() {
        val r = AcroFormDaParser.parse("/A#20B 8 Tf")
        assertEquals("A B", r.fontName)
        assertEquals(8f, r.sizePt!!, 0f)
    }

    // ---- OW-16: a malformed/incomplete later Tf must not clobber an earlier valid one ----

    @Test
    fun `incomplete later Tf does not clobber the earlier complete declaration (OW-16)`() {
        val r = AcroFormDaParser.parse("/F1 10 Tf /F2 Tf")
        assertEquals("F1", r.fontName)
        assertEquals(10f, r.sizePt!!, 0f)
        assertFalse(r.isWellFormed)
        assertTrue(r.issues.any { it.detail.startsWith("Tf expects 2 operands") })
    }

    @Test
    fun `malformed-number later Tf does not clobber the earlier complete declaration (OW-16)`() {
        // "12x" tokenizes as 12 + unknown keyword "x", so this Tf arrives empty
        val r = AcroFormDaParser.parse("/F1 10 Tf 12x /F2 Tf")
        assertEquals("F1", r.fontName)
        assertEquals(10f, r.sizePt!!, 0f)
        assertFalse(r.isWellFormed)
    }

    @Test
    fun `an incomplete Tf before a complete one yields to the complete declaration`() {
        val r = AcroFormDaParser.parse("/Helv Tf /F1 10 Tf")
        assertEquals("F1", r.fontName)
        assertEquals(10f, r.sizePt!!, 0f)
    }
}
