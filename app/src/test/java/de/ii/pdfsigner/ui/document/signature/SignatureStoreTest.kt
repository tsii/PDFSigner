package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.StrokePoint
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Storage witnesses (D-F3-store): versioned round-trip per the session-schema rules,
 * one-signature-only enforcement, clear, refusal of newer versions, the migration
 * chain (incl. its +1 enforcement, OW-7 feed-forward) and corrupt-payload refusal.
 */
class SignatureStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun sig(color: Int = 0xFF1A1A1A.toInt()) = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 2,
                points = listOf(StrokePoint(0f, 0f, 2.5f), StrokePoint(9.25f, 3.5f, 1.25f)),
                colorArgb = color,
                baseWidth = 2.5f,
            ),
        ),
    )

    private fun newStoreFile(): File = tmp.root.resolve("sig-${System.nanoTime()}.bin")

    private fun store(migrations: List<SignatureStoreMigration> = emptyList()) =
        FileSignatureStore(newStoreFile(), migrations)

    // ------------------------------------------------------------------ round-trip + version

    @Test
    fun roundTripPreservesVectorStrokesAndNaturalSize() {
        val file = newStoreFile()
        val store = FileSignatureStore(file)
        val saved = sig(color = 0xFF112233.toInt())
        store.save(saved)
        val loaded = store.load()
        assertTrue("expected Saved, was $loaded", loaded is LoadResult.Saved)
        assertEquals(saved, (loaded as LoadResult.Saved).signature)
        // The payload carries its schema version (session-schema rule 1).
        val stored = SignaturePayloadCodec.encode(saved)
        assertEquals(SIGNATURE_STORE_SCHEMA_VERSION, stored.schemaVersion)
        assertEquals(SIGNATURE_STORE_SCHEMA_VERSION, SignaturePayloadCodec.headerVersion(stored.payload))
    }

    @Test
    fun encodedPayloadIsVectorOnlyFixedSize() {
        val stored = SignaturePayloadCodec.encode(sig())
        // Version + strokeCount + page + color + baseWidth + pointCount + 2·(x,y,w)
        // + natural bounds — vector ink, no bitmap bytes anywhere.
        val expected = 4 + 4 + 4 + 4 + 4 + 4 + 6 * 4 + 4 * 4
        assertEquals(expected, stored.payload.size)
    }

    // ------------------------------------------------------------------ one-signature-only

    @Test
    fun storeHoldsExactlyOneSignature() {
        val store = store()
        val first = sig(color = 0xFFAA0000.toInt())
        val second = sig(color = 0xFF0000AA.toInt())
        store.save(first)
        store.save(second)
        val loaded = store.load() as LoadResult.Saved
        assertEquals(second, loaded.signature)
        assertEquals(0xFF0000AA.toInt(), loaded.signature.strokes.single().colorArgb)
    }

    @Test
    fun clearForgetsTheSavedSignature() {
        val store = store()
        store.save(sig())
        store.clear()
        assertEquals(LoadResult.Empty, store.load())
    }

    @Test
    fun emptyStoreLoadsAsEmpty() {
        assertEquals(LoadResult.Empty, store().load())
    }

    // ------------------------------------------------------------------ version discipline

    @Test
    fun newerPayloadVersionIsRefusedNotGuessed() {
        val file = newStoreFile()
        file.writeBytes(byteArrayOf(0, 0, 0, 99, 1, 2, 3))
        assertEquals(
            LoadResult.RefusedNewerVersion(99),
            FileSignatureStore(file).load(),
        )
    }

    @Test
    fun olderPayloadAdvancesThroughRegisteredMigrations() {
        // A historical v0 payload: the same stroke block as v1, but no trailing
        // natural bounds (v0 derived them on read). A registered 0→1 migration
        // re-encodes it under the current schema.
        val saved = sig()
        val v0 = ByteArrayOutputStream()
        DataOutputStream(v0).use { out ->
            out.writeInt(0) // v0 schema version
            out.writeInt(1) // one stroke
            out.writeInt(2) // captured page
            out.writeInt(0xFF1A1A1A.toInt())
            out.writeFloat(2.5f) // base width
            out.writeInt(2) // two points
            out.writeFloat(0f); out.writeFloat(0f); out.writeFloat(2.5f)
            out.writeFloat(9.25f); out.writeFloat(3.5f); out.writeFloat(1.25f)
        }
        val file = newStoreFile()
        file.writeBytes(v0.toByteArray())

        val v0to1 = object : SignatureStoreMigration {
            override val fromVersion = 0
            override fun migrate(stored: StoredSignature): StoredSignature =
                // The v0 payload is the v1 stroke block without the bounds tail — decode
                // it per the v0 format and re-encode under the current schema.
                SignaturePayloadCodec.encode(SavedSignature.capture(decodedV0Strokes(stored)))

            private fun decodedV0Strokes(stored: StoredSignature): List<InkStroke> =
                listOf(
                    InkStroke(
                        page = 2,
                        points = listOf(StrokePoint(0f, 0f, 2.5f), StrokePoint(9.25f, 3.5f, 1.25f)),
                        colorArgb = 0xFF1A1A1A.toInt(),
                        baseWidth = 2.5f,
                    ),
                )
        }
        val result = FileSignatureStore(file, listOf(v0to1)).load()
        assertTrue("expected Saved, was $result", result is LoadResult.Saved)
        assertEquals(saved, (result as LoadResult.Saved).signature)
    }

    @Test
    fun missingMigrationStepIsRefused() {
        val file = newStoreFile()
        file.writeBytes(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0))
        val result = FileSignatureStore(file).load()
        assertTrue(result is LoadResult.Unreadable)
        assertTrue((result as LoadResult.Unreadable).reason.contains("no migration"))
    }

    @Test
    fun migrationMustAdvanceExactlyOneVersion() {
        val file = newStoreFile()
        file.writeBytes(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0))
        val bad = object : SignatureStoreMigration {
            override val fromVersion = 0
            override fun migrate(stored: StoredSignature): StoredSignature =
                StoredSignature(5, stored.payload) // jumps 0 → 5: refused (OW-7 pattern)
        }
        val result = FileSignatureStore(file, listOf(bad)).load()
        assertTrue(result is LoadResult.Unreadable)
        assertTrue((result as LoadResult.Unreadable).reason.contains("not 1"))
    }

    // ------------------------------------------------------------------ corruption refusal

    @Test
    fun corruptNaturalBoundsAreRefused() {
        val file = newStoreFile()
        val store = FileSignatureStore(file)
        store.save(sig())
        val payload = file.readBytes()
        // Overwrite the trailing natural-bounds floats with NaN bytes — the stored
        // natural size disagrees with (or is degenerate for) the stroke geometry and
        // must be refused, never silently re-derived.
        for (i in payload.size - 16 until payload.size) payload[i] = 0x7f
        file.writeBytes(payload)
        val result = store.load()
        assertTrue("expected Unreadable, was $result", result is LoadResult.Unreadable)
    }

    @Test
    fun truncatedPayloadIsRefused() {
        val file = newStoreFile()
        val store = FileSignatureStore(file)
        store.save(sig())
        val payload = file.readBytes()
        file.writeBytes(payload.copyOfRange(0, payload.size - 8))
        val result = store.load()
        assertTrue(result is LoadResult.Unreadable)
    }

    @Test
    fun implausibleStrokeCountsAreRefused() {
        val file = newStoreFile()
        file.writeBytes(byteArrayOf(0, 0, 0, 1, 0x7f, -1, -1, -1) + ByteArray(8))
        val result = FileSignatureStore(file).load()
        assertTrue(result is LoadResult.Unreadable)
    }

    // ------------------------------------------------------------------ non-finite refusal (P3-2, RV-S T8)

    /** A structurally valid signature whose first point has a NaN x (finite bounds). */
    private fun nanPointSignature(): SavedSignature = SavedSignature(
        strokes = listOf(
            InkStroke(
                page = 2,
                points = listOf(StrokePoint(Float.NaN, 0f, 2.5f), StrokePoint(9.25f, 3.5f, 1.25f)),
                colorArgb = 0xFF1A1A1A.toInt(),
                baseWidth = 2.5f,
            ),
        ),
        naturalBounds = PdfRect(left = -1.25f, bottom = -1.25f, top = 4.75f, right = 10.5f),
    )

    @Test
    fun encodeRefusesNonFiniteCoordinatesSoTheyAreNeverPersisted() {
        // NaN point x — the comparisons in inkBounds skip it, so the bounds stay
        // plausible; the codec still refuses it up front (never persisted).
        assertThrows(PayloadFormatException::class.java) {
            SignaturePayloadCodec.encode(nanPointSignature())
        }
        // Infinite base width is refused too.
        val infBaseWidth = SavedSignature(
            strokes = listOf(
                InkStroke(
                    page = 2,
                    points = listOf(StrokePoint(0f, 0f, 2.5f), StrokePoint(9.25f, 3.5f, 1.25f)),
                    colorArgb = 0xFF1A1A1A.toInt(),
                    baseWidth = Float.POSITIVE_INFINITY,
                ),
            ),
            naturalBounds = PdfRect(left = -1.25f, bottom = -1.25f, top = 4.75f, right = 10.5f),
        )
        assertThrows(PayloadFormatException::class.java) {
            SignaturePayloadCodec.encode(infBaseWidth)
        }
        // A refusing save leaves the previously saved signature intact.
        val store = store()
        val saved = sig()
        store.save(saved)
        assertThrows(PayloadFormatException::class.java) { store.save(nanPointSignature()) }
        assertEquals(saved, (store.load() as LoadResult.Saved).signature)
    }

    @Test
    fun decodeRefusesNonFiniteCoordinates() {
        // A hand-written v1 payload whose first point carries a NaN x — refused as
        // Unreadable (never silently decoded).
        val payload = ByteArrayOutputStream()
        DataOutputStream(payload).use { out ->
            out.writeInt(SIGNATURE_STORE_SCHEMA_VERSION)
            out.writeInt(1) // one stroke
            out.writeInt(2) // page
            out.writeInt(0xFF1A1A1A.toInt())
            out.writeFloat(2.5f)
            out.writeInt(2) // two points
            out.writeFloat(Float.NaN); out.writeFloat(0f); out.writeFloat(2.5f)
            out.writeFloat(9.25f); out.writeFloat(3.5f); out.writeFloat(1.25f)
            out.writeFloat(-1.25f); out.writeFloat(-1.25f); out.writeFloat(4.75f); out.writeFloat(10.5f)
        }
        val file = newStoreFile()
        file.writeBytes(payload.toByteArray())
        val result = FileSignatureStore(file).load()
        assertTrue("expected Unreadable, was $result", result is LoadResult.Unreadable)
        assertTrue((result as LoadResult.Unreadable).reason.contains("non-finite"))
    }
}
