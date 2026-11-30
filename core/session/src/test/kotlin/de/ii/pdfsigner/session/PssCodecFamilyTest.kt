package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.StoredSession
import de.ii.pdfsigner.core.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Witness OW-55/OW-56 — the additive `FreeTextItem.family` on the frozen contract
 * (wallclock ruling 2026-11-30, Option A):
 *
 * - the family field round-trips through the PSSE payload (non-null AND null);
 * - the payload format version is codec-internal: the payload starts with the
 *   "PSVF" marker + version, while the ENVELOPE's schema version stays
 *   [SESSION_SCHEMA_VERSION] (no bump — the ruling);
 * - LEGACY pre-family payloads (no marker, family-less free-text records) still
 *   decode through the migration/load path with `family = null` — the existing
 *   fallback — and a re-save upgrades them to the current payload format.
 */
class PssCodecFamilyTest {

    private val codec = PssCodec()

    private fun state(vararg freeTexts: FreeTextItem): SessionState = SessionState(
        schemaVersion = SESSION_SCHEMA_VERSION,
        documentUri = Uri("content://family/witness.pdf"),
        doc = DocState(1, 0, emptyMap(), emptyList(), freeTexts.toList(), emptyList()),
    )

    @Test
    fun `family round-trips - resolved face and unresolved null both survive`() {
        val original = state(
            FreeTextItem(0, "with family", 11f, PdfPoint(10f, 20f), family = "Helvetica"),
            FreeTextItem(0, "without family", 12f, PdfPoint(30f, 40f)), // family = null
        )

        val restored = codec.deserialize(codec.serialize(original))

        assertEquals(original, restored) // deep equality includes family
        assertEquals("Helvetica", restored.doc.freeTexts[0].family)
        assertNull(restored.doc.freeTexts[1].family)
    }

    @Test
    fun `payload starts with the codec-internal marker and version - envelope version stays 1`() {
        val stored = codec.serialize(state())

        // Codec-internal payload format version (PSVF marker + int32 version)...
        val head = stored.payload.copyOfRange(0, 8)
        assertTrue(
            "payload must start with the PSVF marker",
            PssCodec.PSSE_PAYLOAD_MARKER.contentEquals(head.copyOfRange(0, 4)),
        )
        val version = ((head[4].toInt() and 0xFF) shl 24) or
            ((head[5].toInt() and 0xFF) shl 16) or
            ((head[6].toInt() and 0xFF) shl 8) or
            (head[7].toInt() and 0xFF)
        assertEquals(PssCodec.PSSE_PAYLOAD_VERSION, version)
        // ...while the envelope's schema version is NOT bumped (wallclock ruling).
        assertEquals(SESSION_SCHEMA_VERSION, stored.schemaVersion)
    }

    @Test
    fun `legacy pre-family payload decodes with family null - the existing fallback`() {
        val legacy = legacyPayload(
            freeTexts = listOf(
                FreeTextItem(0, "typed before OW-55", 12f, PdfPoint(72f, 720f)),
            ),
        )

        val restored = codec.deserialize(StoredSession(SESSION_SCHEMA_VERSION, legacy))

        assertEquals(1, restored.doc.freeTexts.size)
        assertEquals("typed before OW-55", restored.doc.freeTexts[0].text)
        assertEquals(12f, restored.doc.freeTexts[0].fontSizePt, 0f)
        assertEquals(PdfPoint(72f, 720f), restored.doc.freeTexts[0].position)
        assertNull("legacy items load unresolved (null) — consumers keep their fallback", restored.doc.freeTexts[0].family)
    }

    @Test
    fun `legacy payload loads through the store and a re-save upgrades the format`() {
        val storage = InMemorySessionStorage()
        val legacy = legacyPayload(
            freeTexts = listOf(FreeTextItem(0, "legacy note", 11f, PdfPoint(1f, 2f))),
        )
        storage.write(envelope(SESSION_SCHEMA_VERSION, legacy))

        // The migration/load path: an old persisted WIP still opens (never wiped/refused).
        val loaded = (SessionStoreImpl(storage).loadResult() as LoadResult.Loaded).state
        assertEquals("legacy note", loaded.doc.freeTexts.single().text)
        assertNull(loaded.doc.freeTexts.single().family)

        // Re-opened documents stay editable: the next save writes the CURRENT payload
        // format (lazy upgrade) without touching the schema version.
        SessionStoreImpl(storage).save(loaded)
        val bytes = storage.read()!!
        val payload = bytes.copyOfRange(8, bytes.size)
        assertTrue(
            "re-saved payload must be in the current (family-carrying) format",
            PssCodec.PSSE_PAYLOAD_MARKER.contentEquals(payload.copyOfRange(0, 4)),
        )
        val reloaded = (SessionStoreImpl(storage).loadResult() as LoadResult.Loaded).state
        assertEquals(loaded, reloaded)
        assertNull(reloaded.doc.freeTexts.single().family)
    }

    @Test
    fun `payload with an unknown newer format version is refused - never guessed`() {
        val payload = PssCodec.PSSE_PAYLOAD_MARKER + intBytes(PssCodec.PSSE_PAYLOAD_VERSION + 1)

        try {
            codec.deserialize(StoredSession(SESSION_SCHEMA_VERSION, payload))
            throw AssertionError("a newer payload format must be refused")
        } catch (expected: SessionFormatException) {
            assertTrue(expected.message!!.contains("newer than this codec"))
        }
    }

    // ---- legacy-format helpers (the pre-OW-55 payload, byte-for-byte) ----------------

    /** The v1 payload exactly as PssCodec wrote it before the family field existed. */
    private fun legacyPayload(uri: String = "content://family/legacy.pdf", freeTexts: List<FreeTextItem>): ByteArray {
        val s = LegacySink()
        s.string(uri)
        s.int(1) // pageCount
        s.int(0) // currentPage
        s.int(0) // fieldValues
        s.int(0) // inkStrokes
        s.int(freeTexts.size)
        for (t in freeTexts) {
            s.int(t.page)
            s.string(t.text)
            s.float(t.fontSizePt)
            s.float(t.position.x)
            s.float(t.position.y)
            // no family bytes — that is the point
        }
        s.int(0) // signaturePlacements
        return s.bytes()
    }

    /** The store envelope: magic "PSSE" + int32 schema version + payload (KDoc, SessionStoreImpl). */
    private fun envelope(schemaVersion: Int, payload: ByteArray): ByteArray {
        val out = ByteArray(8 + payload.size)
        byteArrayOf(0x50, 0x53, 0x53, 0x45).copyInto(out, 0)
        intBytes(schemaVersion).copyInto(out, 4)
        payload.copyInto(out, 8)
        return out
    }

    private fun intBytes(v: Int): ByteArray = byteArrayOf(
        (v ushr 24).toByte(),
        (v ushr 16).toByte(),
        (v ushr 8).toByte(),
        v.toByte(),
    )

    private class LegacySink {
        private val b = ByteArrayOutputStream()

        fun bytes(): ByteArray = b.toByteArray()

        fun int(v: Int) {
            b.write(v ushr 24)
            b.write(v ushr 16)
            b.write(v ushr 8)
            b.write(v)
        }

        fun float(v: Float) = int(v.toRawBits())

        fun string(s: String) {
            val a = s.toByteArray(Charsets.UTF_8)
            int(a.size)
            b.write(a)
        }
    }
}
