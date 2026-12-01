package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PlacementInk
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StoredSession
import de.ii.pdfsigner.core.Uri
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * FR-3 witnesses (chain exec-9cd04a49): the PSSE payload **v3** — every signature
 * placement persists WITH its OWN ink snapshot (strokes + natural bounds), so a
 * session restore replays the ink the user actually placed, independent of the
 * signature store (recapture between save and restore cannot alter it).
 *
 * - v3 round-trip is exact (deep equality, float-bit exact);
 * - the payload stays codec-internal versioned: marker + version 3, while the
 *   ENVELOPE's [SESSION_SCHEMA_VERSION] stays untouched (OW-56 pattern);
 * - LEGACY v1 (no marker) and v2 (marker + version 2) payloads decode through the
 *   explicit per-version readers: geometry-only placements decode `ink = null`
 *   (the legacy state the app's restore path snapshots ONCE from the stored
 *   signature — never silently re-substituted per render);
 * - a legacy load re-saves lazily in v3 (ink-less placements preserved as tag 0);
 * - hostile v3 records (ink tag 2, bounds disagreeing with the stroke geometry,
 *   non-finite ink floats) are refused — never guessed.
 */
class PssCodecPlacementInkTest {

    private val codec = PssCodec()

    private fun stroke(x: Float, y: Float, page: Int = 0) = InkStroke(
        page = page,
        points = listOf(
            de.ii.pdfsigner.core.StrokePoint(x, y, 2f),
            de.ii.pdfsigner.core.StrokePoint(x + 10f, y + 4f, 2.5f),
        ),
        colorArgb = 0xFF1D4ED8.toInt(),
        baseWidth = 2f,
    )

    private fun inkSnapshot(vararg strokes: InkStroke): PlacementInk {
        val s = strokes.toList()
        return PlacementInk(strokes = s, naturalBounds = PlacementInk.inkBounds(s))
    }

    private fun state(vararg placements: SignaturePlacement): SessionState = SessionState(
        schemaVersion = SESSION_SCHEMA_VERSION,
        documentUri = Uri("content://fr3/witness.pdf"),
        doc = DocState(1, 0, emptyMap(), emptyList(), emptyList(), placements.toList()),
    )

    // ------------------------------------------------------------------ v3 round-trip

    @Test
    fun `v3 round-trips placements with their own ink snapshots`() {
        val inkA = inkSnapshot(stroke(0f, 0f))
        val inkB = inkSnapshot(stroke(50f, 50f), stroke(70f, 80f))
        val original = state(
            SignaturePlacement(0, PdfPoint(100f, 100f), 1f, 0f, inkA),
            SignaturePlacement(0, PdfPoint(300f, 400f), 2f, 15f, inkB),
        )

        val restored = codec.deserialize(codec.serialize(original))

        assertEquals(original, restored)
        assertEquals(inkA, restored.doc.signaturePlacements[0].ink)
        assertEquals(inkB, restored.doc.signaturePlacements[1].ink)
        // The stroke geometry itself is bit-exact (raw-bit float round-trip):
        assertEquals(inkA.strokes, restored.doc.signaturePlacements[0].ink!!.strokes)
    }

    @Test
    fun `v3 round-trips an ink-less placement honestly (tag 0, preserved)`() {
        val original = state(SignaturePlacement(0, PdfPoint(10f, 10f), 1f, 0f, ink = null))
        val restored = codec.deserialize(codec.serialize(original))
        assertEquals(original, restored)
        assertNull(restored.doc.signaturePlacements.single().ink)
    }

    @Test
    fun `the payload carries marker + version 3 and the envelope version stays 1`() {
        val stored = codec.serialize(state())
        assertTrue(
            "payload must start with the PSVF marker",
            PssCodec.PSSE_PAYLOAD_MARKER.contentEquals(stored.payload.copyOfRange(0, 4)),
        )
        val version = ((stored.payload[4].toInt() and 0xFF) shl 24) or
            ((stored.payload[5].toInt() and 0xFF) shl 16) or
            ((stored.payload[6].toInt() and 0xFF) shl 8) or
            (stored.payload[7].toInt() and 0xFF)
        assertEquals(PssCodec.PSSE_PAYLOAD_VERSION, version)
        assertEquals(3, PssCodec.PSSE_PAYLOAD_VERSION)
        assertEquals(SESSION_SCHEMA_VERSION, stored.schemaVersion)
    }

