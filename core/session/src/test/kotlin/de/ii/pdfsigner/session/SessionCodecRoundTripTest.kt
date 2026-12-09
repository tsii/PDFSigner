package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.StoredSession
import de.ii.pdfsigner.core.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Witness T11 — payload completeness: every model of the frozen DocState shape
 * round-trips byte-exactly through the PSSE codec (duty D-F6-session).
 */
class SessionCodecRoundTripTest {

    private val codec = PssCodec()

    @Test
    fun `full DocState round-trips exactly - every FieldValue variant, strokes, texts, placements`() {
        val state = fullState()

        val restored = codec.deserialize(codec.serialize(state))

        assertEquals(state, restored) // data-class deep equality over every member
    }

    @Test
    fun `legacy rotated-page raw placement survives byte-value identical without migration`() {
        // A pre-fix /Rotate 180 session stored raw user-space coordinates that are the
        // un-rotated visual mirror. The schema/codec must NOT silently rotate them: the
        // raw value survives exactly; the fixed app displays it mirrored and the user
        // must re-place (documented legacy behaviour, not a data migration).
        val legacyRaw = PdfPoint(411.976f, 300f)
        val legacy = SessionState(
            schemaVersion = SESSION_SCHEMA_VERSION,
            documentUri = Uri("content://legacy/fw4-r180.pdf"),
            doc = DocState(
                pageCount = 1,
                currentPage = 0,
                fieldValues = emptyMap(),
                inkStrokes = emptyList(),
                freeTexts = emptyList(),
                signaturePlacements = listOf(
                    SignaturePlacement(
                        page = 0,
                        position = legacyRaw,
                        scale = 1f,
                        rotationDegrees = 0f,
                    ),
                ),
            ),
        )

        val stored = codec.serialize(legacy)
        val restored = codec.deserialize(stored)

        assertEquals(SESSION_SCHEMA_VERSION, stored.schemaVersion)
        assertEquals(legacy, restored)
        assertEquals(legacyRaw, restored.doc.signaturePlacements.single().position)
        assertEquals(411.976f, restored.doc.signaturePlacements.single().position.x, 0f)
        assertEquals(300f, restored.doc.signaturePlacements.single().position.y, 0f)
    }

    @Test
    fun `empty fill content round-trips`() {
        val state = SessionState(
            schemaVersion = SESSION_SCHEMA_VERSION,
            documentUri = Uri("content://share/empty.pdf"),
            doc = DocState(1, 0, emptyMap(), emptyList(), emptyList(), emptyList()),
        )

        assertEquals(state, codec.deserialize(codec.serialize(state)))
    }

    @Test
    fun `arbitrary text round-trips - unicode, emoji, newlines, empty string`() {
        val state = SessionState(
            schemaVersion = SESSION_SCHEMA_VERSION,
            documentUri = Uri("content://x/%20space%2Fslash?query=ünïcödé#✓"),
            doc = DocState(
                1, 0,
                mapOf(
                    "empty" to FieldValue.Text(""),
                    "emoji" to FieldValue.Text("签名 🖊\nline2\ttab — ünïcödé"),
                    "weird.name[0]\$key" to FieldValue.Dropdown("opt\nwith\nnewlines"),
                ),
                emptyList(), emptyList(), emptyList(),
            ),
        )

        assertEquals(state, codec.deserialize(codec.serialize(state)))
    }

