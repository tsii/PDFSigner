package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.Uri
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Witness T11 — OW-6 LoadResult semantics: Empty vs Loaded vs UnreadableVersion are
 * never conflated; the envelope honors the SESSION_SCHEMA_VERSION constant; corrupt
 * bytes are refused without wiping; the legacy load() bridge behaves as documented.
 */
class LoadResultSemanticsTest {

    private fun minimalState(version: Int = SESSION_SCHEMA_VERSION): SessionState = SessionState(
        schemaVersion = version,
        documentUri = Uri("content://wip/form.pdf"),
        doc = DocState(2, 1, emptyMap(), emptyList(), emptyList(), emptyList()),
    )

    @Test
    fun `nothing persisted - Empty`() {
        val result = SessionStoreImpl(InMemorySessionStorage()).loadResult()

        assertSame(LoadResult.Empty, result)
    }

    @Test
    fun `save then load - Loaded with the exact state`() {
        val storage = InMemorySessionStorage()
        val store = SessionStoreImpl(storage)
        val state = minimalState()

        store.save(state)
        val result = store.loadResult()

        assertTrue(result is LoadResult.Loaded)
        assertEquals(state, (result as LoadResult.Loaded).state)
    }

    @Test
    fun `save writes the SESSION_SCHEMA_VERSION constant into the envelope`() {
        val storage = InMemorySessionStorage()
        SessionStoreImpl(storage).save(minimalState())

        val bytes = storage.read()!!
        assertArrayEquals(byteArrayOf(0x50, 0x53, 0x53, 0x45), bytes.copyOfRange(0, 4)) // "PSSE"
        val version =
            ((bytes[4].toInt() and 0xFF) shl 24) or
                ((bytes[5].toInt() and 0xFF) shl 16) or
                ((bytes[6].toInt() and 0xFF) shl 8) or
                (bytes[7].toInt() and 0xFF)
        assertEquals(SESSION_SCHEMA_VERSION, version)
    }

    @Test
    fun `newer-than-known version - UnreadableVersion, not Empty and not Loaded`() {
        val storage = InMemorySessionStorage()
        // A future build (schema 2) saved a session; this build only knows version 1.
        SessionStoreImpl(storage, schemaVersion = 2).save(minimalState(version = 2))

        val result = SessionStoreImpl(storage).loadResult()

        assertEquals(LoadResult.UnreadableVersion(SESSION_SCHEMA_VERSION + 1), result)
    }

    @Test
    fun `save refuses a state whose version does not match the store version`() {
        val store = SessionStoreImpl(InMemorySessionStorage())

        try {
            store.save(minimalState(version = 42))
            throw AssertionError("save must refuse a version-mismatched state")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("42"))
        }
    }

    @Test
    fun `corrupt persisted bytes - refused via SessionFormatException, WIP not wiped`() {
        val storage = InMemorySessionStorage()
        storage.write("not a session".toByteArray(Charsets.UTF_8))

        try {
            SessionStoreImpl(storage).loadResult()
            throw AssertionError("corrupt bytes must be refused")
        } catch (expected: SessionFormatException) {
            // WIP left untouched — never silently wiped:
            assertEquals("not a session", String(storage.read()!!, Charsets.UTF_8))
        }
    }

    @Test
    fun `truncated envelope - refused`() {
        val storage = InMemorySessionStorage()
        SessionStoreImpl(storage).save(minimalState())
        val full = storage.read()!!
        storage.write(full.copyOfRange(0, 5)) // magic minus one header byte

        try {
            SessionStoreImpl(storage).loadResult()
            throw AssertionError("truncated envelope must be refused")
        } catch (expected: SessionFormatException) {
        }
    }

    @Test
    fun `legacy contract bridge load() - null for Empty and UnreadableVersion, state for Loaded`() {
        val storage = InMemorySessionStorage()
        val store = SessionStoreImpl(storage)

        assertNull("empty → null", store.load())

        store.save(minimalState())
        assertEquals(minimalState(), store.load())

        SessionStoreImpl(storage, schemaVersion = 9).save(minimalState(version = 9))
        assertNull("newer-than-known → null (the conflation OW-6 warns about)", store.load())
    }

    @Test
    fun `clear - forgets the WIP, safe when empty`() {
        val storage = InMemorySessionStorage()
        val store = SessionStoreImpl(storage)

        store.clear() // nothing persisted yet: must not throw
        assertSame(LoadResult.Empty, store.loadResult())

        store.save(minimalState())
        store.clear()
        assertSame(LoadResult.Empty, store.loadResult())
    }
}