    // ------------------------------------------------------------------ legacy readers

    @Test
    fun `legacy v1 payload decodes geometry-only placements with ink null`() {
        val legacy = v1Payload(placements = listOf(Triple(0, PdfPoint(72f, 720f), 1.5f)))

        val restored = codec.deserialize(StoredSession(SESSION_SCHEMA_VERSION, legacy))

        val p = restored.doc.signaturePlacements.single()
        assertEquals(0, p.page)
        assertEquals(PdfPoint(72f, 720f), p.position)
        assertEquals(1.5f, p.scale, 0f)
        assertNull("v1 placements are geometry-only (legacy) — the restore path snapshots ONCE", p.ink)
    }

    @Test
    fun `v2 payload decodes geometry-only placements with ink null`() {
        val v2 = v2Payload(placements = listOf(Triple(1, PdfPoint(100f, 200f), 2f)))

        val restored = codec.deserialize(StoredSession(SESSION_SCHEMA_VERSION, v2))

        val p = restored.doc.signaturePlacements.single()
        assertEquals(1, p.page)
        assertEquals(PdfPoint(100f, 200f), p.position)
        assertNull("v2 placements are geometry-only (legacy) — same migration as v1", p.ink)
        assertNull("v2 free texts still decode with family = null", restored.doc.freeTexts.single().family)
    }

    @Test
    fun `legacy load re-saves lazily in v3 - placement preserved, still ink-less`() {
        val storage = InMemorySessionStorage()
        storage.write(envelope(SESSION_SCHEMA_VERSION, v1Payload(placements = listOf(Triple(0, PdfPoint(5f, 5f), 1f)))))
        val store = SessionStoreImpl(storage)

        val loaded = (store.loadResult() as LoadResult.Loaded).state
        assertNull(loaded.doc.signaturePlacements.single().ink)

        store.save(loaded) // the lazy upgrade: the next save writes v3
        val payload = storage.read()!!.copyOfRange(8, storage.read()!!.size)
        val version = ((payload[4].toInt() and 0xFF) shl 24) or
            ((payload[5].toInt() and 0xFF) shl 16) or
            ((payload[6].toInt() and 0xFF) shl 8) or
            (payload[7].toInt() and 0xFF)
        assertEquals("re-saved payload is v3", PssCodec.PSSE_PAYLOAD_VERSION, version)
        val reloaded = (store.loadResult() as LoadResult.Loaded).state
        assertEquals(loaded, reloaded)
        assertNull(reloaded.doc.signaturePlacements.single().ink)
    }

    @Test
    fun `unknown newer payload version is refused - never guessed`() {
        val payload = PssCodec.PSSE_PAYLOAD_MARKER + intBytes(PssCodec.PSSE_PAYLOAD_VERSION + 1)
        try {
            codec.deserialize(StoredSession(SESSION_SCHEMA_VERSION, payload))
            fail("a newer payload format must be refused")
        } catch (expected: SessionFormatException) {
            assertTrue(expected.message!!.contains("refusing to guess"))
        }
    }

    // ------------------------------------------------------------------ v3 hardening

    @Test
    fun `unknown placement ink tag is refused`() {
        // A hand-mangled v3 record: placement with ink tag 2 (neither 0 nor 1).
        val s = Sink()
        s.raw(PssCodec.PSSE_PAYLOAD_MARKER)
        s.int(PssCodec.PSSE_PAYLOAD_VERSION)
        s.string("content://fr3/hostile.pdf")
        s.int(1) // pageCount
        s.int(0) // currentPage
        s.int(0) // fieldValues
        s.int(0) // inkStrokes
        s.int(0) // freeTexts
        s.int(1) // signaturePlacements
        s.int(0) // page
        s.float(10f)
        s.float(10f)
        s.float(1f)
        s.float(0f)
        s.byte(2) // hostile ink tag
        try {
            codec.deserialize(StoredSession(SESSION_SCHEMA_VERSION, s.bytes()))
            fail("an unknown ink tag must be refused")
        } catch (expected: SessionFormatException) {
            assertTrue(expected.message!!.contains("unknown placement ink tag"))
        }
    }

