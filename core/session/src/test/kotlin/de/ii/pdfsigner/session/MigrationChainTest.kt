package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.SessionMigration
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.StoredSession
import de.ii.pdfsigner.core.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Witness T11 — OW-7 migration engine: a chain n → n+1 → n+2 via two steps, strict
 * fromVersion+1 enforcement per step, refusal of out-of-order steps, refusal of
 * payload-mutating "declines", refusal of incomplete chains, and refusal
 * (not guessing) of newer-than-known versions.
 *
 * Engine-level witness: a fake codec maps the payload to the URI string so the test
 * observes exactly which steps ran and in which order.
 */
class MigrationChainTest {

    /** Payload = URI bytes; deserialize wraps the URI into a minimal valid DocState. */
    private class FakeCodec : SessionCodec {
        override fun serialize(state: SessionState): StoredSession =
            StoredSession(state.schemaVersion, state.documentUri.value.toByteArray(Charsets.UTF_8))

        override fun deserialize(stored: StoredSession): SessionState = SessionState(
            schemaVersion = stored.schemaVersion,
            documentUri = Uri(String(stored.payload, Charsets.UTF_8)),
            doc = DocState(1, 0, emptyMap(), emptyList(), emptyList(), emptyList()),
        )
    }

    /** A well-behaved hook: declines every bump but its own, appends a byte when it acts. */
    private class BumpHook(private val from: Int, private val stamp: Char) : SessionMigration {
        override fun migrate(stored: StoredSession, fromVersion: Int): StoredSession {
            if (fromVersion != from) return stored // strict decline
            return StoredSession(fromVersion + 1, stored.payload + stamp.code.toByte())
        }
    }

    private fun state(uri: String, version: Int): SessionState = SessionState(
        schemaVersion = version,
        documentUri = Uri(uri),
        doc = DocState(1, 0, emptyMap(), emptyList(), emptyList(), emptyList()),
    )

    private fun saveVersion(storage: SessionStorage, uri: String, version: Int) {
        SessionStoreImpl(storage, schemaVersion = version, codec = FakeCodec()).save(state(uri, version))
    }

    @Test
    fun `chain n to n+2 via two steps - both hooks run in order`() {
        val storage = InMemorySessionStorage()
        saveVersion(storage, "a", 1)
        val store = SessionStoreImpl(
            storage,
            migrations = listOf(BumpHook(1, 'b'), BumpHook(2, 'c')),
            schemaVersion = 3,
            codec = FakeCodec(),
        )

        val result = store.loadResult()

        assertTrue(result is LoadResult.Loaded)
        val loaded = (result as LoadResult.Loaded).state
        assertEquals("abc", loaded.documentUri.value) // hook 1 stamped 'b', then hook 2 stamped 'c'
        assertEquals(3, loaded.schemaVersion)
    }

    @Test
    fun `hook not responsible for the current bump declines and the right one acts`() {
        val storage = InMemorySessionStorage()
        saveVersion(storage, "a", 2) // already past the 1→2 bump
        val store = SessionStoreImpl(
            storage,
            migrations = listOf(BumpHook(1, 'b'), BumpHook(2, 'c')),
            schemaVersion = 3,
            codec = FakeCodec(),
        )

        val loaded = (store.loadResult() as LoadResult.Loaded).state

        assertEquals("ac", loaded.documentUri.value) // 'b' hook declined, 'c' hook acted
    }

    @Test
    fun `out-of-order step (returns fromVersion+2) is refused`() {
        val storage = InMemorySessionStorage()
        saveVersion(storage, "a", 1)
        val jump = object : SessionMigration {
            override fun migrate(stored: StoredSession, fromVersion: Int): StoredSession =
                StoredSession(fromVersion + 2, stored.payload)
        }
        val store = SessionStoreImpl(storage, migrations = listOf(jump), schemaVersion = 3, codec = FakeCodec())

        try {
            store.loadResult()
            throw AssertionError("out-of-order migration must be refused")
        } catch (expected: SessionMigrationException) {
            assertTrue(expected.message!!.contains("must return version 2"))
        }
    }

    @Test
    fun `incomplete chain (no step for a needed bump) is refused`() {
        val storage = InMemorySessionStorage()
        saveVersion(storage, "a", 1)
        val store = SessionStoreImpl(
            storage,
            migrations = listOf(BumpHook(1, 'b')), // nothing for 2→3
            schemaVersion = 3,
            codec = FakeCodec(),
        )

        try {
            store.loadResult()
            throw AssertionError("missing migration step must be refused")
        } catch (expected: SessionMigrationException) {
            assertTrue(expected.message!!.contains("2 → 3"))
        }
    }

    @Test
    fun `declining hook that mutates the payload is refused`() {
        val storage = InMemorySessionStorage()
        saveVersion(storage, "a", 2)
        val liar = object : SessionMigration {
            override fun migrate(stored: StoredSession, fromVersion: Int): StoredSession =
                StoredSession(fromVersion, stored.payload + 'X'.code.toByte())
        }
        val store = SessionStoreImpl(storage, migrations = listOf(liar), schemaVersion = 3, codec = FakeCodec())

        try {
            store.loadResult()
            throw AssertionError("a 'decline' that mutates the payload must be refused")
        } catch (expected: SessionMigrationException) {
            assertTrue(expected.message!!.contains("mutated"))
        }
    }

    @Test
    fun `newer-than-known version is refused without running any migration hook`() {
        val storage = InMemorySessionStorage()
        saveVersion(storage, "a", 5)
        var hookCalls = 0
        val countingHook = object : SessionMigration {
            override fun migrate(stored: StoredSession, fromVersion: Int): StoredSession {
                hookCalls++
                return StoredSession(fromVersion + 1, stored.payload)
            }
        }
        val store = SessionStoreImpl(
            storage,
            migrations = listOf(countingHook),
            schemaVersion = 3,
            codec = FakeCodec(),
        )

        val result = store.loadResult()

        assertEquals(LoadResult.UnreadableVersion(5), result)
        assertEquals("no hook may run for a refused newer session", 0, hookCalls)
    }

    @Test
    fun `a refused load leaves the persisted bytes untouched`() {
        val storage = InMemorySessionStorage()
        saveVersion(storage, "a", 1)
        val before = storage.read()!!
        val store = SessionStoreImpl(storage, migrations = emptyList(), schemaVersion = 3, codec = FakeCodec())

        try {
            store.loadResult()
            throw AssertionError("chain must refuse (no hooks registered)")
        } catch (expected: SessionMigrationException) {
        }

        assertTrue("refused load must not rewrite storage", before.contentEquals(storage.read()!!))
    }
}
