package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri
import de.ii.pdfsigner.core.StoredSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * OW-48/OW-49 (T13 reader-hardening patch): malformed payload input must fail as
 * the sealed [SessionFormatException] — never as an unrelated runtime exception —
 * and counts are bounded against the remaining payload bytes so crafted input can
 * never drive huge preallocations (OOM path).
 */
class ReaderHardeningTest {

    private val codec = PssCodec()

    private fun minimalState(): de.ii.pdfsigner.core.SessionState =
        de.ii.pdfsigner.core.SessionState(
            schemaVersion = de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION,
            documentUri = Uri("content://t13/doc.pdf"),
            doc = DocState(
                pageCount = 1,
                currentPage = 0,
                fieldValues = emptyMap(),
                inkStrokes = listOf(
                    InkStroke(
                        page = 0,
                        points = listOf(StrokePoint(1f, 2f, 3f), StrokePoint(4f, 5f, 6f)),
                        colorArgb = 0xFF000000.toInt(),
                        baseWidth = 2f,
                    ),
                ),
                freeTexts = listOf(
                    FreeTextItem(page = 0, text = "witness", fontSizePt = 12f, position = PdfPoint(1f, 1f), family = null),
                ),
                signaturePlacements = listOf(SignaturePlacement(page = 0, position = PdfPoint(2f, 2f), scale = 1f, rotationDegrees = 0f)),
            ),
        )

    /** Serialized payload bytes with the envelope handled by the test caller. */
    private fun serializedPayload(): ByteArray = codec.serialize(minimalState()).payload

    /** Rebuilds a StoredSession with a mutated copy of the payload. */
    private fun storedWithPayloadMutation(mutate: (ByteArray) -> ByteArray): StoredSession {
        val original = serializedPayload()
        return StoredSession(
            schemaVersion = de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION,
            payload = mutate(original),
        )
    }

    @Test
    fun `OW-48 - negative string length fails as SessionFormatException`() {
        // Locate the documentUri string's length prefix (payload start: [int len]).
        val payload = serializedPayload()
        // Corrupt the FIRST string length (documentUri) into a negative value.
        payload[0] = 0xFF.toByte()
        payload[1] = 0xFF.toByte()
        payload[2] = 0xFF.toByte()
        payload[3] = 0xFF.toByte()
        try {
            codec.deserialize(
                StoredSession(
                    schemaVersion = de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION,
                    payload = payload,
                ),
            )
            fail("a negative string length must be refused")
        } catch (expected: SessionFormatException) {
            assertTrue(expected.message!!.contains("negative string length"))
        }
    }

    @Test
    fun `OW-49 - a count exceeding the remaining bytes is refused (no OOM preallocation)`() {
        // Craft the smallest corrupt input that still starts like a real payload:
        // take a real one and blow up the inkStrokes count far beyond the payload size.
        val payload = serializedPayload()
        // find the stroke count: it follows pageCount + currentPage ints (after uri string).
        var pos = 0
        fun readInt(b: ByteArray, at: Int): Int =
            ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or
                ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)
        // Payload v2: marker(4) + version(4) + documentUri string + pageCount + currentPage.
        val uriLen = readInt(payload, 8)
        pos = 12 + uriLen + 4 + 4 // marker+version+string + pageCount + currentPage
        assertEquals(0, readInt(payload, pos)) // sanity: fieldValues count (empty)
        val strokeCountAt = pos + 4
        assertEquals(1, readInt(payload, strokeCountAt)) // sanity: exactly one stroke

        val mutated = payload.copyOf()
        // 0x7FFFFFFF elements claim ~2 GiB of preallocation — must be refused BEFORE any.
        mutated[strokeCountAt] = 0x7F.toByte()
        mutated[strokeCountAt + 1] = 0xFF.toByte()
        mutated[strokeCountAt + 2] = 0xFF.toByte()
        mutated[strokeCountAt + 3] = 0xFF.toByte()
        try {
            codec.deserialize(
                StoredSession(
                    schemaVersion = de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION,
                    payload = mutated,
                ),
            )
            fail("a count beyond the remaining bytes must be refused")
        } catch (expected: SessionFormatException) {
            assertTrue(expected.message!!.contains("exceeds remaining"))
        }
    }

    @Test
    fun `round trip stays green after the hardening (no false refusals)`() {
        val state = minimalState()
        val stored = codec.serialize(state)
        val loaded = codec.deserialize(stored)
        assertEquals(state, loaded)
    }
}