    @Test
    fun `placement ink natural bounds disagreeing with the stroke geometry are refused`() {
        val real = inkSnapshot(stroke(0f, 0f))
        val lying = PlacementInk(real.strokes, naturalBounds = real.naturalBounds.copy(top = real.naturalBounds.top + 5f))
        val stored = codec.serialize(state(SignaturePlacement(0, PdfPoint(1f, 1f), 1f, 0f, lying)))
        try {
            codec.deserialize(stored)
            fail("bounds disagreeing with the geometry must be refused (OW-1 integrity)")
        } catch (expected: SessionFormatException) {
            assertTrue(expected.message!!.contains("disagree with stroke geometry"))
        }
    }

    @Test
    fun `non-finite placement ink coordinates are refused on decode`() {
        val hostile = InkStroke(
            page = 0,
            points = listOf(
                de.ii.pdfsigner.core.StrokePoint(Float.NaN, 0f, 2f),
                de.ii.pdfsigner.core.StrokePoint(10f, 0f, 2f),
            ),
            colorArgb = 0xFF000000.toInt(),
            baseWidth = 2f,
        )
        val bounds = PlacementInk.inkBounds(listOf(hostile)) // NaN points are skipped by the bbox
        val ink = PlacementInk(listOf(hostile), bounds)
        val stored = codec.serialize(state(SignaturePlacement(0, PdfPoint(1f, 1f), 1f, 0f, ink)))
        try {
            codec.deserialize(stored)
            fail("a NaN placement ink point must be refused on decode")
        } catch (expected: SessionFormatException) {
            assertTrue(expected.message!!.contains("non-finite"))
        }
    }

    // ---- legacy/v2 payload builders (byte-for-byte historical shapes) -----------

    private class Sink {
        private val b = ByteArrayOutputStream()
        fun bytes(): ByteArray = b.toByteArray()
        fun byte(v: Int) { b.write(v and 0xFF) }
        fun int(v: Int) {
            byte(v ushr 24); byte(v ushr 16); byte(v ushr 8); byte(v)
        }
        fun raw(bytes: ByteArray) { bytes.forEach { b.write(it.toInt()) } }
        fun float(v: Float) = int(v.toRawBits())
        fun string(s: String) {
            val a = s.toByteArray(Charsets.UTF_8)
            int(a.size)
            a.forEach { b.write(it.toInt()) }
        }
    }

    /** The v1 payload exactly as PssCodec wrote it pre-OW-55 (no marker, no family, geometry-only placements). */
    private fun v1Payload(
        uri: String = "content://fr3/legacy.pdf",
        placements: List<Triple<Int, PdfPoint, Float>>,
    ): ByteArray {
        val s = Sink()
        s.string(uri)
        s.int(1) // pageCount
        s.int(0) // currentPage
        s.int(0) // fieldValues
        s.int(0) // inkStrokes
        s.int(1) // freeTexts (v1: no family bytes)
        s.int(0)
        s.string("legacy note")
        s.float(11f)
        s.float(72f)
        s.float(720f)
        s.int(placements.size)
        for ((page, pos, scale) in placements) {
            s.int(page)
            s.float(pos.x)
            s.float(pos.y)
            s.float(scale)
            s.float(0f) // rotation
        }
        return s.bytes()
    }

    /** The v2 payload exactly as PssCodec wrote it pre-FR-3 (marker + 2, family tags, geometry-only placements). */
    private fun v2Payload(
        uri: String = "content://fr3/v2.pdf",
        placements: List<Triple<Int, PdfPoint, Float>>,
    ): ByteArray {
        val s = Sink()
        s.raw(PssCodec.PSSE_PAYLOAD_MARKER)
        s.int(2)
        s.string(uri)
        s.int(1) // pageCount
        s.int(0) // currentPage
        s.int(0) // fieldValues
        s.int(0) // inkStrokes
        s.int(1) // freeTexts
        s.int(0)
        s.string("v2 note")
        s.float(12f)
        s.float(72f)
        s.float(720f)
        s.byte(PssCodec.FAMILY_NULL)
        s.int(placements.size)
        for ((page, pos, scale) in placements) {
            s.int(page)
            s.float(pos.x)
            s.float(pos.y)
            s.float(scale)
            s.float(0f) // rotation — and NO ink bytes (v2 is geometry-only)
        }
        return s.bytes()
    }

    /** The store envelope: magic "PSSE" + int32 schema version + payload. */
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
}
