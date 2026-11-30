package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.font.SurroundingTextRuns
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * T7 — export/session readiness of the free-text model (D-F4-freetext, brief item 4):
 * the placement's payload has NO gaps — everything the T11 session schema and the T9
 * annotation embedding need (text, size, position, page, family, stage, evidence,
 * override) survives a serialize → deserialize round-trip byte-for-byte.
 *
 * The codec below is deliberately TEST-ONLY: the concrete session format is owned by
 * the session lane (the frozen `SessionStore` contract keeps core dependency-free).
 * What it proves is completeness — that nothing in [FreeTextPlacement] is
 * non-streamable state (closures, engine references, unrecorded derivations).
 */
class FreeTextPlacementRoundTripTest {

    /** Test codec: pipe-separated fields with backslash escaping. */
    private object TestCodec {
        fun encode(p: FreeTextPlacement): String = listOf(
            p.item.page.toString(),
            esc(p.item.text),
            p.item.fontSizePt.toString(),
            p.item.position.x.toString(),
            p.item.position.y.toString(),
            esc(p.family ?: ""),
            p.defaultSizePt.toString(),
            p.defaultStage.name,
            esc(p.defaultEvidence),
            p.userSizePt?.toString() ?: "",
        ).joinToString("|")

        fun decode(s: String): FreeTextPlacement {
            val f = s.split("|").map(::unesc)
            return FreeTextPlacement(
                item = de.ii.pdfsigner.core.FreeTextItem(
                    page = f[0].toInt(),
                    text = f[1],
                    fontSizePt = f[2].toFloat(),
                    position = PdfPoint(f[3].toFloat(), f[4].toFloat()),
                    family = f[5].ifEmpty { null }, // OW-55: the face rides the contract item too
                ),
                family = f[5].ifEmpty { null },
                defaultSizePt = f[6].toFloat(),
                defaultStage = ResolutionStage.valueOf(f[7]),
                defaultEvidence = f[8],
                userSizePt = f[9].ifEmpty { null }?.toFloat(),
            )
        }

        private fun esc(s: String) =
            s.replace("\\", "\\\\").replace("|", "\\p").replace("\n", "\\n")

        private fun unesc(s: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        '\\' -> out.append('\\')
                        'p' -> out.append('|')
                        'n' -> out.append('\n')
                        else -> out.append(c)
                    }
                    i += 2
                } else {
                    out.append(c)
                    i++
                }
            }
            return out.toString()
        }
    }

    private fun placement(
        text: String,
        userSize: Float?,
    ): FreeTextPlacement {
        val defaults = FreeTextDefaults(
            surrounding = SurroundingTextRuns { _ -> emptyList() },
        )
        var p = FreeTextEngine(defaults).place(2, PdfPoint(111.5f, 222.25f))
        p = FreeTextEngine(defaults).commitText(p, text)
        return if (userSize != null) FreeTextEngine(defaults).resize(p, userSize) else p
    }

    @Test
    fun `round-trip preserves every field - default in use`() {
        val p = placement("typed|text", userSize = null)
        val back = TestCodec.decode(TestCodec.encode(p))
        assertEquals(p, back)
    }

    @Test
    fun `round-trip preserves every field - override in use`() {
        val p = placement("second\nline", userSize = 17.5f)
        val back = TestCodec.decode(TestCodec.encode(p))
        assertEquals(p, back)
        assertEquals(17.5f, back.userSizePt!!, 0f)
        assertEquals(17.5f, back.item.fontSizePt, 0f)
    }

    @Test
    fun `adversarial content survives - delimiters, escapes, unicode, evidence pipes`() {
        val p = placement("a|b\\c\nd é 世", userSize = 9f)
        val back = TestCodec.decode(TestCodec.encode(p))
        assertEquals("a|b\\c\nd é 世", back.item.text)
        assertEquals(p.defaultEvidence, back.defaultEvidence)
        assertEquals(p, back)
    }

    @Test
    fun `moved placements round-trip - the move adds no payload gap`() {
        // FTMOVE: position was already a codec field (place persists it), so a moved
        // placement survives serialize → deserialize byte-for-byte like any other —
        // the move seam adds NO new non-streamable state.
        val defaults = FreeTextDefaults(
            surrounding = SurroundingTextRuns { _ -> emptyList() },
        )
        val engine = FreeTextEngine(defaults)
        val moved = engine.move(
            engine.resize(engine.commitText(engine.place(1, PdfPoint(111.5f, 222.25f)), "moved"), 17.5f),
            PdfPoint(9.75f, 8.5f),
        )
        val back = TestCodec.decode(TestCodec.encode(moved))
        assertEquals(moved, back)
        assertEquals(PdfPoint(9.75f, 8.5f), back.item.position) // the NEW anchor survives
        assertEquals(17.5f, back.userSizePt!!, 0f) // override still rides the payload
    }

    @Test
    fun `the contract item alone carries all T9 export inputs`() {
        // T9 consumes the bare FreeTextItem (D-F5-export-form): text, size, position,
        // page — and, since OW-55, the resolved family; the stage/evidence still ride
        // the placement, and nothing is derivable ONLY from engine state (completeness
        // for an out-of-process exporter).
        val p = placement("export me", userSize = null)
        val item = TestCodec.decode(TestCodec.encode(p)).item
        assertEquals(2, item.page)
        assertEquals("export me", item.text)
        assertEquals(12f, item.fontSizePt, 0f)
        assertEquals(PdfPoint(111.5f, 222.25f), item.position)
        assertEquals(p.family, item.family)
    }
}