    @Test
    fun `floats round-trip bit-exactly - raw bits witness`() {
        val exotics = floatArrayOf(
            -0.0f, 0.0f, Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE,
            1.0E38f, -1.0E-38f, Float.NaN, -Float.NaN, 792.25f,
        )
        val stroke = InkStroke(
            page = 0,
            colorArgb = 0xFF000000.toInt(), // opaque black
            baseWidth = Float.NaN,
            points = exotics.map { StrokePoint(it, -it, it / 3.0f) },
        )

        val restored = codec.deserialize(
            codec.serialize(
                SessionState(
                    SESSION_SCHEMA_VERSION,
                    Uri("content://bits"),
                    DocState(1, 0, emptyMap(), listOf(stroke), emptyList(), emptyList()),
                ),
            ),
        )

        val restoredStroke = restored.doc.inkStrokes.single()
        // Data-class equals treats 0.0f == -0.0f and NaN == NaN as equal, so the
        // exactness witness compares raw bits — the codec must not normalize.
        for (i in exotics.indices) {
            val a = stroke.points[i]
            val b = restoredStroke.points[i]
            assertTrue("x[$i] bits", a.x.toRawBits() == b.x.toRawBits())
            assertTrue("y[$i] bits", a.y.toRawBits() == b.y.toRawBits())
            assertTrue("width[$i] bits", a.width.toRawBits() == b.width.toRawBits())
        }
        assertTrue("baseWidth bits", stroke.baseWidth.toRawBits() == restoredStroke.baseWidth.toRawBits())
    }

    @Test
    fun `serialization is deterministic - same state, same bytes`() {
        val state = fullState()

        val first = codec.serialize(state)
        val second = codec.serialize(state)

        assertTrue(first.payload.contentEquals(second.payload))
    }

    @Test(expected = SessionFormatException::class)
    fun `truncated payload is refused`() {
        val stored = codec.serialize(fullState())
        codec.deserialize(StoredSession(stored.schemaVersion, stored.payload.copyOfRange(0, 7)))
    }

    @Test(expected = SessionFormatException::class)
    fun `trailing garbage is refused`() {
        val stored = codec.serialize(fullState())
        codec.deserialize(StoredSession(stored.schemaVersion, stored.payload + byteArrayOf(0)))
    }

    private fun fullState(): SessionState = SessionState(
        schemaVersion = SESSION_SCHEMA_VERSION,
        documentUri = Uri("content://com.android.externalstorage.documents/document/primary%3ADownload%2Fcontract%20(2026).pdf"),
        doc = DocState(
            pageCount = 3,
            currentPage = 2,
            fieldValues = mapOf(
                "form1.person.firstName" to FieldValue.Text("Anneliese"),
                "form1.person.notes" to FieldValue.Text("line1\nline2 — ünïcödé ✓"),
                "form1.agree" to FieldValue.Checkbox(true),
                "form1.person.newsletter" to FieldValue.Checkbox(false),
                "form1.gender" to FieldValue.Radio("female"),
                "form1.country" to FieldValue.Dropdown("DE"),
            ),
            inkStrokes = listOf(
                InkStroke(
                    page = 0,
                    colorArgb = 0xFF0000FF.toInt(), // opaque blue
                    baseWidth = 2.5f,
                    points = listOf(
                        StrokePoint(10.0f, 20.0f, 3.1f),
                        StrokePoint(12.5f, 19.75f, 2.8f),
                        StrokePoint(15.0f, 18.9f, 2.2f),
                    ),
                ),
                InkStroke(
                    page = 2,
                    colorArgb = 0x80000000.toInt(), // translucent black
                    baseWidth = 0.75f,
                    points = listOf(
                        StrokePoint(100.5f, 0.25f, 0.75f),
                        StrokePoint(101.0f, 0.5f, 0.75f),
                    ),
                ),
            ),
            freeTexts = listOf(
                FreeTextItem(page = 1, text = "Free text\ntwo lines", fontSizePt = 11.5f, position = PdfPoint(72f, 720f), family = "Helvetica"),
                FreeTextItem(page = 1, text = "", fontSizePt = 0.01f, position = PdfPoint(0f, 0f)), // family = null (unresolved)
            ),
            signaturePlacements = listOf(
                SignaturePlacement(page = 2, position = PdfPoint(500.25f, 80.5f), scale = 1.0f, rotationDegrees = 0f),
                SignaturePlacement(page = 0, position = PdfPoint(-3.5f, 792f), scale = 2.75f, rotationDegrees = -135.5f),
            ),
        ),
    )
}
